package dev.phantom.client.modules.movement;

import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;

import dev.phantom.client.module.Category;
import dev.phantom.client.module.Module;
import dev.phantom.client.module.Modules;
import dev.phantom.client.setting.NumberSetting;

/** Volle Kontrolle in der Luft: du kannst die Richtung mitten im Sprung wechseln. */
public class Strafe extends Module {
	public final NumberSetting control = add(new NumberSetting("Kontrolle",
		"Wie schnell die Richtung in der Luft angepasst wird.", 100, 10, 100, 5).suffix("%"));

	public Strafe() {
		super("Strafe", "Richtung in der Luft frei ändern, ohne Tempo zu verlieren.", Category.MOVEMENT);
	}

	@Override
	public void onTick() {
		if (!inGame() || Modules.FLY.isEnabled() || Modules.FREECAM.isActive()) {
			return;
		}
		LocalPlayer p = mc.player;
		if (p.onGround() || p.isInWater() || p.isInLava() || p.isFallFlying() || p.getAbilities().flying) {
			return;
		}
		Vec2 move = p.input.getMoveVector();
		if (move.length() <= 1.0E-4f) {
			return;
		}
		double rad = Math.toRadians(p.getYRot());
		double sin = Math.sin(rad);
		double cos = Math.cos(rad);
		double dx = move.x * cos - move.y * sin;
		double dz = move.x * sin + move.y * cos;
		double len = Math.sqrt(dx * dx + dz * dz);
		if (len < 1.0E-4) {
			return;
		}
		Vec3 v = p.getDeltaMovement();
		double speed = Math.sqrt(v.x * v.x + v.z * v.z);
		double tx = dx / len * speed;
		double tz = dz / len * speed;
		double t = control.get() / 100.0;
		p.setDeltaMovement(new Vec3(v.x + (tx - v.x) * t, v.y, v.z + (tz - v.z) * t));
	}
}
