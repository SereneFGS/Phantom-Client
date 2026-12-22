package dev.vanta.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.ScreenEffectRenderer;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;

import dev.vanta.client.module.Modules;

@Mixin(ScreenEffectRenderer.class)
public abstract class ScreenEffectRendererMixin {
	@Inject(
		method = "renderFire(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;Lnet/minecraft/client/renderer/texture/TextureAtlasSprite;)V",
		at = @At("HEAD"),
		cancellable = true)
	private static void vanta$noFire(PoseStack poseStack, MultiBufferSource buffers, TextureAtlasSprite sprite,
		CallbackInfo ci) {
		if (Modules.NO_RENDER != null && Modules.NO_RENDER.hides(Modules.NO_RENDER.fire)
			|| Modules.LOW_FIRE != null && Modules.LOW_FIRE.hides()) {
			ci.cancel();
		}
	}

	/** Low Fire: Feuer tiefer schieben. Im Original ist das y -0.3. */
	@ModifyArg(
		method = "renderFire(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;Lnet/minecraft/client/renderer/texture/TextureAtlasSprite;)V",
		at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;translate(FFF)V"),
		index = 1, require = 0)
	private static float vanta$lowFireY(float y) {
		return Modules.LOW_FIRE != null ? Modules.LOW_FIRE.offsetY(y) : y;
	}

	/** Low Fire: Feuer durchsichtiger. */
	@ModifyArg(
		method = "renderFire(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;Lnet/minecraft/client/renderer/texture/TextureAtlasSprite;)V",
		at = @At(value = "INVOKE",
			target = "Lcom/mojang/blaze3d/vertex/VertexConsumer;setColor(FFFF)Lcom/mojang/blaze3d/vertex/VertexConsumer;"),
		index = 3, require = 0)
	private static float vanta$lowFireAlpha(float alpha) {
		return Modules.LOW_FIRE != null ? Modules.LOW_FIRE.alpha(alpha) : alpha;
	}

	@Inject(
		method = "renderWater(Lnet/minecraft/client/Minecraft;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;)V",
		at = @At("HEAD"),
		cancellable = true)
	private static void vanta$noWater(Minecraft client, PoseStack poseStack, MultiBufferSource buffers,
		CallbackInfo ci) {
		if (Modules.NO_RENDER != null && Modules.NO_RENDER.hides(Modules.NO_RENDER.water)) {
			ci.cancel();
		}
	}
}
