package dev.tryhide.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import net.minecraft.client.player.ClientInput;
import net.minecraft.client.player.LocalPlayer;

import dev.tryhide.client.module.Modules;

@Mixin(LocalPlayer.class)
public abstract class LocalPlayerMixin {
	@Unique
	private ClientInput tryhide$realInput;

	@Unique
	private int tryhide$swapDepth;

	/** Freecam: Während des Spieler-Ticks eine leere Eingabe verwenden, damit der Körper stehen bleibt. */
	@Inject(method = {"tick()V", "rideTick()V"}, at = @At("HEAD"))
	private void tryhide$swapInput(CallbackInfo ci) {
		if (tryhide$swapDepth > 0) {
			tryhide$swapDepth++;
			return;
		}
		if (Modules.FREECAM == null || !Modules.FREECAM.isActive()) {
			return;
		}
		LocalPlayer self = (LocalPlayer) (Object) this;
		tryhide$swapDepth = 1;
		tryhide$realInput = self.input;
		self.input = new ClientInput();
	}

	@Inject(method = {"tick()V", "rideTick()V"}, at = @At("RETURN"))
	private void tryhide$restoreInput(CallbackInfo ci) {
		if (tryhide$swapDepth == 0) {
			return;
		}
		tryhide$swapDepth--;
		if (tryhide$swapDepth == 0 && tryhide$realInput != null) {
			((LocalPlayer) (Object) this).input = tryhide$realInput;
			tryhide$realInput = null;
		}
	}

	@Inject(method = "isShiftKeyDown()Z", at = @At("HEAD"), cancellable = true)
	private void tryhide$noSneakInFreecam(CallbackInfoReturnable<Boolean> cir) {
		if (Modules.FREECAM != null && Modules.FREECAM.isActive()) {
			cir.setReturnValue(false);
		}
	}
}
