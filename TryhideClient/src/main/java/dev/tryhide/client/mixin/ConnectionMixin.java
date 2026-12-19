package dev.tryhide.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import io.netty.channel.ChannelHandlerContext;

import net.minecraft.network.Connection;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundBundlePacket;

import dev.tryhide.client.module.Modules;
import dev.tryhide.client.util.PopTracker;

/** Empfangene Pakete beobachten (PopTracker) und für BackTrack zurückhalten. Läuft im Netzwerk-Thread. */
@Mixin(Connection.class)
public abstract class ConnectionMixin {
	@Inject(method = "channelRead0(Lio/netty/channel/ChannelHandlerContext;Lnet/minecraft/network/protocol/Packet;)V",
		at = @At(value = "INVOKE",
			target = "Lnet/minecraft/network/Connection;genericsFtw(Lnet/minecraft/network/protocol/Packet;Lnet/minecraft/network/PacketListener;)V",
			shift = At.Shift.BEFORE))
	private void tryhide$onPacket(ChannelHandlerContext ctx, Packet<?> packet, CallbackInfo ci) {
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
	private void tryhide$backTrack(ChannelHandlerContext ctx, Packet<?> packet, CallbackInfo ci) {
		if (Modules.BACK_TRACK != null && Modules.BACK_TRACK.intercept(packet)) {
			ci.cancel();
		}
	}
}
