package dev.tryhide.client.util;

import net.minecraft.client.Minecraft;

import dev.tryhide.client.module.Modules;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Merkt sich deine letzten Treffer: Reichweite, Ziel, Combo. Nur Anzeige, greift nicht ins Spiel ein.
 */
public final class PvpStats {
	private PvpStats() {
	}

	private static double lastReach = -1;
	private static long lastReachTime;
	private static Entity lastTarget;
	private static long lastTargetTime;
	private static int combo;
	private static long lastComboHit;
	private static long lastHitTime;
	private static boolean wasHurt;

	/** Aus dem Maus-Mixin: Linksklick im Spiel. */
	public static void onLeftClick() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null || !(mc.hitResult instanceof EntityHitResult hit)) {
			return;
		}
		Entity entity = hit.getEntity();
		Vec3 eye = mc.player.getEyePosition(1f);
		Vec3 at = hit.getLocation();
		double dx = at.x - eye.x;
		double dy = at.y - eye.y;
		double dz = at.z - eye.z;
		long now = System.currentTimeMillis();

		lastReach = Math.sqrt(dx * dx + dy * dy + dz * dz);
		lastReachTime = now;
		lastHitTime = now;
		if (Modules.PARTICLES != null) {
			Modules.PARTICLES.onHit(entity);
		}

		if (entity instanceof LivingEntity living) {
			if (living != lastTarget) {
				combo = 0;
			}
			lastTarget = living;
			lastTargetTime = now;
			// Zählt nur, wenn das Ziel gerade keinen Treffer-Schutz hat (der Schlag also wirklich zählt).
			if (living.hurtTime == 0) {
				combo++;
				lastComboHit = now;
			}
		}
	}

	/** Jeden Tick: Combo zurücksetzen, wenn du getroffen wirst oder zu lange nichts passiert. */
	public static void tick() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null) {
			combo = 0;
			lastTarget = null;
			return;
		}
		boolean hurt = mc.player.hurtTime > 0;
		if (hurt && !wasHurt) {
			combo = 0;
		}
		wasHurt = hurt;
		if (System.currentTimeMillis() - lastComboHit > 2500) {
			combo = 0;
		}
		if (lastTarget != null && (!lastTarget.isAlive() || System.currentTimeMillis() - lastTargetTime > 8000)) {
			lastTarget = null;
		}
	}

	public static double lastReach() {
		return lastReach;
	}

	public static long msSinceReach() {
		return System.currentTimeMillis() - lastReachTime;
	}

	public static int combo() {
		return combo;
	}

	public static Entity lastTarget() {
		return lastTarget;
	}

	public static long msSinceHit() {
		return System.currentTimeMillis() - lastHitTime;
	}
}
