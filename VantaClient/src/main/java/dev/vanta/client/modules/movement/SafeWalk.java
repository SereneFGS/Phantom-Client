package dev.vanta.client.modules.movement;

import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import dev.vanta.client.module.Category;
import dev.vanta.client.module.Module;
import dev.vanta.client.module.Modules;
import dev.vanta.client.setting.ModeSetting;
import dev.vanta.client.util.Rotations;

/**
 * Du fällst nicht von Kanten.
 *
 * - Normal: Du wirst an der Kante festgehalten, ohne zu schleichen (PlayerMixin).
 * - Legit: Kurz vor der Kante wird wirklich geschleicht, wie von Hand (KeyboardInputMixin). Für den Server sieht das
 * ganz normal aus, dafür wirst du dort kurz langsamer.
 */
public class SafeWalk extends Module {
	public final ModeSetting mode = add(new ModeSetting("Modus",
		"Legit: an der Kante automatisch schleichen. Normal: festgehalten werden, ohne zu schleichen.", "Legit", "Legit",
		"Normal"));

	public SafeWalk() {
		super("SafeWalk", "Du fällst nicht mehr von Kanten.", Category.MOVEMENT);
	}

	/** Für den Mixin: jetzt schleichen, weil es im nächsten Schritt nach unten geht? */
	public boolean shouldSneak(LocalPlayer player) {
		if (!isEnabled() || !mode.is("Legit") || !player.onGround() || player.getAbilities().flying
			|| Modules.SCAFFOLD.isEnabled()) {
			return false;
		}
		return !mc.options.keyJump.isDown() && nearEdge(player, 0.05);
	}

	/**
	 * Geht es im nächsten Schritt in Laufrichtung nach unten? {@code ahead} = so viele Blöcke wird zusätzlich zum Tempo
	 * vorausgeschaut. Auch für FastBridge.
	 */
	public static boolean nearEdge(LocalPlayer player, double ahead) {
		Vec3 direction = Rotations.moveDirection();
		if (direction == null) {
			return false;
		}
		double step = ahead + Math.hypot(player.getX() - player.xo, player.getZ() - player.zo);
		AABB next = player.getBoundingBox().move(direction.x * step, 0, direction.z * step);
		return mc.level.noCollision(player, next.expandTowards(0, -player.maxUpStep(), 0).move(0, -0.01, 0))
			&& mc.level.noCollision(player, next);
	}
}
