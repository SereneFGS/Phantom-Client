package dev.phantom.client.modules.movement;

import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.phys.Vec3;

import dev.phantom.client.module.Category;
import dev.phantom.client.module.Module;
import dev.phantom.client.module.Modules;
import dev.phantom.client.setting.NumberSetting;
import dev.phantom.client.util.Rotations;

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
		Vec3 direction = Rotations.moveDirection();
		if (direction == null) {
			return;
		}
		Vec3 v = p.getDeltaMovement();
		double speed = Math.sqrt(v.x * v.x + v.z * v.z);
		double tx = direction.x * speed;
		double tz = direction.z * speed;
		double t = control.get() / 100.0;
		p.setDeltaMovement(new Vec3(v.x + (tx - v.x) * t, v.y, v.z + (tz - v.z) * t));
	}
}
