package dev.phantom.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;


import com.llamalad7.mixinextras.injector.ModifyReturnValue;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.LivingEntity;

import dev.phantom.client.module.Modules;

@Mixin(LivingEntity.class)
public abstract class LivingEntityMixin {
	/** Step: höhere Stufenhöhe nur für den eigenen Spieler. */
	@ModifyReturnValue(method = "maxUpStep()F", at = @At("RETURN"))
	private float phantom$stepHeight(float original) {
		if (Modules.STEP == null || (Object) this != Minecraft.getInstance().player) {
			return original;
		}
		return Modules.STEP.adjustStepHeight(original);
	}
}
