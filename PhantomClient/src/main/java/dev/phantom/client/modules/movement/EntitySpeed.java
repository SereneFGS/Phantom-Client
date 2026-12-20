package dev.phantom.client.modules.movement;

import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import dev.phantom.client.module.Category;
import dev.phantom.client.module.Module;
import dev.phantom.client.setting.BoolSetting;
import dev.phantom.client.setting.NumberSetting;
import dev.phantom.client.util.Rotations;

/** Pferde, Esel, Schweine, Strider, Kamele und optional Boote schneller machen. */
public class EntitySpeed extends Module {
	public final NumberSetting speed = add(new NumberSetting("Tempo", "Blöcke pro Tick (normal etwa 0.3).", 0.8, 0.2, 3.0, 0.05));
	public final BoolSetting boats = add(new BoolSetting("Boote", "Auch Boote und Flöße schneller.", true));

	public EntitySpeed() {
		super("Reit-Tempo", "Reittiere und Boote fahren schneller.", Category.MOVEMENT);
	}

	@Override
	public void onTick() {
		if (!inGame()) {
			return;
		}
		LocalPlayer p = mc.player;
		Entity vehicle = p.getVehicle();
		if (vehicle == null) {
			return;
		}
		boolean isBoat = false;
		if (!(vehicle instanceof LivingEntity)) {
			String path = BuiltInRegistries.ENTITY_TYPE.getKey(vehicle.getType()).getPath();
			isBoat = path.endsWith("boat") || path.endsWith("raft");
			if (!isBoat || !boats.isOn()) {
				return;
			}
		}
		Vec3 direction = Rotations.moveDirection();
		if (direction == null) {
			return;
		}
		if (isBoat) {
			// Boote: nur vorwärts/rückwärts, gelenkt wird mit A/D wie normal
			boolean up = mc.options.keyUp.isDown();
			if (up == mc.options.keyDown.isDown()) {
				return;
			}
			direction = Rotations.direction(vehicle.getYRot(), 0).scale(up ? 1 : -1);
		}
		double s = speed.get();
		Vec3 v = vehicle.getDeltaMovement();
		vehicle.setDeltaMovement(direction.x * s, v.y, direction.z * s);
	}
}
