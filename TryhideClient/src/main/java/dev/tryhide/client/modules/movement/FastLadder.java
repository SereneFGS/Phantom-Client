package dev.tryhide.client.modules.movement;

import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.phys.Vec3;

import dev.tryhide.client.module.Category;
import dev.tryhide.client.module.Module;
import dev.tryhide.client.setting.BoolSetting;
import dev.tryhide.client.setting.NumberSetting;

/** Schneller an Leitern, Ranken und Gerüsten hoch (und optional runter). */
public class FastLadder extends Module {
	public final NumberSetting speed = add(new NumberSetting("Tempo", "Klettertempo nach oben.", 0.29, 0.2, 0.6, 0.01));
	public final BoolSetting fastDown = add(new BoolSetting("Schneller runter", "Auch schneller runterrutschen.", false));

	public FastLadder() {
		super("FastLadder", "Schneller an Leitern und Ranken hochklettern.", Category.MOVEMENT);
	}

	@Override
	public void onTick() {
		if (!inGame()) {
			return;
		}
		LocalPlayer p = mc.player;
		if (!p.onClimbable()) {
			return;
		}
		Vec3 v = p.getDeltaMovement();
		boolean moving = p.input.getMoveVector().length() > 1.0E-5f;
		if (moving && p.horizontalCollision || mc.options.keyJump.isDown() && p.horizontalCollision) {
			p.setDeltaMovement(new Vec3(v.x, speed.get(), v.z));
		} else if (fastDown.isOn() && !p.isShiftKeyDown() && v.y < 0) {
			p.setDeltaMovement(new Vec3(v.x, -speed.get(), v.z));
		}
	}
}
