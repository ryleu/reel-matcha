package me.ryleu.reelmatcha.mixin;

import me.ryleu.reelmatcha.minigame.BiteAccess;
import me.ryleu.reelmatcha.minigame.FishingSession;
import me.ryleu.reelmatcha.minigame.FishingSessions;
import me.ryleu.reelmatcha.spot.FishingSpots;
import net.minecraft.core.BlockPos;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(FishingHook.class)
public abstract class FishingHookMixin implements BiteAccess {
	@Shadow
	private int nibble;

	@Shadow
	private int timeUntilLured;

	@Shadow
	private int timeUntilHooked;

	@Shadow
	private @Nullable Entity hookedIn;

	@Shadow
	@Final
	private static EntityDataAccessor<Boolean> DATA_BITING;

	@Unique
	private boolean reelMatcha$announced;

	/** same as vanilla timeout behavior when a player loses a bite */
	@Override
	public void reelMatcha$loseBite() {
		nibble = 0;
		timeUntilLured = 0;
		timeUntilHooked = 0;
		((FishingHook) (Object) this).getEntityData().set(DATA_BITING, false);
	}

	/**
	 * using the rod presses the dial instead of reeling in while reeling a catch
	 */
	@Inject(method = "retrieve", at = @At("HEAD"), cancellable = true)
	private void reelMatcha$retrieve(ItemStack rod, CallbackInfoReturnable<Integer> cir) {
		FishingHook hook = (FishingHook) (Object) this;
		if (FishingSessions.isLanding() || !(hook.getPlayerOwner() instanceof ServerPlayer))
			return;

		FishingSession session = FishingSessions.get(hook);
		if (session != null) {
			cir.setReturnValue(FishingSessions.press(session, rod));
		} else if (hookedIn == null && nibble > 0) {
			// discard if missing a session
			hook.discard();
			cir.setReturnValue(0);
		}
	}

	/**
	 * prevent the player from losing their bite while reeling, getting bites in empty chunks, or getting multiple bites at once
	 */
	@Inject(method = "catchingFish", at = @At("HEAD"), cancellable = true)
	private void reelMatcha$freezeBite(BlockPos pos, CallbackInfo ci) {
		FishingHook hook = (FishingHook) (Object) this;
		if (FishingSessions.get(hook) != null) {
			ci.cancel();
			return;
		}
		if (!(hook.level() instanceof ServerLevel level))
			return;
		// once it's in the water kick the whole thing off
		if (!reelMatcha$announced && hook.getPlayerOwner() instanceof ServerPlayer player) {
			reelMatcha$announced = true;
			FishingSessions.announceWaters(player, hook);
		}
		if (!FishingSpots.get(level).isDepleted(level, pos))
			return;
		// if it gets interrupted (maybe the water got removed)
		if (nibble > 0)
			reelMatcha$loseBite();
		ci.cancel();
	}

	/**
	 * open the dial when the fish bites
	 */
	@Inject(method = "catchingFish", at = @At("RETURN"))
	private void reelMatcha$openOnBite(BlockPos pos, CallbackInfo ci) {
		FishingHook hook = (FishingHook) (Object) this;
		if (nibble > 0 && FishingSessions.get(hook) == null && hook.getPlayerOwner() instanceof ServerPlayer player)
			FishingSessions.start(player, hook);
	}
}
