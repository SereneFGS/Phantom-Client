package dev.tryhide.client.modules.movement;

import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;

import dev.tryhide.client.module.Category;
import dev.tryhide.client.module.Module;
import dev.tryhide.client.setting.BoolSetting;
import dev.tryhide.client.setting.NumberSetting;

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
		Vec2 move = p.input.getMoveVector();
		if (move.length() <= 1.0E-4f) {
			return;
		}
		double rad = Math.toRadians(isBoat ? vehicle.getYRot() : p.getYRot());
		double sin = Math.sin(rad);
		double cos = Math.cos(rad);
		// Boote: nur vorwärts/rückwärts, gelenkt wird mit A/D wie normal
		double mx = isBoat ? 0 : move.x;
		double my = move.y;
		double dx = mx * cos - my * sin;
		double dz = mx * sin + my * cos;
		double len = Math.sqrt(dx * dx + dz * dz);
		if (len < 1.0E-4) {
			return;
		}
		double s = speed.get();
		Vec3 v = vehicle.getDeltaMovement();
		vehicle.setDeltaMovement(dx / len * s, v.y, dz / len * s);
	}
}
