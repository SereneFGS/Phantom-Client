package dev.phantom.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import net.minecraft.client.renderer.SectionOcclusionGraph;
import net.minecraft.client.renderer.chunk.SectionMesh;
import net.minecraft.core.Direction;

import dev.phantom.client.module.Modules;

@Mixin(SectionOcclusionGraph.class)
public abstract class SectionOcclusionGraphMixin {
	/** Freecam: Occlusion-Culling aus, damit man in Blöcken nicht ins Leere schaut. */
	@WrapOperation(method = "runUpdates",
		at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/renderer/chunk/SectionMesh;facesCanSeeEachother(Lnet/minecraft/core/Direction;Lnet/minecraft/core/Direction;)Z"))
	private boolean phantom$noCulling(SectionMesh mesh, Direction from, Direction to, Operation<Boolean> original) {
		if ((Modules.FREECAM != null && Modules.FREECAM.isActive())
			|| (Modules.XRAY != null && Modules.XRAY.isTransparent())) {
			return true;
		}
		return original.call(mesh, from, to);
	}
}
