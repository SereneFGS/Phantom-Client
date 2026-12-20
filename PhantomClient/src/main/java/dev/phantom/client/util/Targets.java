package dev.phantom.client.util;

import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import dev.phantom.client.modules.combat.AntiBot;

/** Gemeinsame Regeln der Kampf-Module: Wer ist ein Ziel, und wohin schaut man dafür? */
public final class Targets {
	private Targets() {
	}

	/**
	 * Friedlich ist jeder Mob, der kein Monster ist: Tiere, Dorfbewohner, Golems. Rüstungsständer, die eigenen Haustiere
	 * und Bots (AntiBot) sind nie ein Ziel.
	 */
	public static boolean isWanted(LivingEntity entity, boolean players, boolean monsters, boolean friendly) {
		if (entity == Minecraft.getInstance().player || !entity.isAlive() || entity.isDeadOrDying()) {
			return false;
		}
		if (entity instanceof Player player) {
			return players && !player.isSpectator() && !AntiBot.isBot(player);
		}
		if (entity instanceof Enemy) {
			return monsters;
		}
		return friendly && entity instanceof Mob
			&& !(entity instanceof TamableAnimal pet && pet.isOwnedBy(Minecraft.getInstance().player));
	}

	/** Abstand vom Auge zum nächsten Punkt der Hitbox. So misst auch der Server die Reichweite. */
	public static double reachDistance(Vec3 eye, Entity target) {
		return Math.sqrt(target.getBoundingBox().distanceToSqr(eye));
	}

	/**
	 * Punkt am Ziel, zu dem man sich am wenigsten drehen muss: die Stelle der Hitbox, die dem eigenen Auge am nächsten
	 * liegt, etwas nach innen gerückt. So wandert der Blick natürlich und klebt nicht an der Körpermitte.
	 */
	public static Vec3 aimPoint(Vec3 eye, Entity target, float partialTicks) {
		Vec3 pos = target.getPosition(partialTicks);
		AABB box = target.getBoundingBox().move(pos.subtract(target.position()));
		double insetX = box.getXsize() * 0.3;
		double insetZ = box.getZsize() * 0.3;
		double y = Mth.clamp(eye.y, box.minY + box.getYsize() * 0.35, box.minY + box.getYsize() * 0.8);
		return new Vec3(Mth.clamp(eye.x, box.minX + insetX, box.maxX - insetX), y,
			Mth.clamp(eye.z, box.minZ + insetZ, box.maxZ - insetZ));
	}

	/** Winkel in Grad zwischen einer Blickrichtung und dem Ziel. */
	public static float angle(float yaw, float pitch, Vec3 eye, Vec3 point) {
		double dot = Rotations.direction(yaw, pitch).dot(point.subtract(eye).normalize());
		return (float) Math.toDegrees(Math.acos(Mth.clamp(dot, -1.0, 1.0)));
	}
}
