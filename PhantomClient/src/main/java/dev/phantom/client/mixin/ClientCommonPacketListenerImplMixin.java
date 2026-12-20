package dev.phantom.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.client.multiplayer.ClientCommonPacketListenerImpl;
import net.minecraft.network.protocol.Packet;

import dev.phantom.client.module.ModuleRunner;
import dev.phantom.client.module.Modules;

/** Blink: ausgehende Bewegungs-Pakete festhalten, statt sie sofort zu schicken. */
@Mixin(ClientCommonPacketListenerImpl.class)
public abstract class ClientCommonPacketListenerImplMixin {
	@Inject(method = "send(Lnet/minecraft/network/protocol/Packet;)V", at = @At("HEAD"), cancellable = true, require = 0)
	private void phantom$blink(Packet<?> packet, CallbackInfo ci) {
		if (ModuleRunner.ask(Modules.BLINK, false, m -> m.intercept(packet))) {
			ci.cancel();
		}
	}
}
