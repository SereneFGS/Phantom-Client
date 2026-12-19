package dev.phantom.client.mixin;

import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;

import net.minecraft.client.renderer.fog.FogRenderer;

import dev.phantom.client.module.Modules;

@Mixin(FogRenderer.class)
public abstract class FogRendererMixin {
	/** Kein Nebel: Nebel beim Zeichnen ausschalten. */
	@ModifyExpressionValue(method = "getBuffer",
		at = @At(value = "FIELD", target = "Lnet/minecraft/client/renderer/fog/FogRenderer;fogEnabled:Z",
			opcode = Opcodes.GETSTATIC))
	private boolean phantom$noFog(boolean original) {
		return original && (Modules.NO_FOG == null || !Modules.NO_FOG.isEnabled());
	}
}
