package dev.phantom.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import net.minecraft.client.player.LocalPlayer;

import dev.phantom.client.module.Modules;

/** NoSlow: keine Verlangsamung beim Essen, Trinken oder Blocken. */
@Mixin(LocalPlayer.class)
public abstract class NoSlowMixin {
	@Unique
	private static boolean phantom$items() {
		return Modules.NO_SLOW != null && Modules.NO_SLOW.isEnabled() && Modules.NO_SLOW.items.isOn();
	}

	@WrapOperation(method = "aiStep()V",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/LocalPlayer;isSlowDueToUsingItem()Z",
			ordinal = 0))
	private boolean phantom$aiStep(LocalPlayer instance, Operation<Boolean> original) {
		return !phantom$items() && original.call(instance);
	}

	@WrapOperation(method = "modifyInput(Lnet/minecraft/world/phys/Vec2;)Lnet/minecraft/world/phys/Vec2;",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/LocalPlayer;isUsingItem()Z", ordinal = 0))
	private boolean phantom$modifyInput(LocalPlayer instance, Operation<Boolean> original) {
		return !phantom$items() && original.call(instance);
	}

	@WrapOperation(method = "canStartSprinting()Z",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/LocalPlayer;isSlowDueToUsingItem()Z",
			ordinal = 0))
	private boolean phantom$canSprint(LocalPlayer instance, Operation<Boolean> original) {
		return !phantom$items() && original.call(instance);
	}
}
