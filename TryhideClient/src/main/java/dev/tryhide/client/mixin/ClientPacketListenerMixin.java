package dev.tryhide.client.mixin;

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

import dev.tryhide.client.module.Modules;

/**
 * Velocity: Bewegung vor und nach Rückstoß-Paketen vergleichen.
 *
 * Die Handler laufen zuerst kurz im Netzwerk-Thread (dort leiten sie sich nur an den Spiel-Thread weiter) und danach
 * richtig im Spiel-Thread. Deshalb wird nur im Spiel-Thread gemerkt.
 */
@Mixin(ClientPacketListener.class)
public abstract class ClientPacketListenerMixin {
	@Unique
	private Vec3 tryhide$motionBefore;
	@Unique
	private Vec3 tryhide$explosionBefore;

	@Unique
	private static boolean tryhide$onGameThread() {
		return Minecraft.getInstance().packetProcessor().isSameThread();
	}

	@Inject(method = "handleSetEntityMotion", at = @At("HEAD"), require = 0)
	private void tryhide$beforeMotion(ClientboundSetEntityMotionPacket packet, CallbackInfo ci) {
		if (tryhide$onGameThread() && Modules.VELOCITY != null) {
			tryhide$motionBefore = Modules.VELOCITY.capture(false);
		}
	}

	@Inject(method = "handleSetEntityMotion", at = @At("RETURN"), require = 0)
	private void tryhide$afterMotion(ClientboundSetEntityMotionPacket packet, CallbackInfo ci) {
		if (tryhide$onGameThread() && Modules.VELOCITY != null) {
			Modules.VELOCITY.apply(tryhide$motionBefore);
			tryhide$motionBefore = null;
		}
	}

	@Inject(method = "handleExplosion", at = @At("HEAD"), require = 0)
	private void tryhide$beforeExplosion(ClientboundExplodePacket packet, CallbackInfo ci) {
		if (tryhide$onGameThread() && Modules.VELOCITY != null) {
			tryhide$explosionBefore = Modules.VELOCITY.capture(true);
		}
	}

	@Inject(method = "handleExplosion", at = @At("RETURN"), require = 0)
	private void tryhide$afterExplosion(ClientboundExplodePacket packet, CallbackInfo ci) {
		if (tryhide$onGameThread() && Modules.VELOCITY != null) {
			Modules.VELOCITY.apply(tryhide$explosionBefore);
			tryhide$explosionBefore = null;
		}
	}
}
