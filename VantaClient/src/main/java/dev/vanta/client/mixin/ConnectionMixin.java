package dev.vanta.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import io.netty.channel.ChannelHandlerContext;

import net.minecraft.network.Connection;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundBundlePacket;

import dev.vanta.client.module.ModuleRunner;
import dev.vanta.client.module.Modules;
import dev.vanta.client.util.PopTracker;

/** Empfangene Pakete beobachten (PopTracker) und für BackTrack zurückhalten. Läuft im Netzwerk-Thread. */
@Mixin(Connection.class)
public abstract class ConnectionMixin {
	@Inject(method = "channelRead0(Lio/netty/channel/ChannelHandlerContext;Lnet/minecraft/network/protocol/Packet;)V",
		at = @At(value = "INVOKE",
			target = "Lnet/minecraft/network/Connection;genericsFtw(Lnet/minecraft/network/protocol/Packet;Lnet/minecraft/network/PacketListener;)V",
			shift = At.Shift.BEFORE))
	private void vanta$onPacket(ChannelHandlerContext ctx, Packet<?> packet, CallbackInfo ci) {
		if (packet instanceof ClientboundBundlePacket bundle) {
			for (Packet<?> sub : bundle.subPackets()) {
				PopTracker.onPacket(sub);
			}
		} else {
			PopTracker.onPacket(packet);
		}
	}

	/** BackTrack: Bewegungs-Pakete anderer Wesen zurückhalten, statt sie sofort anzuwenden. */
	@Inject(method = "channelRead0(Lio/netty/channel/ChannelHandlerContext;Lnet/minecraft/network/protocol/Packet;)V",
		at = @At(value = "INVOKE",
			target = "Lnet/minecraft/network/Connection;genericsFtw(Lnet/minecraft/network/protocol/Packet;Lnet/minecraft/network/PacketListener;)V",
			shift = At.Shift.BEFORE),
		cancellable = true, require = 0)
	private void vanta$backTrack(ChannelHandlerContext ctx, Packet<?> packet, CallbackInfo ci) {
		if (ModuleRunner.ask(Modules.BACK_TRACK, false, m -> m.intercept(packet))) {
			ci.cancel();
		}
	}

	/** Knockback Delay: eigenen Rückstoß zurückhalten und später anwenden. */
	@Inject(method = "channelRead0(Lio/netty/channel/ChannelHandlerContext;Lnet/minecraft/network/protocol/Packet;)V",
		at = @At(value = "INVOKE",
			target = "Lnet/minecraft/network/Connection;genericsFtw(Lnet/minecraft/network/protocol/Packet;Lnet/minecraft/network/PacketListener;)V",
			shift = At.Shift.BEFORE),
		cancellable = true, require = 0)
	private void vanta$knockbackDelay(ChannelHandlerContext ctx, Packet<?> packet, CallbackInfo ci) {
		if (!ci.isCancelled() && ModuleRunner.ask(Modules.KNOCKBACK_DELAY, false, m -> m.intercept(packet))) {
			ci.cancel();
		}
	}
}
