package dev.tryhide.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;

import dev.tryhide.client.module.Modules;

/**
 * Hängt sich an jeden Schlag ({@code MultiPlayerGameMode.attack}), egal ob von dir, KillAura, TriggerBot oder
 * AutoClicker.
 *
 * Davor: HitSelect (darf den Schlag abbrechen), AutoSwap (beste Waffe), WTap (Sprint merken), Criticals (Krit-Pakete).
 * Danach: WTap (Sprint zurücksetzen), BackTrack (Kampf erkannt).
 */
@Mixin(MultiPlayerGameMode.class)
public abstract class MultiPlayerGameModeMixin {
	@Inject(method = "attack", at = @At("HEAD"), cancellable = true, require = 0)
	private void tryhide$beforeAttack(Player player, Entity target, CallbackInfo ci) {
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
	}

	@Inject(method = "attack", at = @At("RETURN"), require = 0)
	private void tryhide$afterAttack(Player player, Entity target, CallbackInfo ci) {
		if (Modules.WTAP != null) {
			Modules.WTAP.afterAttack();
		}
		if (Modules.BACK_TRACK != null) {
			Modules.BACK_TRACK.onAttack(target);
		}
	}
}
