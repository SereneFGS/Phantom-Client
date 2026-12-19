package dev.phantom.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;

import net.minecraft.client.AttackIndicatorStatus;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;

import dev.phantom.client.module.Modules;

@Mixin(Gui.class)
public abstract class GuiMixin {
	/**
	 * NoCooldown: Anzeige am Fadenkreuz und neben der Hotbar ausblenden. Minecraft vergleicht die Einstellung mit
	 * CROSSHAIR bzw. HOTBAR. Mit null passt der Vergleich nie, und die Anzeige wird übersprungen.
	 */
	@ModifyExpressionValue(method = "extractCrosshair", at = @At(value = "FIELD",
		target = "Lnet/minecraft/client/AttackIndicatorStatus;CROSSHAIR:Lnet/minecraft/client/AttackIndicatorStatus;"))
	private AttackIndicatorStatus phantom$hideCrosshairCooldown(AttackIndicatorStatus original) {
		return Modules.NO_COOLDOWN != null && Modules.NO_COOLDOWN.hidesIndicator() ? null : original;
	}

	@ModifyExpressionValue(method = "extractItemHotbar", at = @At(value = "FIELD",
		target = "Lnet/minecraft/client/AttackIndicatorStatus;HOTBAR:Lnet/minecraft/client/AttackIndicatorStatus;"))
	private AttackIndicatorStatus phantom$hideHotbarCooldown(AttackIndicatorStatus original) {
		return Modules.NO_COOLDOWN != null && Modules.NO_COOLDOWN.hidesIndicator() ? null : original;
	}

	@Inject(
		method = "extractTextureOverlay(Lnet/minecraft/client/gui/GuiGraphicsExtractor;Lnet/minecraft/resources/Identifier;F)V",
		at = @At("HEAD"),
		cancellable = true)
	private void phantom$noOverlays(GuiGraphicsExtractor graphics, Identifier texture, float opacity, CallbackInfo ci) {
		if (texture == null || Modules.NO_RENDER == null) {
			return;
		}
		String path = texture.getPath();
		if (path.equals("textures/misc/pumpkinblur.png") && Modules.NO_RENDER.hides(Modules.NO_RENDER.pumpkin)) {
			ci.cancel();
		} else if (path.equals("textures/misc/powder_snow_outline.png")
			&& Modules.NO_RENDER.hides(Modules.NO_RENDER.powderSnow)) {
			ci.cancel();
		}
	}
}
