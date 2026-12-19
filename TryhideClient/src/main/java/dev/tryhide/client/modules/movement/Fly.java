package dev.tryhide.client.modules.movement;

import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Abilities;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;

import dev.tryhide.client.module.Category;
import dev.tryhide.client.module.Module;
import dev.tryhide.client.module.Modules;
import dev.tryhide.client.setting.ModeSetting;
import dev.tryhide.client.setting.NumberSetting;

public class Fly extends Module {
	public final ModeSetting mode = add(new ModeSetting("Modus",
		"Kreativ: Fliegen wie im Kreativmodus. Schweben: direkte Steuerung ohne Trägheit.", "Kreativ", "Kreativ",
		"Schweben"));
	public final NumberSetting speed = add(new NumberSetting("Tempo", "Horizontale Geschwindigkeit.", 1.0, 0.1, 10.0, 0.1));
	public final NumberSetting verticalSpeed = add(
		new NumberSetting("Vertikal-Tempo", "Geschwindigkeit hoch/runter.", 0.5, 0.1, 3.0, 0.1))
		.visibleWhen(() -> mode.is("Schweben"));

	public Fly() {
		super("Fly", "Lässt dich fliegen. Springen = hoch, Schleichen = runter.", Category.MOVEMENT);
	}

	@Override
	public String getSuffix() {
		return mode.get();
	}

	@Override
	protected void onDisable() {
		LocalPlayer player = mc.player;
		if (player == null) {
			return;
		}
		Abilities abilities = player.getAbilities();
		abilities.setFlyingSpeed(0.05f);
		if (!player.isCreative() && !player.isSpectator()) {
			abilities.flying = false;
			abilities.mayfly = false;
		}
	}

	@Override
	public void onTick() {
		if (!inGame()) {
			return;
		}
		if (Modules.FREECAM.isActive()) {
			return;
		}
		LocalPlayer player = mc.player;
		Abilities abilities = player.getAbilities();

		if (mode.is("Kreativ")) {
			abilities.mayfly = true;
			abilities.flying = true;
			abilities.setFlyingSpeed(0.05f * speed.getFloat());
			return;
		}

		// Schweben
		abilities.flying = false;
		abilities.setFlyingSpeed(0.05f);
		Vec2 move = player.input.getMoveVector();
		double rad = player.getYRot() * Mth.DEG_TO_RAD;
		double sin = Math.sin(rad);
		double cos = Math.cos(rad);
		double dx = move.x * cos - move.y * sin;
		double dz = move.x * sin + move.y * cos;
		double len = Math.sqrt(dx * dx + dz * dz);
		double h = speed.get() * 0.4;
		if (len > 1.0E-4) {
			dx = dx / len * h;
			dz = dz / len * h;
		} else {
			dx = 0;
			dz = 0;
		}

		double dy = 0;
		if (mc.options.keyJump.isDown()) {
			dy += verticalSpeed.get();
		}
		if (mc.options.keyShift.isDown()) {
			dy -= verticalSpeed.get();
		}
		player.setDeltaMovement(new Vec3(dx, dy, dz));
	}
}
