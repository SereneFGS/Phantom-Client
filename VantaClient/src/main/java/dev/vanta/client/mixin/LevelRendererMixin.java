package dev.vanta.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;

import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.world.entity.Entity;

import dev.vanta.client.render.SeenThroughWalls;

@Mixin(LevelRenderer.class)
public abstract class LevelRendererMixin {
	/** ESP und Wallhack: Ziele auch in Chunk-Abschnitten zeichnen, die verdeckt und deshalb nicht gebaut sind. */
	@ModifyExpressionValue(method = "extractVisibleEntities",
		at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/renderer/LevelRenderer;isSectionCompiledAndVisible(Lnet/minecraft/core/BlockPos;)Z"))
	private boolean vanta$keepTargets(boolean original, @Local Entity entity) {
		return original || SeenThroughWalls.contains(entity);
	}
}
