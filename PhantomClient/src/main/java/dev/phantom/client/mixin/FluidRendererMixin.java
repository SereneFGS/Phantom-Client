package dev.phantom.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.FluidRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;

import dev.phantom.client.module.Modules;

@Mixin(FluidRenderer.class)
public abstract class FluidRendererMixin {
	/** Xray: Wasser ausblenden, Lava je nach Einstellung zeigen. */
	@WrapOperation(
		method = "tesselate(Lnet/minecraft/client/renderer/block/BlockAndTintGetter;Lnet/minecraft/core/BlockPos;Lnet/minecraft/client/renderer/block/FluidRenderer$Output;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/material/FluidState;)V",
		at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/renderer/block/FluidRenderer;isFaceOccludedByNeighbor(Lnet/minecraft/core/Direction;FLnet/minecraft/world/level/block/state/BlockState;)Z"))
	private boolean phantom$xrayFluid(Direction side, float height, BlockState neighborState,
		Operation<Boolean> original, BlockAndTintGetter level, BlockPos pos, FluidRenderer.Output output,
		BlockState blockState, FluidState fluidState) {
		if (Modules.XRAY != null) {
			Boolean draw = Modules.XRAY.shouldDrawSide(blockState);
			if (draw != null) {
				return !draw;
			}
		}
		return original.call(side, height, neighborState);
	}
}
