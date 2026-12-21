package dev.vanta.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundExplodePacket;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.world.phys.Vec3;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;

import dev.vanta.client.module.Modules;
import dev.vanta.client.module.ModuleRunner;
import dev.vanta.client.util.ChunkWatcher;

/**
 * Velocity: Bewegung vor und nach Rückstoß-Paketen vergleichen.
 *
 * Die Handler laufen zuerst kurz im Netzwerk-Thread (dort leiten sie sich nur an den Spiel-Thread weiter) und danach
 * richtig im Spiel-Thread. Deshalb wird nur im Spiel-Thread gemerkt.
 */
@Mixin(ClientPacketListener.class)
public abstract class ClientPacketListenerMixin {
	@Unique
	private Vec3 vanta$motionBefore;
	@Unique
	private Vec3 vanta$explosionBefore;

	@Unique
	private static boolean vanta$onGameThread() {
		return Minecraft.getInstance().packetProcessor().isSameThread();
	}

	@Inject(method = "handleSetEntityMotion", at = @At("HEAD"), require = 0)
	private void vanta$beforeMotion(ClientboundSetEntityMotionPacket packet, CallbackInfo ci) {
		if (vanta$onGameThread() && Modules.VELOCITY != null) {
			vanta$motionBefore = Modules.VELOCITY.capture(false);
		}
	}

	@Inject(method = "handleSetEntityMotion", at = @At("RETURN"), require = 0)
	private void vanta$afterMotion(ClientboundSetEntityMotionPacket packet, CallbackInfo ci) {
		if (vanta$onGameThread() && Modules.VELOCITY != null) {
			Vec3 before = vanta$motionBefore;
			ModuleRunner.guard(Modules.VELOCITY, m -> m.apply(before));
			vanta$motionBefore = null;
		}
	}

	@Inject(method = "handleExplosion", at = @At("HEAD"), require = 0)
	private void vanta$beforeExplosion(ClientboundExplodePacket packet, CallbackInfo ci) {
		if (vanta$onGameThread() && Modules.VELOCITY != null) {
			vanta$explosionBefore = Modules.VELOCITY.capture(true);
		}
	}

	@Inject(method = "handleExplosion", at = @At("RETURN"), require = 0)
	private void vanta$afterExplosion(ClientboundExplodePacket packet, CallbackInfo ci) {
		if (vanta$onGameThread() && Modules.VELOCITY != null) {
			Vec3 before = vanta$explosionBefore;
			ModuleRunner.guard(Modules.VELOCITY, m -> m.apply(before));
			vanta$explosionBefore = null;
		}
	}

	/** Such-Module: neue Daten für einen Block, z. B. die Monsterart eines Spawners. */
	@Inject(method = "handleBlockEntityData", at = @At("RETURN"), require = 0)
	private void vanta$blockData(ClientboundBlockEntityDataPacket packet, CallbackInfo ci) {
		if (vanta$onGameThread()) {
			ChunkWatcher.blockDataChanged(packet.getPos());
		}
	}
}
