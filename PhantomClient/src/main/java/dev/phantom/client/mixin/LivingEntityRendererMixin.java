package dev.phantom.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.entity.LivingEntity;

import com.mojang.blaze3d.vertex.PoseStack;

import dev.phantom.client.modules.render.Wallhack;
import dev.phantom.client.render.PhantomRenderTypes;

import dev.phantom.client.module.ModuleRunner;
import dev.phantom.client.module.Modules;

@Mixin(LivingEntityRenderer.class)
public abstract class LivingEntityRendererMixin {
	@Shadow
	protected EntityModel<LivingEntityRenderState> model;

	/** Wallhack: Farben am Wesen merken, solange es gezeichnet wird. */
	@Inject(method = "extractRenderState(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;F)V",
		at = @At("TAIL"))
	private void phantom$chamsColors(LivingEntity entity, LivingEntityRenderState state, float partialTicks,
		CallbackInfo ci) {
		state.setData(Wallhack.KEY, ModuleRunner.ask(Modules.WALLHACK, null, m -> m.colorsFor(entity)));
	}

	/** Wallhack: den Körper zusätzlich farbig zeichnen. Vor den Rüstungs-Ebenen steht die Position schon fest. */
	@Inject(method = "submit(Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/level/CameraRenderState;)V",
		at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/renderer/entity/LivingEntityRenderer;shouldRenderLayers(Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;)Z"))
	private void phantom$chams(LivingEntityRenderState state, PoseStack poseStack, SubmitNodeCollector collector,
		CameraRenderState camera, CallbackInfo ci) {
		Wallhack.Colors colors = state.getData(Wallhack.KEY);
		if (colors == null) {
			return;
		}
		// Verdeckter Teil vor allen Wesen: dann liegen nur Blöcke im Weg, nicht der eigene Körper
		if ((colors.hidden() >>> 24) > 0) {
			phantom$body(collector, -100, state, poseStack, true, colors.hidden());
		}
		if ((colors.visible() >>> 24) > 0) {
			phantom$body(collector, 100, state, poseStack, false, colors.visible());
		}
	}

	@Unique
	private void phantom$body(SubmitNodeCollector collector, int order, LivingEntityRenderState state, PoseStack poseStack,
		boolean hidden, int color) {
		collector.order(order).submitModel(model, state, poseStack, PhantomRenderTypes.chams(hidden),
			LightCoordsUtil.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, color, null, 0, null);
	}

	/** Blendet normale Namen aus, wenn ESP eigene Nametags zeichnet. */
	@Inject(method = "shouldShowName(Lnet/minecraft/world/entity/LivingEntity;D)Z", at = @At("HEAD"), cancellable = true)
	private void phantom$hideVanillaName(LivingEntity entity, double distanceSq, CallbackInfoReturnable<Boolean> cir) {
		if ((Modules.ENTITY_ESP != null && Modules.ENTITY_ESP.hidesVanillaName(entity))
			|| (Modules.NAME_TAGS != null && Modules.NAME_TAGS.hidesVanillaName(entity))) {
			cir.setReturnValue(false);
		}
	}
}
