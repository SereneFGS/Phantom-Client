package dev.phantom.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.player.Player;

import dev.phantom.client.module.Modules;

@Mixin(Player.class)
public abstract class PlayerMixin {
	/** SafeWalk und Scaffold: an Kanten verhalten wie beim Schleichen, nur für den eigenen Spieler. */
	@ModifyReturnValue(method = "isStayingOnGroundSurface()Z", at = @At("RETURN"))
	private boolean phantom$safeWalk(boolean original) {
		if (original || Modules.SAFE_WALK == null || (Object) this != Minecraft.getInstance().player) {
			return original;
		}
		return Modules.SAFE_WALK.isEnabled() || Modules.SCAFFOLD.stopsAtEdges();
	}

	/** Reach: Reichweite für Schläge vergrößern, nur für den eigenen Spieler. */
	@ModifyReturnValue(method = "entityInteractionRange()D", at = @At("RETURN"), require = 0)
	private double phantom$entityReach(double original) {
		if (Modules.REACH == null || !Modules.REACH.isEnabled() || (Object) this != Minecraft.getInstance().player) {
			return original;
		}
		return original + Modules.REACH.entityExtra.get();
	}

	/** Reach: Reichweite für Blöcke vergrößern, nur für den eigenen Spieler. */
	@ModifyReturnValue(method = "blockInteractionRange()D", at = @At("RETURN"), require = 0)
	private double phantom$blockReach(double original) {
		if (Modules.REACH == null || !Modules.REACH.isEnabled() || (Object) this != Minecraft.getInstance().player) {
			return original;
		}
		return original + Modules.REACH.blockExtra.get();
	}
}
