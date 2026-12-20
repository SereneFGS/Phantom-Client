package dev.phantom.client.modules.movement;

import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.player.Abilities;
import net.minecraft.world.phys.Vec3;

import dev.phantom.client.module.Category;
import dev.phantom.client.module.Module;
import dev.phantom.client.module.Modules;
import dev.phantom.client.setting.ModeSetting;
import dev.phantom.client.setting.NumberSetting;
import dev.phantom.client.util.Rotations;

public class Fly extends Module {
	public final ModeSetting mode = add(new ModeSetting("Modus",
		"Kreativ: Fliegen wie im Kreativmodus. Schweben: direkte Steuerung ohne Trägheit. "
			+ "Jetpack: Springen gedrückt = steigen. Gleiten: langsam nach unten segeln.", "Kreativ", "Kreativ",
		"Schweben", "Jetpack", "Gleiten"));
	public final NumberSetting speed = add(new NumberSetting("Tempo", "Horizontale Geschwindigkeit.", 1.0, 0.1, 10.0, 0.1));
	public final NumberSetting verticalSpeed = add(
		new NumberSetting("Vertikal-Tempo", "Geschwindigkeit hoch/runter.", 0.5, 0.1, 3.0, 0.1))
		.visibleWhen(() -> mode.is("Schweben") || mode.is("Jetpack"));
	public final NumberSetting sink = add(
		new NumberSetting("Sinktempo", "So schnell sinkst du beim Gleiten, in Blöcken pro Tick.", 0.1, 0, 0.5, 0.02))
		.visibleWhen(() -> mode.is("Gleiten"));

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
		Vec3 direction = Rotations.moveDirection();
		double h = direction == null ? 0 : speed.get() * 0.4;
		double dx = direction == null ? 0 : direction.x * h;
		double dz = direction == null ? 0 : direction.z * h;
		if (!mode.is("Schweben")) {
			Vec3 v = player.getDeltaMovement();
			boolean rising = mode.is("Jetpack") && mc.options.keyJump.isDown();
			if (player.onGround() && !rising) {
				return; // auf dem Boden ganz normal laufen
			}
			double y = rising ? Math.min(v.y + 0.15, verticalSpeed.get())
				: mode.is("Gleiten") && !player.isShiftKeyDown() ? Math.max(v.y, -sink.get()) : v.y;
			player.setDeltaMovement(direction == null ? new Vec3(v.x, y, v.z) : new Vec3(dx, y, dz));
			return;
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
