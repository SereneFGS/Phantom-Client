package dev.vanta.client.mixin;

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

import dev.vanta.client.module.ModuleRunner;
import dev.vanta.client.module.Modules;
import dev.vanta.client.util.Rotations;

@Mixin(LocalPlayer.class)
public abstract class LocalPlayerMixin {
	@Unique
	private ClientInput vanta$realInput;

	@Unique
	private int vanta$swapDepth;

	/** Freecam: Während des Spieler-Ticks eine leere Eingabe verwenden, damit der Körper stehen bleibt. */
	@Inject(method = {"tick()V", "rideTick()V"}, at = @At("HEAD"))
	private void vanta$swapInput(CallbackInfo ci) {
		if (vanta$swapDepth > 0) {
			vanta$swapDepth++;
			return;
		}
		if (Modules.FREECAM == null || !Modules.FREECAM.isActive()) {
			return;
		}
		LocalPlayer self = (LocalPlayer) (Object) this;
		vanta$swapDepth = 1;
		vanta$realInput = self.input;
		self.input = new ClientInput();
	}

	@Inject(method = {"tick()V", "rideTick()V"}, at = @At("RETURN"))
	private void vanta$restoreInput(CallbackInfo ci) {
		if (vanta$swapDepth == 0) {
			return;
		}
		vanta$swapDepth--;
		if (vanta$swapDepth == 0 && vanta$realInput != null) {
			((LocalPlayer) (Object) this).input = vanta$realInput;
			vanta$realInput = null;
		}
	}

	/** HitThroughWebs: Spinnweben und Pflanzen beim Zielen überspringen. */
	@ModifyReturnValue(method = "raycastHitResult", at = @At("RETURN"))
	private HitResult vanta$hitThroughWebs(HitResult original, float partialTicks, Entity camera) {
		return ModuleRunner.ask(Modules.HIT_THROUGH_WEBS, original, m -> m.adjust(original, camera, partialTicks,
			((LocalPlayer) (Object) this).entityInteractionRange()));
	}

	/** Silent-Drehung: nur während des Spieler-Ticks schaut der Spieler in die unsichtbare Richtung. */
	@Inject(method = "tick()V", at = @At("HEAD"))
	private void vanta$beginRotation(CallbackInfo ci) {
		Rotations.beginPlayerTick((LocalPlayer) (Object) this);
	}

	@Inject(method = "tick()V", at = @At("RETURN"))
	private void vanta$endRotation(CallbackInfo ci) {
		Rotations.endPlayerTick((LocalPlayer) (Object) this);
	}

	@Inject(method = "isShiftKeyDown()Z", at = @At("HEAD"), cancellable = true)
	private void vanta$noSneakInFreecam(CallbackInfoReturnable<Boolean> cir) {
		if (Modules.FREECAM != null && Modules.FREECAM.isActive()) {
			cir.setReturnValue(false);
		}
	}
}
