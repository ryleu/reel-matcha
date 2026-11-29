package me.ryleu.reelmatcha.minigame;

import me.ryleu.reelmatcha.pattern.PatternManager;
import me.ryleu.reelmatcha.spot.FishingSpots;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.item.ItemStack;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** track all fishing sessions */
public final class FishingSessions {
	private static final Map<UUID, FishingSession> SESSIONS = new HashMap<>();
	private static boolean landing;

	private FishingSessions() {
	}

	/** get the fishing session for a hook, if one exists */
	public static FishingSession get(FishingHook hook) {
		if (SESSIONS.isEmpty() || !(hook.getPlayerOwner() instanceof ServerPlayer player))
			return null;
		FishingSession session = SESSIONS.get(player.getUUID());
		return session != null && session.hook() == hook ? session : null;
	}

	/** is the loot moving from the water to the player? */
	public static boolean isLanding() {
		return landing;
	}

	/** fish just bit, open the dial */
	public static void start(ServerPlayer player, FishingHook hook) {
		ServerLevel level = player.level();
		FishingSession session = new FishingSession(player, hook, PatternManager.INSTANCE.forBiome(level.getBiome(hook.blockPosition())));
		FishingSession previous = SESSIONS.put(player.getUUID(), session);
		if (previous != null)
			previous.close();
	}

	/**
	 * called when a player presses use during their session.
	 *
	 * @return the durability the rod should lose
	 */
	public static int press(FishingSession session, ItemStack rod) {
		session.press();
		if (session.isComplete())
			return land(session, rod);
		if (session.isLost())
			lose(session);
		return 0;
	}

	public static void tick() {
		if (SESSIONS.isEmpty())
			return;
		for (FishingSession session : List.copyOf(SESSIONS.values())) {
			if (!session.isValid()) {
				end(session);
				continue;
			}
			session.tick();
			if (session.isLost())
				lose(session);
		}
	}

	public static void clear() {
		for (FishingSession session : List.copyOf(SESSIONS.values()))
			end(session);
	}

	/** announce to the player the relative amount of fish */
	public static void announceWaters(ServerPlayer player, FishingHook hook) {
		ServerLevel level = player.level();
		BlockPos pos = hook.blockPosition();
		int capacity = FishingSpots.capacity(level, pos);
		float stocked = capacity > 0 ? FishingSpots.get(level).stock(level, pos) / (float) capacity : 0;

		Component message;
		if (stocked > 2 / 3f)
			message = Component.translatableWithFallback("reel_matcha.waters.teeming", "The waters teem with life.").withStyle(ChatFormatting.AQUA);
		else if (stocked > 1 / 3f)
			message = Component.translatableWithFallback("reel_matcha.waters.stirring", "The waters stir now and then.").withStyle(ChatFormatting.DARK_AQUA);
		else if (stocked > 0)
			message = Component.translatableWithFallback("reel_matcha.waters.sparse", "Only a few fish linger here.").withStyle(ChatFormatting.GRAY);
		else
			message = Component.translatableWithFallback("reel_matcha.waters.empty", "The waters are devoid of life.").withStyle(ChatFormatting.DARK_GRAY);
		player.sendOverlayMessage(message);
	}

	/**
	 * close the session with no catch. remove bite if any
	 */
	private static void end(FishingSession session) {
		SESSIONS.remove(session.player().getUUID(), session);
		session.close();
		if (!landing && !session.hook().isRemoved())
			((BiteAccess) session.hook()).reelMatcha$loseBite();
	}

	/** the fish got away! leave the hook in the water and do not deplete stock */
	private static void lose(FishingSession session) {
		end(session);
		ServerPlayer player = session.player();
		player.connection.send(new ClientboundSoundPacket(BuiltInRegistries.SOUND_EVENT.wrapAsHolder(SoundEvents.FISHING_BOBBER_SPLASH), SoundSource.PLAYERS, player.getX(), player.getY(), player.getZ(), 0.6f, 0.6f, player.getRandom().nextLong()));
		player.sendOverlayMessage(Component.translatableWithFallback("reel_matcha.fish.lost", "The fish got away.").withStyle(ChatFormatting.GRAY));
	}

	/**
	 * end the session and let vanilla figure out what to do
	 */
	private static int land(FishingSession session, ItemStack rod) {
		ServerPlayer player = session.player();
		FishingHook hook = session.hook();
		ServerLevel level = player.level();
		BlockPos pos = hook.blockPosition();

		int damage;
		landing = true;
		try {
			// if we reset the bite then vanilla will not know to give loot or do anything
			end(session);
			damage = hook.retrieve(rod);
		} finally {
			landing = false;
		}

		if (damage <= 0)
			return 0;

		FishingSpots.get(level).takeOne(level, pos);
		return damage;
	}
}
