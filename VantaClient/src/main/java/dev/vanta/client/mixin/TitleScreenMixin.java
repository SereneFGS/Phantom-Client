package dev.vanta.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.LogoRenderer;
import net.minecraft.client.gui.screens.TitleScreen;

import dev.vanta.client.VantaClient;
import dev.vanta.client.gui.ClientFont;
import dev.vanta.client.gui.Draw;
import dev.vanta.client.gui.Theme;

@Mixin(TitleScreen.class)
public abstract class TitleScreenMixin {
	/** Eigenes Logo mit Namen über den Knöpfen. Sie beginnen immer bei einem Viertel der Höhe plus 48. */
	@WrapOperation(method = "extractRenderState", at = @At(value = "INVOKE",
		target = "Lnet/minecraft/client/gui/components/LogoRenderer;extractRenderState(Lnet/minecraft/client/gui/GuiGraphicsExtractor;IF)V"))
	private void vanta$logo(LogoRenderer logo, GuiGraphicsExtractor g, int width, float alpha, Operation<Void> original) {
		int buttons = g.guiHeight() / 4 + 48;
		int size = Math.min(120, buttons - 30);
		int y = Math.max(2, (buttons - size - 24) / 2);
		Draw.logo(g, (width - size) / 2, y, size, Theme.fade(0xFFFFFFFF, alpha));
		Font font = ClientFont.get(1.5f);
		String name = VantaClient.NAME.toUpperCase();
		g.pose().pushMatrix();
		g.pose().translate(width / 2f, y + size + 2);
		g.pose().scale(1.5f);
		g.text(font, name, -font.width(name) / 2, 0, Theme.fade(Theme.TEXT, alpha), false);
		g.pose().popMatrix();
	}

	/** Der gelbe Spruch passt nicht zum Logo. */
	@ModifyExpressionValue(method = "extractRenderState", at = @At(value = "INVOKE", target = "Ljava/lang/Boolean;booleanValue()Z",
		ordinal = 0))
	private boolean vanta$noSplash(boolean hidden) {
		return true;
	}
}
