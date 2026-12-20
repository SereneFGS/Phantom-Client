package dev.phantom.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import dev.phantom.client.module.Modules;
import dev.phantom.client.util.Placement;
import dev.phantom.client.util.Smash;

/**
 * Hängt sich an jeden Schlag ({@code MultiPlayerGameMode.attack}), egal ob von dir, KillAura, TriggerBot oder
 * AutoClicker.
 *
 * Davor: HitSelect (darf den Schlag abbrechen), AutoSwap (beste Waffe), WTap (Sprint merken), Criticals (Krit-Pakete),
 * Smash (Mace-Treffer merken).
 * Danach: WTap (Sprint zurücksetzen), BackTrack (Kampf erkannt).
 */
@Mixin(MultiPlayerGameMode.class)
public abstract class MultiPlayerGameModeMixin {
	/** Spoof: dem Server einen anderen Hotbar-Slot melden, als man selbst sieht. */
	@WrapOperation(method = "ensureHasSentCarriedItem()V",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/player/Inventory;getSelectedSlot()I"))
	private int phantom$spoofSlot(Inventory inventory, Operation<Integer> original) {
		return Placement.serverSlot(original.call(inventory));
	}

	@Inject(method = "attack", at = @At("HEAD"), cancellable = true, require = 0)
	private void phantom$beforeAttack(Player player, Entity target, CallbackInfo ci) {
		if (Modules.HIT_SELECT != null && Modules.HIT_SELECT.shouldBlock(target)) {
			ci.cancel();
			return;
		}
		if (Modules.AUTO_SWAP != null) {
			Modules.AUTO_SWAP.beforeAttack(target);
		}
		if (Modules.AUTO_SHIELD_BREAK != null) {
			Modules.AUTO_SHIELD_BREAK.beforeAttack(target); // nach AutoSwap, damit die Axt gewinnt
		}
		if (Modules.WTAP != null) {
			Modules.WTAP.beforeAttack(target);
		}
		if (Modules.CRITICALS != null) {
			Modules.CRITICALS.beforeAttack(target);
		}
		if (player instanceof LocalPlayer self) {
			Smash.beforeAttack(self, target); // zuletzt, dann steht die Waffe fest
		}
	}

	@Inject(method = "attack", at = @At("RETURN"), require = 0)
	private void phantom$afterAttack(Player player, Entity target, CallbackInfo ci) {
		if (Modules.WTAP != null) {
			Modules.WTAP.afterAttack();
		}
		if (Modules.BACK_TRACK != null) {
			Modules.BACK_TRACK.onAttack(target);
		}
	}
}
