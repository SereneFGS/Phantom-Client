package dev.phantom.client.mixin;

import dev.phantom.client.util.ChunkWatcher;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientLevel.class)
public abstract class ClientLevelMixin {
	/** Such-Module erfahren so von geänderten Blöcken und müssen nichts regelmäßig neu lesen. */
	@Inject(method = "sendBlockUpdated", at = @At("TAIL"))
	private void phantom$blockChanged(BlockPos pos, BlockState before, BlockState after, int flags, CallbackInfo ci) {
		ChunkWatcher.blockChanged(pos, before, after);
	}
}
