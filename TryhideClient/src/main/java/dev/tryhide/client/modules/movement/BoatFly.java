package dev.tryhide.client.modules.movement;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

import dev.tryhide.client.module.Category;
import dev.tryhide.client.module.Module;
import dev.tryhide.client.setting.BoolSetting;
import dev.tryhide.client.setting.NumberSetting;

/** Mit dem Boot fliegen: Leertaste hoch, Sprint-Taste runter, sonst schweben. */
public class BoatFly extends Module {
	public final NumberSetting speed = add(new NumberSetting("Tempo", "Tempo nach vorne.", 1.0, 0.1, 5.0, 0.1));
	public final NumberSetting upSpeed = add(new NumberSetting("Hoch/Runter", "Tempo nach oben und unten.", 0.4, 0.05, 2.0, 0.05));
	public final BoolSetting allVehicles = add(new BoolSetting("Alle Fahrzeuge", "Auch mit Pferden, Schweinen usw. fliegen.", false));

	public BoatFly() {
		super("BoatFly", "Mit dem Boot fliegen. Leertaste hoch, Sprint-Taste runter.", Category.MOVEMENT);
	}

	@Override
	public void onTick() {
		if (!inGame() || !mc.player.isPassenger()) {
			return;
		}
		Entity vehicle = mc.player.getVehicle();
		if (vehicle == null) {
			return;
		}
		if (!allVehicles.isOn()) {
			String path = BuiltInRegistries.ENTITY_TYPE.getKey(vehicle.getType()).getPath();
			if (!path.endsWith("boat") && !path.endsWith("raft")) {
				return;
			}
		}
		Vec3 v = vehicle.getDeltaMovement();
		double vy = 0;
		if (mc.options.keyJump.isDown()) {
			vy = upSpeed.get();
		} else if (mc.options.keySprint.isDown()) {
			vy = -upSpeed.get();
		}
		double vx = v.x;
		double vz = v.z;
		if (mc.options.keyUp.isDown()) {
			double rad = Math.toRadians(vehicle.getYRot());
			vx = -Math.sin(rad) * speed.get();
			vz = Math.cos(rad) * speed.get();
		}
		vehicle.setDeltaMovement(vx, vy, vz);
	}
}
