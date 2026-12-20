package dev.phantom.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;

import dev.phantom.client.module.Modules;

/** Freecam und Xray mit Sodium: Chunks hinter Wänden nicht weglassen. Gegenstück zu SectionOcclusionGraphMixin. */
@Pseudo
@Mixin(targets = "net.caffeinemc.mods.sodium.client.render.chunk.RenderSectionManager", remap = false)
public abstract class SodiumSectionManagerMixin {
	@ModifyReturnValue(method = "shouldUseOcclusionCulling", at = @At("RETURN"), require = 0)
	private boolean phantom$noCulling(boolean original) {
		return original && (Modules.FREECAM == null || !Modules.FREECAM.isActive())
			&& (Modules.XRAY == null || !Modules.XRAY.isTransparent());
	}
}
