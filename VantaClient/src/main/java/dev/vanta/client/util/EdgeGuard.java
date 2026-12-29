package dev.vanta.client.util;

import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;

/**
 * Rechnet voraus, ob der Spieler in den nächsten Ticks über eine Kante läuft. Gerechnet wird wie in Minecraft: jetziger
 * Schwung plus die Beschleunigung durch die gedrückten Tasten, danach Reibung. Effekte wie Schnelligkeit und Blöcke wie
 * Eis stecken damit schon drin.
 */
public final class EdgeGuard {
	private EdgeGuard() {
	}

	/** So tief darf es hinuntergehen, ohne dass es als Fall zählt. Dieselbe Grenze wie beim Schleichen in Minecraft. */
	private static final double DROP = 0.6;
	private static final double EPSILON = 1.0E-7;

	/**
	 * @param input Bewegungseingabe dieses Ticks (x = links, y = vorwärts), passend zur Blickrichtung des Spielers
	 * @param ticks so viele Ticks vorausrechnen
	 * @param margin zusätzlicher Abstand zur Kante in Blöcken
	 */
	public static boolean willFall(LocalPlayer player, Vec2 input, int ticks, double margin) {
		float friction = player.level().getBlockState(player.getBlockPosBelowThatAffectsMyMovement()).getBlock().getFriction();
		double speed = player.getSpeed() * (0.216 / (friction * friction * friction));
		double ax = 0;
		double az = 0;
		if (input.lengthSquared() > 0) {
			// Ohne Abzug fürs Schleichen: gefragt ist, was passiert, wenn jetzt nicht geschlichen wird
			Vec2 direction = input.normalized();
			float sin = Mth.sin(player.getYRot() * Mth.DEG_TO_RAD);
			float cos = Mth.cos(player.getYRot() * Mth.DEG_TO_RAD);
			ax = (direction.x * cos - direction.y * sin) * speed;
			az = (direction.y * cos + direction.x * sin) * speed;
		}
		Vec3 motion = player.getDeltaMovement();
		double vx = motion.x;
		double vz = motion.z;
		double x = 0;
		double z = 0;
		for (int i = 0; i < ticks; i++) {
			vx += ax;
			vz += az;
			x += vx;
			z += vz;
			double length = Math.hypot(x, z);
			double reach = length < 1.0E-4 ? 1 : (length + margin) / length;
			if (!hasGround(player, x * reach, z * reach)) {
				return true;
			}
			vx *= friction * 0.91;
			vz *= friction * 0.91;
		}
		return false;
	}

	/** Liegt etwas unter der Hitbox, wenn sie so weit verschoben ist? */
	private static boolean hasGround(LocalPlayer player, double dx, double dz) {
		AABB box = player.getBoundingBox();
		return !player.level().noCollision(player, new AABB(box.minX + EPSILON + dx, box.minY - DROP - EPSILON,
			box.minZ + EPSILON + dz, box.maxX - EPSILON + dx, box.minY, box.maxZ - EPSILON + dz));
	}

	/** Liegt ein Block genau unter der Mitte des Spielers? */
	public static boolean hasGroundBelowCenter(LocalPlayer player) {
		AABB box = player.getBoundingBox();
		double x = player.getX();
		double z = player.getZ();
		return !player.level().noCollision(player,
			new AABB(x - 0.01, box.minY - DROP - EPSILON, z - 0.01, x + 0.01, box.minY, z + 0.01));
	}
}
