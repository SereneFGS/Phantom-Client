package dev.phantom.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.ScreenEffectRenderer;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;

import dev.phantom.client.module.Modules;

@Mixin(ScreenEffectRenderer.class)
public abstract class ScreenEffectRendererMixin {
	@Inject(
		method = "renderFire(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;Lnet/minecraft/client/renderer/texture/TextureAtlasSprite;)V",
		at = @At("HEAD"),
		cancellable = true)
	private static void phantom$noFire(PoseStack poseStack, MultiBufferSource buffers, TextureAtlasSprite sprite,
		CallbackInfo ci) {
		if (Modules.NO_RENDER != null && Modules.NO_RENDER.hides(Modules.NO_RENDER.fire)) {
			ci.cancel();
		}
	}

	@Inject(
		method = "renderWater(Lnet/minecraft/client/Minecraft;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;)V",
		at = @At("HEAD"),
		cancellable = true)
	private static void phantom$noWater(Minecraft client, PoseStack poseStack, MultiBufferSource buffers,
		CallbackInfo ci) {
		if (Modules.NO_RENDER != null && Modules.NO_RENDER.hides(Modules.NO_RENDER.water)) {
			ci.cancel();
		}
	}
}
