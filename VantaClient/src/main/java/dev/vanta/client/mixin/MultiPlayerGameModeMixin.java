package dev.vanta.client.mixin;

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

import dev.vanta.client.module.Modules;
import dev.vanta.client.util.Placement;
import dev.vanta.client.util.Smash;
import dev.vanta.client.module.ModuleRunner;
import dev.vanta.client.modules.combat.WTap;
import dev.vanta.client.modules.ghost.JumpReset;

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
	private int vanta$spoofSlot(Inventory inventory, Operation<Integer> original) {
		return Placement.serverSlot(original.call(inventory));
	}

	@Inject(method = "attack", at = @At("HEAD"), cancellable = true, require = 0)
	private void vanta$beforeAttack(Player player, Entity target, CallbackInfo ci) {
		if (ModuleRunner.ask(Modules.HIT_SELECT, false, m -> m.shouldBlock(target))) {
			ci.cancel();
			return;
		}
		ModuleRunner.guard(Modules.AUTO_SWAP, m -> m.beforeAttack(target));
		ModuleRunner.guard(Modules.AUTO_SHIELD_BREAK, m -> m.beforeAttack(target)); // nach AutoSwap, damit die Axt gewinnt
		ModuleRunner.guard(Modules.WTAP, m -> m.beforeAttack(target));
		ModuleRunner.guard(Modules.CRITICALS, m -> m.beforeAttack(target));
		if (player instanceof LocalPlayer self) {
			Smash.beforeAttack(self, target); // zuletzt, dann steht die Waffe fest
		}
	}

	@Inject(method = "attack", at = @At("RETURN"), require = 0)
	private void vanta$afterAttack(Player player, Entity target, CallbackInfo ci) {
		ModuleRunner.guard(Modules.WTAP, WTap::afterAttack);
		ModuleRunner.guard(Modules.BACK_TRACK, m -> m.onAttack(target));
		ModuleRunner.guard(Modules.JUMP_RESET, JumpReset::onAttack);
	}
}
