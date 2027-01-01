package dev.vanta.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;

import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.world.entity.Entity;

import dev.vanta.client.render.SeenThroughWalls;

@Mixin(EntityRenderDispatcher.class)
public abstract class EntityRenderDispatcherMixin {
	/** ESP und Wallhack: Ziele im Sichtfeld immer zeichnen, auch wenn sie weit weg oder (mit Sodium) verdeckt sind. */
	@ModifyReturnValue(method = "shouldRender", at = @At("RETURN"))
	private boolean vanta$keepTargets(boolean original, Entity entity, Frustum culler, double camX, double camY,
		double camZ) {
		return original || SeenThroughWalls.contains(entity) && culler.isVisible(entity.getBoundingBox().inflate(0.5));
	}
}
