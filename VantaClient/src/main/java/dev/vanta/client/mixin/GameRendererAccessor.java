package dev.vanta.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.state.level.CameraRenderState;

/** Das Wackeln der Kamera, damit {@link dev.vanta.client.render.Projection} es mitrechnen kann. */
@Mixin(GameRenderer.class)
public interface GameRendererAccessor {
	@Invoker("bobHurt")
	void vanta$bobHurt(CameraRenderState cameraState, PoseStack poseStack);

	@Invoker("bobView")
	void vanta$bobView(CameraRenderState cameraState, PoseStack poseStack);
}
