package dev.phantom.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;

import net.minecraft.world.level.block.state.BlockState;

import dev.phantom.client.module.Modules;

/** Xray mit Sodium: Wasser ausblenden, Lava je nach Einstellung auch hinter Stein zeigen. */
@Pseudo
@Mixin(targets = "net.caffeinemc.mods.sodium.client.render.chunk.compile.pipeline.DefaultFluidRenderer", remap = false)
public abstract class SodiumFluidRendererMixin {
	@Inject(method = "render", at = @At("HEAD"), require = 0, cancellable = true)
	private void phantom$xrayHide(CallbackInfo ci, @Local(argsOnly = true) BlockState state) {
		if (Modules.XRAY != null && Boolean.FALSE.equals(Modules.XRAY.shouldDrawSide(state))) {
			ci.cancel();
		}
	}

	@ModifyExpressionValue(method = {"isFullBlockFluidSideVisible", 
		"isFluidSideExposed(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/core/Direction;F)Z"}, require = 0,
		at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/state/BlockState;canOcclude()Z"))
	private boolean phantom$xrayExposed(boolean original) {
		return original && (Modules.XRAY == null || !Modules.XRAY.isTransparent());
	}
}
