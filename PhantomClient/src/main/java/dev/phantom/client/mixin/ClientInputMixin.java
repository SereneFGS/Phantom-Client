package dev.phantom.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.ClientInput;
import net.minecraft.client.player.LocalPlayer;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;

import dev.phantom.client.util.Rotations;

@Mixin(ClientInput.class)
public abstract class ClientInputMixin {
	/** Sprinten, obwohl der Spieler woanders hinschaut (Scaffold). */
	@ModifyReturnValue(method = "hasForwardImpulse()Z", at = @At("RETURN"))
	private boolean phantom$sprint(boolean original) {
		LocalPlayer player = Minecraft.getInstance().player;
		return player != null && player.input == (Object) this ? Rotations.forwardImpulse(original) : original;
	}
}
