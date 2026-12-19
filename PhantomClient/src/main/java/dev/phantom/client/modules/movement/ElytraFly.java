package dev.phantom.client.modules.movement;

import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;

import dev.phantom.client.module.Category;
import dev.phantom.client.module.Module;
import dev.phantom.client.module.Modules;
import dev.phantom.client.setting.BoolSetting;
import dev.phantom.client.setting.ModeSetting;
import dev.phantom.client.setting.NumberSetting;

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
		Vec2 move = p.input.getMoveVector();
		boolean up = mc.options.keyJump.isDown();
		boolean down = mc.options.keyShift.isDown();
		double s = speed.get();

		double yaw = Math.toRadians(p.getYRot());
		double sin = Math.sin(yaw);
		double cos = Math.cos(yaw);
		double dx = move.x * cos - move.y * sin;
		double dz = move.x * sin + move.y * cos;
		double len = Math.sqrt(dx * dx + dz * dz);

		double vx = 0;
		double vy = 0;
		double vz = 0;

		if (mode.is("Blickrichtung")) {
			if (move.y > 0) {
				double pitch = Math.toRadians(p.getXRot());
				double h = Math.cos(pitch);
				vx = -sin * h * s;
				vz = cos * h * s;
				vy = -Math.sin(pitch) * s;
			} else if (len > 1.0E-4) {
				vx = dx / len * s;
				vz = dz / len * s;
			}
		} else {
			if (len > 1.0E-4) {
				vx = dx / len * s;
				vz = dz / len * s;
			}
			if (up) {
				vy = verticalSpeed.get();
			} else if (down) {
				vy = -verticalSpeed.get();
			}
		}

		boolean anyInput = len > 1.0E-4 || up || down;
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
