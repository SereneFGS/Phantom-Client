package dev.phantom.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;

import dev.phantom.client.module.Modules;

/** Xray mit Sodium: Alles außer den Erzen gar nicht erst zeichnen. */
@Pseudo
@Mixin(targets = "net.caffeinemc.mods.sodium.client.render.chunk.compile.pipeline.BlockRenderer", remap = false)
public abstract class SodiumBlockRendererMixin {
	@Inject(method = "renderModel", at = @At("HEAD"), require = 0, cancellable = true)
	private void phantom$xrayHide(BlockStateModel model, BlockState state, BlockPos pos, BlockPos origin,
		CallbackInfo ci) {
		if (Modules.XRAY != null && Boolean.FALSE.equals(Modules.XRAY.shouldDrawSide(state))) {
			ci.cancel();
		}
	}
}
