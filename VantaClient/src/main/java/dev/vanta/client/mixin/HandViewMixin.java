package dev.vanta.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import dev.vanta.client.module.Modules;

/** Hand-Ansicht: Matrix vor dem Zeichnen von Item und Arm verändern. */
@Mixin(ItemInHandRenderer.class)
public abstract class HandViewMixin {
	@Inject(method = "renderArmWithItem",
		at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/renderer/ItemInHandRenderer;renderItem(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemDisplayContext;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;I)V",
			shift = At.Shift.BEFORE))
	private void vanta$item(AbstractClientPlayer player, float frameInterp, float xRot, InteractionHand hand,
		float attack, ItemStack itemStack, float inverseArmHeight, PoseStack poseStack,
		SubmitNodeCollector submitNodeCollector, int lightCoords, CallbackInfo ci) {
		if (Modules.HAND_VIEW != null && Modules.HAND_VIEW.isEnabled()) {
			Modules.HAND_VIEW.apply(poseStack, hand);
		}
		if (Modules.LOW_SHIELD != null) {
			Modules.LOW_SHIELD.apply(poseStack, player, hand, itemStack);
		}
	}

	@Inject(method = "renderArmWithItem",
		at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/renderer/ItemInHandRenderer;renderPlayerArm(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;IFFLnet/minecraft/world/entity/HumanoidArm;)V"))
	private void vanta$arm(AbstractClientPlayer player, float frameInterp, float xRot, InteractionHand hand,
		float attack, ItemStack itemStack, float inverseArmHeight, PoseStack poseStack,
		SubmitNodeCollector submitNodeCollector, int lightCoords, CallbackInfo ci) {
		if (Modules.HAND_VIEW != null && Modules.HAND_VIEW.isEnabled()) {
			Modules.HAND_VIEW.apply(poseStack, hand);
		}
	}

	@ModifyReturnValue(method = "shouldInstantlyReplaceVisibleItem", at = @At("RETURN"))
	private boolean vanta$noSwap(boolean original) {
		return original || Modules.HAND_VIEW != null && Modules.HAND_VIEW.isEnabled()
			&& Modules.HAND_VIEW.noSwapAnimation.isOn();
	}

	@Inject(method = "applyEatTransform",
		at = @At(value = "INVOKE", target = "Ljava/lang/Math;pow(DD)D", shift = At.Shift.BEFORE), cancellable = true)
	private void vanta$noEat(PoseStack poseStack, float frameInterp, HumanoidArm arm, ItemStack itemStack,
		Player player, CallbackInfo ci) {
		if (Modules.HAND_VIEW != null && Modules.HAND_VIEW.isEnabled() && Modules.HAND_VIEW.noEatAnimation.isOn()) {
			ci.cancel();
		}
	}
}
