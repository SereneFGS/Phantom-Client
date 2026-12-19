package dev.tryhide.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.client.multiplayer.ClientCommonPacketListenerImpl;
import net.minecraft.network.protocol.Packet;

import dev.tryhide.client.module.Modules;

/** Blink: ausgehende Bewegungs-Pakete festhalten, statt sie sofort zu schicken. */
@Mixin(ClientCommonPacketListenerImpl.class)
public abstract class ClientCommonPacketListenerImplMixin {
	@Inject(method = "send(Lnet/minecraft/network/protocol/Packet;)V", at = @At("HEAD"), cancellable = true, require = 0)
	private void tryhide$blink(Packet<?> packet, CallbackInfo ci) {
		if (Modules.BLINK != null && Modules.BLINK.intercept(packet)) {
			ci.cancel();
		}
	}
}
