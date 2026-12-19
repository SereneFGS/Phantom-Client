package dev.phantom.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.world.entity.LivingEntity;

import dev.phantom.client.module.Modules;

@Mixin(LivingEntityRenderer.class)
public abstract class LivingEntityRendererMixin {
	/** Blendet normale Namen aus, wenn ESP eigene Nametags zeichnet. */
	@Inject(method = "shouldShowName(Lnet/minecraft/world/entity/LivingEntity;D)Z", at = @At("HEAD"), cancellable = true)
	private void phantom$hideVanillaName(LivingEntity entity, double distanceSq, CallbackInfoReturnable<Boolean> cir) {
		if ((Modules.ENTITY_ESP != null && Modules.ENTITY_ESP.hidesVanillaName(entity))
			|| (Modules.NAME_TAGS != null && Modules.NAME_TAGS.hidesVanillaName(entity))) {
			cir.setReturnValue(false);
		}
	}
}
