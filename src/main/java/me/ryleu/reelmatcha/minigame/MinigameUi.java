package me.ryleu.reelmatcha.minigame;

import me.ryleu.reelmatcha.ReelMatcha;
import me.ryleu.reelmatcha.pattern.FishingPattern;
import eu.pb4.polymer.virtualentity.api.ElementHolder;
import eu.pb4.polymer.virtualentity.api.attachment.ChunkAttachment;
import eu.pb4.polymer.virtualentity.api.elements.ItemDisplayElement;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.util.Brightness;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

/**
 * render the dial with item displays
 * <p>
 * item displays are put at the same point & rotated about that point so that the player won't get weird results if they walk around
 * the dial in the world
 */
public class MinigameUi extends ElementHolder {
	private static final float SCALE = 1.3f;
	private static final float DEPTH = 0.02f;
	private static final float LAYER = 0.004f;
	private static final float BAR_X = 0.85f;
	/** height of the bar fill texture, in blocks at full progress. */
	private static final float BAR_HEIGHT = 26f / 32f * SCALE;
	private static final double MAX_DISTANCE = 2.5;
	private static final double MIN_DISTANCE = 1.5;
	private static final double LIFT = 1.2;

	private final ServerPlayer owner;
	private final Vec3 position;
	private final ItemDisplayElement pointer;
	private final ItemDisplayElement barFill;
	private final List<ItemDisplayElement> zones = new ArrayList<>();
	private boolean stunned;

	public MinigameUi(ServerPlayer owner, FishingHook hook, FishingPattern pattern) {
		this.owner = owner;

		place(element("ring", 0), 0, 0, 0, 0, SCALE, SCALE);
		place(element("bar_frame", 0), 0, BAR_X, 0, 0, SCALE, SCALE);
		place(element("fish", 0), 0, 0, 0, LAYER, 0.45f, 0.45f);
		for (FishingPattern.Zone zone : pattern.zones())
			zones.add(element("zone_" + zone.width(), 1));
		barFill = element("bar_fill", 2);
		pointer = element("pointer", 1);

		// put the dial above the bobber
		Vec3 eye = owner.getEyePosition();
		Vec3 toBobber = hook.position().add(0, LIFT, 0).subtract(eye);
		double distance = Math.min(MAX_DISTANCE, toBobber.length() * 0.6);
		position = eye.add(toBobber.normalize().scale(Math.max(MIN_DISTANCE, distance)));
	}

	/** sends the dial to the player. called after {@link #update} positions it. */
	public void show() {
		ChunkAttachment.ofTicking(this, owner.level(), position);
	}

	@Override
	public boolean startWatching(ServerGamePacketListenerImpl connection) {
		if (connection.getPlayer() != owner)
			return false;
		return super.startWatching(connection);
	}

	/**
	 * @param pointerAngle degrees clockwise from the top
	 * @param zoneOffset   degrees every zone is rotated by, in addition to its placement angle
	 * @param consumed     zones to hide, or null
	 * @param progress     0 to 100
	 */
	public void update(FishingPattern pattern, float pointerAngle, float zoneOffset, boolean[] consumed, float progress, boolean stunned) {
		if (stunned != this.stunned) {
			this.stunned = stunned;
			pointer.setItem(stack(stunned ? "pointer_stunned" : "pointer"));
		}
		place(pointer, pointerAngle, 0, 0, LAYER * 2, SCALE, SCALE);

		for (int i = 0; i < zones.size(); i++) {
			float size = consumed != null && consumed[i] ? 0 : SCALE;
			place(zones.get(i), pattern.zones().get(i).angle() + zoneOffset, 0, 0, LAYER, size, size);
		}

		// fill texture is centered, so move it up by half its height so it fills in from the bottom
		float filled = Mth.clamp(progress / 100f, 0, 1);
		place(barFill, 0, BAR_X, (filled - 1) * BAR_HEIGHT / 2, LAYER, SCALE, SCALE * filled);
	}

	private ItemDisplayElement element(String texture, int interpolationTicks) {
		ItemDisplayElement element = new ItemDisplayElement(stack(texture));
		element.setBillboardMode(Display.BillboardConstraints.CENTER);
		// make elements visible at night
		element.setBrightness(Brightness.FULL_BRIGHT);
		element.setInterpolationDuration(interpolationTicks);
		return addElement(element);
	}

	private static void place(ItemDisplayElement element, float clockwiseDegrees, float x, float y, float z, float scaleX, float scaleY) {
		element.setTranslation(new Vector3f(x, y, z));
		// positive rotation about z is counterclockwise on screen.
		element.setLeftRotation(new Quaternionf().rotationZ(-clockwiseDegrees * Mth.DEG_TO_RAD));
		element.setScale(new Vector3f(scaleX, scaleY, DEPTH));
		element.startInterpolationIfDirty();
	}

	private static ItemStack stack(String texture) {
		ItemStack stack = new ItemStack(Items.PAPER);
		stack.set(DataComponents.ITEM_MODEL, ReelMatcha.id("gui/" + texture));
		return stack;
	}
}
