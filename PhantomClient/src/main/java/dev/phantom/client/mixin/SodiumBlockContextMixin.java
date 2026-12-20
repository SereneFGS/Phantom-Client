package dev.phantom.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;

import dev.phantom.client.module.Modules;

/** Xray mit Sodium: bei Erzen auch die Seiten zeichnen, vor denen (unsichtbarer) Stein liegt. */
@Pseudo
@Mixin(targets = "net.caffeinemc.mods.sodium.client.render.model.AbstractBlockRenderContext", remap = false)
public abstract class SodiumBlockContextMixin {
	@Shadow
	protected BlockState state;

	@Inject(method = "shouldDrawSide", at = @At("HEAD"), require = 0, cancellable = true)
	private void phantom$xraySide(Direction face, CallbackInfoReturnable<Boolean> cir) {
		if (Modules.XRAY != null && Boolean.TRUE.equals(Modules.XRAY.shouldDrawSide(state))) {
			cir.setReturnValue(true);
		}
	}
}
