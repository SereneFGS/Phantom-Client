package dev.phantom.client.mixin;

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

import dev.phantom.client.module.Modules;

/**
 * Velocity: Bewegung vor und nach Rückstoß-Paketen vergleichen.
 *
 * Die Handler laufen zuerst kurz im Netzwerk-Thread (dort leiten sie sich nur an den Spiel-Thread weiter) und danach
 * richtig im Spiel-Thread. Deshalb wird nur im Spiel-Thread gemerkt.
 */
@Mixin(ClientPacketListener.class)
public abstract class ClientPacketListenerMixin {
	@Unique
	private Vec3 phantom$motionBefore;
	@Unique
	private Vec3 phantom$explosionBefore;

	@Unique
	private static boolean phantom$onGameThread() {
		return Minecraft.getInstance().packetProcessor().isSameThread();
	}

	@Inject(method = "handleSetEntityMotion", at = @At("HEAD"), require = 0)
	private void phantom$beforeMotion(ClientboundSetEntityMotionPacket packet, CallbackInfo ci) {
		if (phantom$onGameThread() && Modules.VELOCITY != null) {
			phantom$motionBefore = Modules.VELOCITY.capture(false);
		}
	}

	@Inject(method = "handleSetEntityMotion", at = @At("RETURN"), require = 0)
	private void phantom$afterMotion(ClientboundSetEntityMotionPacket packet, CallbackInfo ci) {
		if (phantom$onGameThread() && Modules.VELOCITY != null) {
			Modules.VELOCITY.apply(phantom$motionBefore);
			phantom$motionBefore = null;
		}
	}

	@Inject(method = "handleExplosion", at = @At("HEAD"), require = 0)
	private void phantom$beforeExplosion(ClientboundExplodePacket packet, CallbackInfo ci) {
		if (phantom$onGameThread() && Modules.VELOCITY != null) {
			phantom$explosionBefore = Modules.VELOCITY.capture(true);
		}
	}

	@Inject(method = "handleExplosion", at = @At("RETURN"), require = 0)
	private void phantom$afterExplosion(ClientboundExplodePacket packet, CallbackInfo ci) {
		if (phantom$onGameThread() && Modules.VELOCITY != null) {
			Modules.VELOCITY.apply(phantom$explosionBefore);
			phantom$explosionBefore = null;
		}
	}
}
