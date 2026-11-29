package me.ryleu.reelmatcha.minigame;

import me.ryleu.reelmatcha.ReelMatchaConfig;
import me.ryleu.reelmatcha.pattern.FishingPattern;
import net.minecraft.core.Holder;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.projectile.FishingHook;

import java.util.Arrays;

/**
 * track reeling in a catch
 * <p>
 * tick down slowly, increase on a hit, decrease on a miss. when full, give loot, when empty, fish gets away
 */
public class FishingSession {
	/** for rollback */
	private static final int HISTORY = 8;
	/** don't count a miss immediately when the dial pops up */
	private static final int GRACE = 8;

	private final ServerPlayer player;
	private final FishingHook hook;
	private final FishingPattern pattern;
	private final MinigameUi ui;
	private final boolean[] consumed;
	private final float[] pointerHistory = new float[HISTORY];

	private float pointer;
	private int direction = 1;
	private float zoneOffset;
	private float progress;
	/** whether the player has attempted to reel yet */
	private boolean reeling;
	private int stun;
	private int age;
	/** zone the player just scored in */
	private int latchedZone = -1;

	public FishingSession(ServerPlayer player, FishingHook hook, FishingPattern pattern) {
		this.player = player;
		this.hook = hook;
		this.pattern = pattern;
		this.consumed = new boolean[pattern.zones().size()];
		this.progress = pattern.startProgress();
		this.zoneOffset = player.getRandom().nextFloat() * 360;
		// start opposite the first zone so the first pass isn't a free hit.
		this.pointer = Mth.positiveModulo(pattern.zones().getFirst().angle() + zoneOffset + 180, 360);
		Arrays.fill(pointerHistory, pointer);
		this.ui = new MinigameUi(player, hook, pattern);
		updateUi();
		ui.show();
	}

	public ServerPlayer player() {
		return player;
	}

	public FishingHook hook() {
		return hook;
	}

	/** false once the player has put the rod away, left, died or lost the hook. */
	public boolean isValid() {
		return !player.hasDisconnected() && player.isAlive() && !hook.isRemoved() && player.fishing == hook;
	}

	public boolean isComplete() {
		return progress >= 100;
	}

	/** the bar ran out and the fish got away. */
	public boolean isLost() {
		return progress <= 0;
	}

	/** 0 to 100. */
	public float progress() {
		return progress;
	}

	/** whether a press right now would be a hit. */
	public boolean canScore() {
		if (stun > 0 || age < GRACE)
			return false;
		float seen = pointerSeenByPlayer();
		return !(latchedZone >= 0 && isOver(latchedZone, seen)) && zoneAt(seen) >= 0;
	}

	public void tick() {
		age++;
		if (stun > 0)
			stun--;
		if (reeling)
			progress = Math.max(0, progress - pattern.decay() / 20f);
		else
		    // decay slower before the player starts reeling
		    progress = Math.max(0, progress - pattern.decay() / 40f);

		float speed = pattern.speed();
		if (pattern.speedWobble() > 0)
			speed *= 1 + pattern.speedWobble() * Mth.sin(age * Mth.TWO_PI / pattern.wobblePeriod());
		pointer = Mth.positiveModulo(pointer + direction * speed, 360);
		zoneOffset = Mth.positiveModulo(zoneOffset + pattern.zoneDrift(), 360);
		pointerHistory[age % HISTORY] = pointer;
		if (latchedZone >= 0 && !isOver(latchedZone, pointerSeenByPlayer()))
			latchedZone = -1;
		updateUi();
	}

	/** The player pressed use. */
	public void press() {
		if (stun > 0 || age < GRACE)
			return;
		float seen = pointerSeenByPlayer();
		// don't double count hits
		if (latchedZone >= 0 && isOver(latchedZone, seen))
			return;
		reeling = true;
		int zone = zoneAt(seen);
		if (zone >= 0) {
			latchedZone = zone;
			progress = Math.min(100, progress + pattern.hitProgress());
			if (pattern.consumeZones()) {
				consumed[zone] = true;
				if (allConsumed()) {
					Arrays.fill(consumed, false);
					zoneOffset = player.getRandom().nextFloat() * 360;
				}
			}
			if (pattern.shuffleOnHit())
				// move at least 90 degress when shuffling
				zoneOffset = Mth.positiveModulo(zoneOffset + 90 + player.getRandom().nextFloat() * 180, 360);
			if (pattern.reverseOnHit())
				direction = -direction;
			playSound(SoundEvents.NOTE_BLOCK_CHIME, 0.8f, 0.8f + progress / 100f);
		} else {
			progress = Math.max(0, progress - pattern.missPenalty());
			stun = ReelMatchaConfig.get().missStunTicks;
			playSound(SoundEvents.NOTE_BLOCK_BASS, 1f, 0.6f);
		}
		updateUi();
	}

	public void close() {
		ui.destroy();
	}

	/**
	 * rollback to account for latency
	 */
	private float pointerSeenByPlayer() {
		int delay = Mth.clamp(Math.round(player.connection.latency() / 50f) + 1, 1, HISTORY - 1);
		return pointerHistory[Math.floorMod(age - delay, HISTORY)];
	}

	private int zoneAt(float angle) {
		for (int i = 0; i < consumed.length; i++) {
			if (!consumed[i] && isOver(i, angle))
				return i;
		}
		return -1;
	}

	private boolean isOver(int index, float angle) {
		FishingPattern.Zone zone = pattern.zones().get(index);
		float tolerance = ReelMatchaConfig.get().hitToleranceDegrees;
		return Math.abs(Mth.wrapDegrees(angle - zone.angle() - zoneOffset)) <= zone.width() / 2f + tolerance;
	}

	private boolean allConsumed() {
		for (boolean zone : consumed) {
			if (!zone)
				return false;
		}
		return true;
	}

	private void updateUi() {
		ui.update(pattern, pointer, zoneOffset, pattern.consumeZones() ? consumed : null, progress, stun > 0);
	}

	private void playSound(Holder<SoundEvent> sound, float volume, float pitch) {
		player.connection.send(new ClientboundSoundPacket(sound, SoundSource.PLAYERS, player.getX(), player.getY(), player.getZ(), volume, pitch, player.getRandom().nextLong()));
	}
}
