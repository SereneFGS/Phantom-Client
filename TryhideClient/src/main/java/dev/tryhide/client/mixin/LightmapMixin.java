package dev.tryhide.client.mixin;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.GpuTexture;

import net.minecraft.client.renderer.Lightmap;
import net.minecraft.client.renderer.state.LightmapRenderState;
import net.minecraft.util.ARGB;

import dev.tryhide.client.module.Modules;

@Mixin(Lightmap.class)
public abstract class LightmapMixin {
	@Shadow
	@Final
	private GpuTexture texture;

	/** Fullbright: Lightmap komplett weiß statt berechnet. */
	@Inject(method = "render", at = @At("HEAD"), cancellable = true)
	private void tryhide$fullbright(LightmapRenderState renderState, CallbackInfo ci) {
		if ((Modules.FULLBRIGHT != null && Modules.FULLBRIGHT.isEnabled())
			|| (Modules.XRAY != null && Modules.XRAY.isTransparent())) {
			RenderSystem.getDevice().createCommandEncoder().clearColorTexture(texture, ARGB.color(255, 255, 255, 255));
			ci.cancel();
		}
	}
}
