package dev.vanta.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;

import dev.vanta.client.gui.Draw;

@Mixin(Screen.class)
public abstract class ScreenMixin {
	@Shadow
	public int width;
	@Shadow
	public int height;

	/** Außerhalb einer Welt: Schwarz mit Rauch statt des Panoramas. */
	@Inject(method = "extractPanorama", at = @At("HEAD"), cancellable = true)
	private void vanta$background(GuiGraphicsExtractor g, float partialTicks, CallbackInfo ci) {
		Draw.background(g, width, height, 1f);
		ci.cancel();
	}
}
