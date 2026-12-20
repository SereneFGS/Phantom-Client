package dev.phantom.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import net.minecraft.client.player.ClientInput;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.HitResult;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;

import dev.phantom.client.module.ModuleRunner;
import dev.phantom.client.module.Modules;
import dev.phantom.client.util.Rotations;

@Mixin(LocalPlayer.class)
public abstract class LocalPlayerMixin {
	@Unique
	private ClientInput phantom$realInput;

	@Unique
	private int phantom$swapDepth;

	/** Freecam: Während des Spieler-Ticks eine leere Eingabe verwenden, damit der Körper stehen bleibt. */
	@Inject(method = {"tick()V", "rideTick()V"}, at = @At("HEAD"))
	private void phantom$swapInput(CallbackInfo ci) {
		if (phantom$swapDepth > 0) {
			phantom$swapDepth++;
			return;
		}
		if (Modules.FREECAM == null || !Modules.FREECAM.isActive()) {
			return;
		}
		LocalPlayer self = (LocalPlayer) (Object) this;
		phantom$swapDepth = 1;
		phantom$realInput = self.input;
		self.input = new ClientInput();
	}

	@Inject(method = {"tick()V", "rideTick()V"}, at = @At("RETURN"))
	private void phantom$restoreInput(CallbackInfo ci) {
		if (phantom$swapDepth == 0) {
			return;
		}
		phantom$swapDepth--;
		if (phantom$swapDepth == 0 && phantom$realInput != null) {
			((LocalPlayer) (Object) this).input = phantom$realInput;
			phantom$realInput = null;
		}
	}

	/** HitThroughWebs: Spinnweben und Pflanzen beim Zielen überspringen. */
	@ModifyReturnValue(method = "raycastHitResult", at = @At("RETURN"))
	private HitResult phantom$hitThroughWebs(HitResult original, float partialTicks, Entity camera) {
		return ModuleRunner.ask(Modules.HIT_THROUGH_WEBS, original, m -> m.adjust(original, camera, partialTicks,
			((LocalPlayer) (Object) this).entityInteractionRange()));
	}

	/** Silent-Drehung: nur während des Spieler-Ticks schaut der Spieler in die unsichtbare Richtung. */
	@Inject(method = "tick()V", at = @At("HEAD"))
	private void phantom$beginRotation(CallbackInfo ci) {
		Rotations.beginPlayerTick((LocalPlayer) (Object) this);
	}

	@Inject(method = "tick()V", at = @At("RETURN"))
	private void phantom$endRotation(CallbackInfo ci) {
		Rotations.endPlayerTick((LocalPlayer) (Object) this);
	}

	@Inject(method = "isShiftKeyDown()Z", at = @At("HEAD"), cancellable = true)
	private void phantom$noSneakInFreecam(CallbackInfoReturnable<Boolean> cir) {
		if (Modules.FREECAM != null && Modules.FREECAM.isActive()) {
			cir.setReturnValue(false);
		}
	}
}
