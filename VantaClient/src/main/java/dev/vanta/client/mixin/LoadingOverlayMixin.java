package dev.vanta.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.pipeline.RenderPipeline;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.LoadingOverlay;
import net.minecraft.resources.Identifier;

import dev.vanta.client.gui.Draw;
import dev.vanta.client.gui.Theme;

/** Ladebildschirm: Rauch, Logo in der Mitte und ein schmaler Balken. */
@Mixin(LoadingOverlay.class)
public abstract class LoadingOverlayMixin {
	@Shadow
	private float currentProgress;

	@ModifyExpressionValue(method = "extractRenderState", at = @At(value = "INVOKE", target = "Ljava/util/function/IntSupplier;getAsInt()I"))
	private int vanta$background(int original) {
		return Theme.BACKGROUND;
	}

	/** Minecraft zeichnet sein Logo in zwei Hälften. Die linke wird zu unserem Bild, die rechte entfällt. */
	@WrapOperation(method = "extractRenderState", at = @At(value = "INVOKE",
		target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;blit(Lcom/mojang/blaze3d/pipeline/RenderPipeline;Lnet/minecraft/resources/Identifier;IIFFIIIIIII)V"))
	private void vanta$logo(GuiGraphicsExtractor g, RenderPipeline pipeline, Identifier texture, int x, int y, float u, float v,
		int w, int h, int regionW, int regionH, int textureW, int textureH, int color, Operation<Void> original) {
		if (v != 0f) {
			return;
		}
		float alpha = (color >>> 24) / 255f;
		Draw.smoke(g, g.guiWidth(), g.guiHeight(), alpha);
		int size = Math.min(g.guiWidth(), g.guiHeight()) * 11 / 20;
		Draw.logo(g, (g.guiWidth() - size) / 2, (g.guiHeight() - size) * 2 / 5, size, color);
	}

	@Inject(method = "extractProgressBar", at = @At("HEAD"), cancellable = true)
	private void vanta$progress(GuiGraphicsExtractor g, int x0, int y0, int x1, int y1, float fade, CallbackInfo ci) {
		ci.cancel();
		int w = Math.min(180, g.guiWidth() / 2);
		int x = (g.guiWidth() - w) / 2;
		int y = (y0 + y1) / 2 - 1;
		Draw.roundRect(g, x, y, x + w, y + 3, 1, Theme.fade(Theme.TRACK, fade));
		int filled = Math.round(w * currentProgress);
		if (filled > 2) {
			Draw.gradient(g, x, y, x + filled, y + 3, 1, Theme.fade(0xFF000000 | Theme.GRADIENT_TO, fade),
				Theme.fade(0xFF000000 | Theme.GRADIENT_FROM, fade));
		}
	}
}
