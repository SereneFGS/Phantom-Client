package dev.tryhide.client.mixin;

import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.world.entity.Entity;

import dev.tryhide.client.module.Modules;
import dev.tryhide.client.modules.render.ESP;

@Mixin(EntityRenderer.class)
public abstract class EntityRendererMixin<T extends Entity, S extends EntityRenderState> {
	/** Setzt die Glow-Farbe für ESP, direkt nachdem Vanilla sie berechnet hat. */
	@Inject(method = "extractRenderState",
		at = @At(value = "FIELD",
			target = "Lnet/minecraft/client/renderer/entity/state/EntityRenderState;outlineColor:I",
			opcode = Opcodes.PUTFIELD,
			shift = At.Shift.AFTER))
	private void tryhide$espColor(T entity, S state, float partialTicks, CallbackInfo ci) {
		ESP esp = Modules.ENTITY_ESP;
		if (esp == null || !esp.usesGlow()) {
			return;
		}
		int color = esp.getColor(entity);
		if (color != 0) {
			state.outlineColor = color;
		}
	}
}
