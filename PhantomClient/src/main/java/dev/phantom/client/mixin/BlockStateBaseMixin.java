package dev.phantom.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockBehaviour.BlockStateBase;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.EntityCollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import dev.phantom.client.module.Modules;

@Mixin(BlockStateBase.class)
public abstract class BlockStateBaseMixin {
	@Shadow
	public abstract FluidState getFluidState();

	/** Xray: keine Abdunklung durch Nachbarblöcke (Ambient Occlusion), damit Erze hell sind. */
	@Inject(
		method = "getShadeBrightness(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;)F",
		at = @At("HEAD"), // vor Iris, das den Wert am Ende selbst ersetzt
		cancellable = true)
	private void phantom$xrayBright(BlockGetter level, BlockPos pos, CallbackInfoReturnable<Float> cir) {
		if (Modules.XRAY != null && Modules.XRAY.isTransparent()) {
			cir.setReturnValue(1F);
		}
	}

	/** Jesus: Wasser und Lava sind für den eigenen Spieler fest. */
	@Inject(
		method = "getCollisionShape(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/phys/shapes/CollisionContext;)Lnet/minecraft/world/phys/shapes/VoxelShape;",
		at = @At("HEAD"),
		cancellable = true)
	private void phantom$solidFluids(BlockGetter level, BlockPos pos, CollisionContext context,
		CallbackInfoReturnable<VoxelShape> cir) {
		if (Modules.JESUS == null || !Modules.JESUS.isEnabled()) {
			return;
		}
		FluidState fluid = getFluidState();
		if (fluid.isEmpty()) {
			return;
		}
		if (!(context instanceof EntityCollisionContext entityContext)
			|| entityContext.getEntity() != Minecraft.getInstance().player) {
			return;
		}
		if (Modules.JESUS.shouldBeSolid(fluid.is(FluidTags.LAVA))) {
			cir.setReturnValue(Shapes.block());
		}
	}
}
