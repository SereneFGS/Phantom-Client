package dev.phantom.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;


import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.LivingEntity;

import dev.phantom.client.module.Modules;
import dev.phantom.client.util.Rotations;

@Mixin(LivingEntity.class)
public abstract class LivingEntityMixin {
	/** Sprint-Sprung: Schwung in Laufrichtung, auch wenn Scaffold den Blick gedreht hat. */
	@WrapOperation(method = "jumpFromGround()V",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;getYRot()F"))
	private float phantom$jumpDirection(LivingEntity entity, Operation<Float> original) {
		float yaw = original.call(entity);
		return entity == Minecraft.getInstance().player ? Rotations.jumpYaw(yaw) : yaw;
	}

	/** HighJump: höhere Absprung-Geschwindigkeit. */
	@ModifyReturnValue(method = "getJumpPower()F", at = @At("RETURN"))
	private float phantom$highJump(float original) {
		if (Modules.HIGH_JUMP == null || (Object) this != Minecraft.getInstance().player) {
			return original;
		}
		return Modules.HIGH_JUMP.jumpPower(original);
	}

	/** Step: höhere Stufenhöhe nur für den eigenen Spieler. */
	@ModifyReturnValue(method = "maxUpStep()F", at = @At("RETURN"))
	private float phantom$stepHeight(float original) {
		if (Modules.STEP == null || (Object) this != Minecraft.getInstance().player) {
			return original;
		}
		return Modules.STEP.adjustStepHeight(original);
	}
}
