package dev.tryhide.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;

import dev.tryhide.client.module.Modules;

/**
 * Xray, wenn Fabrics Renderer "Indigo" die Blockmodelle zeichnet (Fabric API ist installiert).
 */
@Pseudo
@Mixin(targets = "net.fabricmc.fabric.impl.client.indigo.renderer.render.AltModelBlockRendererImpl", remap = false)
public abstract class IndigoBlockRendererMixin {
	@Shadow
	private BlockState blockState;

	@Inject(method = "shouldCullFace", at = @At("HEAD"), require = 0, cancellable = true)
	private void tryhide$xrayCull(Direction face, CallbackInfoReturnable<Boolean> cir) {
		if (Modules.XRAY == null) {
			return;
		}
		Boolean draw = Modules.XRAY.shouldDrawSide(blockState);
		if (draw != null) {
			cir.setReturnValue(!draw);
		}
	}
}
