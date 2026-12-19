package dev.tryhide.client.mixin;

import java.util.List;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.BlockQuadOutput;
import net.minecraft.client.renderer.block.ModelBlockRenderer;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;

import dev.tryhide.client.module.Modules;

@Mixin(ModelBlockRenderer.class)
public abstract class ModelBlockRendererMixin {
	/** Xray: Seiten nur bei Erzen zeichnen, alle anderen Blöcke unsichtbar. */
	@WrapOperation(
		method = "shouldRenderFace(Lnet/minecraft/client/renderer/block/BlockAndTintGetter;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/core/Direction;Lnet/minecraft/core/BlockPos;)Z",
		at = @At(value = "INVOKE",
			target = "Lnet/minecraft/world/level/block/Block;shouldRenderFace(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/core/Direction;)Z"))
	private boolean tryhide$xrayFace(BlockState state, BlockState otherState, Direction side,
		Operation<Boolean> original, BlockAndTintGetter level, BlockState sameState, Direction sameSide,
		BlockPos neighborPos) {
		if (Modules.XRAY != null) {
			Boolean draw = Modules.XRAY.shouldDrawSide(state);
			if (draw != null) {
				return draw;
			}
		}
		return original.call(state, otherState, side);
	}

	/** Xray: auch die nicht gecullten Flächen (z. B. Gras, Blumen) ausblenden. */
	@WrapOperation(method = {
		"tesselateFlat(Lnet/minecraft/client/renderer/block/BlockQuadOutput;FFFLjava/util/List;Lnet/minecraft/client/renderer/block/BlockAndTintGetter;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/core/BlockPos;)V",
		"tesselateAmbientOcclusion(Lnet/minecraft/client/renderer/block/BlockQuadOutput;FFFLjava/util/List;Lnet/minecraft/client/renderer/block/BlockAndTintGetter;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/core/BlockPos;)V"},
		at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/renderer/block/dispatch/BlockStateModelPart;getQuads(Lnet/minecraft/core/Direction;)Ljava/util/List;",
			ordinal = 1))
	private List<BakedQuad> tryhide$xrayUnculled(BlockStateModelPart part, Direction direction,
		Operation<List<BakedQuad>> original, BlockQuadOutput output, float x, float y, float z,
		List<BlockStateModelPart> parts, BlockAndTintGetter level, BlockState state, BlockPos pos) {
		if (Modules.XRAY != null && Boolean.FALSE.equals(Modules.XRAY.shouldDrawSide(state))) {
			return List.of();
		}
		return original.call(part, direction);
	}
}
