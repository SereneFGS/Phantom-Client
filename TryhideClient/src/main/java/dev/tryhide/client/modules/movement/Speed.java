package dev.tryhide.client.modules.movement;

import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;

import dev.tryhide.client.module.Category;
import dev.tryhide.client.module.Module;
import dev.tryhide.client.module.Modules;
import dev.tryhide.client.setting.BoolSetting;
import dev.tryhide.client.setting.ModeSetting;
import dev.tryhide.client.setting.NumberSetting;

public class Speed extends Module {
	public final ModeSetting mode = add(new ModeSetting("Modus",
		"Boden: schneller auf dem Boden. Hüpfen: springt automatisch und beschleunigt.", "Boden", "Boden", "Hüpfen"));
	public final NumberSetting speed = add(
		new NumberSetting("Tempo", "Blöcke pro Tick (0,28 = normales Sprinten).", 0.45, 0.2, 1.5, 0.05));
	public final BoolSetting autoSprint = add(new BoolSetting("Sprinten", "Sprintet dabei automatisch.", true));

	public Speed() {
		super("Speed", "Läuft schneller als normal.", Category.MOVEMENT);
	}

	@Override
	public String getSuffix() {
		return mode.get();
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
		Vec2 move = player.input.getMoveVector();
		if (move.length() <= 1.0E-4f) {
			return;
		}
		if (autoSprint.isOn() && move.y > 0 && !player.horizontalCollision) {
			player.setSprinting(true);
		}
		if (!player.onGround()) {
			return;
		}

		double rad = Math.toRadians(player.getYRot());
		double sin = Math.sin(rad);
		double cos = Math.cos(rad);
		double dx = move.x * cos - move.y * sin;
		double dz = move.x * sin + move.y * cos;
		double len = Math.sqrt(dx * dx + dz * dz);
		if (len < 1.0E-4) {
			return;
		}
		double s = speed.get();
		Vec3 v = player.getDeltaMovement();
		double vy = v.y;
		if (mode.is("Hüpfen")) {
			vy = 0.42;
		}
		player.setDeltaMovement(new Vec3(dx / len * s, vy, dz / len * s));
	}
}
