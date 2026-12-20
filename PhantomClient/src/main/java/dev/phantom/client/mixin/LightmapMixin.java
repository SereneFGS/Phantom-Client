package dev.phantom.client.mixin;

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

import dev.phantom.client.module.Modules;

@Mixin(Lightmap.class)
public abstract class LightmapMixin {
	@Shadow
	@Final
	private GpuTexture texture;

	/** Fullbright: überall dieselbe Helligkeit statt der berechneten. */
	@Inject(method = "render", at = @At("HEAD"), cancellable = true)
	private void phantom$fullbright(LightmapRenderState renderState, CallbackInfo ci) {
		boolean xray = Modules.XRAY != null && Modules.XRAY.isTransparent();
		if (xray || Modules.FULLBRIGHT != null && Modules.FULLBRIGHT.isEnabled()) {
			int level = xray ? 255 : Modules.FULLBRIGHT.level();
			RenderSystem.getDevice().createCommandEncoder().clearColorTexture(texture, ARGB.color(255, level, level, level));
			ci.cancel();
		}
	}
}
