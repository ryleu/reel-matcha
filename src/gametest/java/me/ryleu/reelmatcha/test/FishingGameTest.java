package me.ryleu.reelmatcha.test;

import me.ryleu.reelmatcha.minigame.FishingSession;
import me.ryleu.reelmatcha.minigame.FishingSessions;
import me.ryleu.reelmatcha.spot.FishingSpots;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import java.lang.reflect.Field;

public class FishingGameTest {
	private static final BlockPos WATER = new BlockPos(3, 1, 3);

	/**
	 * A bite opens the minigame by itself and waits for the player. Reeling it in pays out through
	 * vanilla and costs the chunk one fish; letting the bar run out loses the fish and costs
	 * nothing. An emptied chunk gives nothing.
	 */
	@GameTest(maxTicks = 2400)
	public void biteIsReeledInThroughTheMinigame(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		for (BlockPos pos : BlockPos.betweenClosed(WATER.offset(-1, -1, -1), WATER.offset(1, 0, 1)))
			helper.setBlock(pos, Blocks.STONE);
		helper.setBlock(WATER, Blocks.WATER);

		BlockPos water = helper.absolutePos(WATER);
		FishingSpots spots = FishingSpots.get(level);
		int capacity = FishingSpots.capacity(level, water);
		helper.assertValueEqual(capacity, 9, "fish in a 3x3 area at one per chunk");
		helper.assertValueEqual(spots.stock(level, water), capacity, "starting stock");

		ServerPlayer player = helper.makeMockServerPlayerInLevel();
		player.snapTo(water.getX() + 0.5, water.getY() + 1, water.getZ() - 1.5, 0, 0);
		ItemStack rod = new ItemStack(Items.FISHING_ROD);
		player.setItemInHand(InteractionHand.MAIN_HAND, rod);

		FishingHook hook = cast(level, player, water);
		FishingHook[] lostHook = new FishingHook[1];

		helper.startSequence()
				// Let the hook settle into its bobbing state, then fake a bite.
				.thenIdle(10)
				.thenExecute(() -> setNibble(hook, 30))
				// The hook can bob clear of the water for a tick or two, during which vanilla ignores it.
				.thenWaitUntil(() -> helper.assertTrue(FishingSessions.get(hook) != null, "a bite should open the minigame by itself"))
				// A vanilla bite lasts at most 40 ticks. This one has to outlive that, and the bar
				// only drains at half speed until the player has tried to reel.
				.thenIdle(60)
				.thenExecute(() -> {
					FishingSession session = FishingSessions.get(hook);
					helper.assertTrue(session != null, "the minigame should wait for the player");
					helper.assertTrue(getNibble(hook) > 0, "the bite should stay on the line");
					// 60 ticks at the default decay of 3 a second cost 4.5 at half speed, 9 at full speed.
					float progress = session.progress();
					helper.assertTrue(progress < 30f, "the bar should drain while waiting, was " + progress);
					helper.assertTrue(progress > 24f, "the bar should drain slowly before the first press, was " + progress);
				})
				// Reel it in by pressing only when the pointer is over a zone.
				.thenWaitUntil(() -> {
					FishingSession session = FishingSessions.get(hook);
					if (session != null && session.canScore()) {
						rod.use(level, player, InteractionHand.MAIN_HAND);
						if (!hook.isRemoved()) {
							helper.assertTrue(helper.getEntities(EntityTypes.ITEM).isEmpty(), "nothing should be caught before the bar is full");
							helper.assertValueEqual(spots.stock(level, water), capacity, "stock before the catch lands");
						}
					}
					helper.assertTrue(hook.isRemoved(), "the catch should land");
				})
				.thenExecute(() -> {
					helper.assertTrue(FishingSessions.get(hook) == null, "the session should be over");
					helper.assertTrue(!helper.getEntities(EntityTypes.ITEM).isEmpty(), "landing the catch should drop loot");
					helper.assertValueEqual(spots.stock(level, water), capacity - 1, "stock after one catch");
					helper.killAllEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class);

					// A second fish, fumbled: one miss, then nothing.
					lostHook[0] = cast(level, player, water);
				})
				.thenIdle(10)
				.thenExecute(() -> setNibble(lostHook[0], 30))
				.thenWaitUntil(() -> {
					FishingSession session = FishingSessions.get(lostHook[0]);
					helper.assertTrue(session != null && !session.canScore(), "waiting for a moment to miss");
					float before = session.progress();
					rod.use(level, player, InteractionHand.MAIN_HAND);
					helper.assertTrue(session.progress() < before, "a miss should cost progress");
				})
				.thenWaitUntil(() -> helper.assertTrue(FishingSessions.get(lostHook[0]) == null, "the bar should run out"))
				.thenExecute(() -> {
					helper.assertTrue(!lostHook[0].isRemoved(), "losing the fish should leave the hook in the water");
					helper.assertValueEqual(getNibble(lostHook[0]), 0, "nibble after losing the fish");
					helper.assertTrue(helper.getEntities(EntityTypes.ITEM).isEmpty(), "a lost fish should drop nothing");
					helper.assertValueEqual(spots.stock(level, water), capacity - 1, "stock after losing a fish");
					lostHook[0].discard();

					while (spots.takeOne(level, water) > 0) {
					}
					helper.assertTrue(spots.isDepleted(level, water), "the chunk should be fished out");
					helper.killAllEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class);

					// A bite that was somehow still on the line is turned away.
					FishingHook second = cast(level, player, water);
					setNibble(second, 30);
					rod.use(level, player, InteractionHand.MAIN_HAND);
					helper.assertTrue(second.isRemoved(), "the hook should come back");
					helper.assertTrue(FishingSessions.get(second) == null, "no minigame in fished-out water");
					helper.assertTrue(helper.getEntities(EntityTypes.ITEM).isEmpty(), "fished-out water should give nothing");
				})
				.thenExecute(() -> {
					// Fished-out water never produces a bite, however long the hook sits there.
					FishingHook third = cast(level, player, water);
					helper.runAfterDelay(600, () -> {
						helper.assertValueEqual(getNibble(third), 0, "nibble in fished-out water");
						third.discard();
						player.discard();
						helper.succeed();
					});
				});
	}

	private static FishingHook cast(ServerLevel level, ServerPlayer player, BlockPos water) {
		FishingHook hook = new FishingHook(player, level, 0, 0);
		hook.snapTo(Vec3.atCenterOf(water));
		hook.setDeltaMovement(Vec3.ZERO);
		level.addFreshEntity(hook);
		return hook;
	}

	private static Field nibble() throws ReflectiveOperationException {
		Field field = FishingHook.class.getDeclaredField("nibble");
		field.setAccessible(true);
		return field;
	}

	private static void setNibble(FishingHook hook, int value) {
		try {
			nibble().setInt(hook, value);
		} catch (ReflectiveOperationException e) {
			throw new AssertionError(e);
		}
	}

	private static int getNibble(FishingHook hook) {
		try {
			return nibble().getInt(hook);
		} catch (ReflectiveOperationException e) {
			throw new AssertionError(e);
		}
	}
}
