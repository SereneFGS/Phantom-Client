package dev.phantom.client.modules.movement;

import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.phys.Vec3;

import dev.phantom.client.module.Category;
import dev.phantom.client.module.Module;
import dev.phantom.client.setting.NumberSetting;

public class Spider extends Module {
	public final NumberSetting speed = add(new NumberSetting("Tempo", "Klettergeschwindigkeit.", 0.2, 0.1, 1.0, 0.05));

	public Spider() {
		super("Spider", "Klettert Wände hoch wie eine Spinne.", Category.MOVEMENT);
	}

	@Override
	public void onTick() {
		if (!inGame()) {
			return;
		}
		LocalPlayer p = mc.player;
		if (!p.horizontalCollision) {
			return;
		}
		Vec3 v = p.getDeltaMovement();
		if (v.y < speed.get()) {
			p.setDeltaMovement(v.x, speed.get(), v.z);
		}
	}
}
