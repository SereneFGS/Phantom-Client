package dev.phantom.client.modules.movement;

import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.phys.Vec3;

import dev.phantom.client.module.Category;
import dev.phantom.client.module.Module;
import dev.phantom.client.module.Modules;
import dev.phantom.client.setting.BoolSetting;
import dev.phantom.client.setting.ModeSetting;
import dev.phantom.client.setting.NumberSetting;
import dev.phantom.client.util.Rotations;

/**
 * Elytra ohne Raketen steuern. Mit der Elytra in der Luft Leertaste drücken, um wie normal zu gleiten, dann übernimmt
 * das Modul: WASD lenkt, Leertaste hoch, Schleichen runter.
 */
public class ElytraFly extends Module {
	public final ModeSetting mode = add(new ModeSetting("Modus",
		"Waagerecht: W fliegt geradeaus, Leertaste/Schleichen für hoch und runter. Blickrichtung: W fliegt dahin, wo du hinschaust.",
		"Waagerecht", "Waagerecht", "Blickrichtung"));
	public final NumberSetting speed = add(new NumberSetting("Tempo", "Fluggeschwindigkeit.", 1.5, 0.2, 5.0, 0.1));
	public final NumberSetting verticalSpeed = add(new NumberSetting("Hoch/Runter", "Tempo nach oben und unten.", 0.6, 0.1, 3.0, 0.1))
		.visibleWhen(() -> mode.is("Waagerecht"));
	public final BoolSetting hover = add(new BoolSetting("Schweben", "Ohne Eingabe in der Luft stehen bleiben statt zu sinken.", true));

	public ElytraFly() {
		super("ElytraFly", "Mit der Elytra fliegen, ohne Raketen zu brauchen.", Category.MOVEMENT);
	}

	@Override
	public String getSuffix() {
		return mode.get();
	}

	@Override
	public void onTick() {
		if (!inGame() || Modules.FLY.isEnabled() || Modules.FREECAM.isActive()) {
			return;
		}
		LocalPlayer p = mc.player;
		if (!p.isFallFlying()) {
			return;
		}
		Vec3 direction = Rotations.moveDirection();
		boolean up = mc.options.keyJump.isDown();
		boolean down = mc.options.keyShift.isDown();
		double s = speed.get();

		double yaw = Math.toRadians(p.getYRot());
		double sin = Math.sin(yaw);
		double cos = Math.cos(yaw);
		double vx = 0;
		double vy = 0;
		double vz = 0;

		if (mode.is("Blickrichtung")) {
			if (mc.options.keyUp.isDown()) {
				double pitch = Math.toRadians(p.getXRot());
				double h = Math.cos(pitch);
				vx = -sin * h * s;
				vz = cos * h * s;
				vy = -Math.sin(pitch) * s;
			} else if (direction != null) {
				vx = direction.x * s;
				vz = direction.z * s;
			}
		} else {
			if (direction != null) {
				vx = direction.x * s;
				vz = direction.z * s;
			}
			if (up) {
				vy = verticalSpeed.get();
			} else if (down) {
				vy = -verticalSpeed.get();
			}
		}

		boolean anyInput = direction != null || up || down;
		if (!anyInput && !hover.isOn()) {
			return;
		}
		if (!anyInput) {
			// Schweben: minimal sinken, damit der Server dich nicht als "fliegend in der Luft" sieht
			vy = -0.01;
		}
		p.setDeltaMovement(new Vec3(vx, vy, vz));
	}
}
