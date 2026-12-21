package dev.vanta.client.modules.movement;

import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.phys.Vec3;

import dev.vanta.client.module.Category;
import dev.vanta.client.module.Module;
import dev.vanta.client.module.Modules;
import dev.vanta.client.setting.BoolSetting;
import dev.vanta.client.setting.ModeSetting;
import dev.vanta.client.setting.NumberSetting;
import dev.vanta.client.util.Rotations;

public class Speed extends Module {
	public final ModeSetting mode = add(new ModeSetting("Modus",
		"Boden: schneller auf dem Boden. Hüpfen: springt automatisch und beschleunigt. "
			+ "Strafen: wie Hüpfen, aber auch in der Luft volles Tempo und volle Kontrolle.", "Boden", "Boden", "Hüpfen", "Strafen"));
	public final NumberSetting speed = add(
		new NumberSetting("Tempo", "Blöcke pro Tick (0,28 = normales Sprinten).", 0.45, 0.2, 1.5, 0.05));
	public final BoolSetting autoSprint = add(new BoolSetting("Sprinten", "Sprintet dabei automatisch.", true));

	public Speed() {
		super("Speed", "Läuft schneller als normal.", Category.MOVEMENT);
	}

	@Override
	public void onTick() {
		if (!inGame() || Modules.FREECAM.isActive() || Modules.FLY.isEnabled()) {
			return;
		}
		LocalPlayer player = mc.player;
		if (player.isShiftKeyDown() || player.isInWater() || player.isInLava() || player.isFallFlying()) {
			return;
		}
		Vec3 direction = Rotations.moveDirection();
		if (direction == null) {
			return;
		}
		if (autoSprint.isOn() && mc.options.keyUp.isDown() && !player.horizontalCollision) {
			player.setSprinting(true);
		}
		boolean grounded = player.onGround();
		if (!grounded && !mode.is("Strafen")) {
			return;
		}

		double s = speed.get();
		Vec3 v = player.getDeltaMovement();
		double vy = v.y;
		if (grounded && !mode.is("Boden")) {
			vy = 0.42;
		}
		player.setDeltaMovement(new Vec3(direction.x * s, vy, direction.z * s));
	}
}
