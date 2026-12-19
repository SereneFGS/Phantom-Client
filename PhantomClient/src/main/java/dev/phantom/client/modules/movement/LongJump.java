package dev.phantom.client.modules.movement;

import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.phys.Vec3;

import dev.phantom.client.module.Category;
import dev.phantom.client.module.Module;
import dev.phantom.client.module.Modules;
import dev.phantom.client.setting.NumberSetting;

/** Weiter springen: beim Absprung wird das Tempo nach vorne verstärkt. */
public class LongJump extends Module {
	public final NumberSetting boost = add(
		new NumberSetting("Stärke", "Wie stark der Sprung nach vorne verstärkt wird.", 1.6, 1.1, 3.0, 0.1).suffix("x"));

	private boolean wasOnGround;

	public LongJump() {
		super("LongJump", "Springt weiter als normal.", Category.MOVEMENT);
	}

	@Override
	protected void onEnable() {
		wasOnGround = false;
	}

	@Override
	public void onTick() {
		if (!inGame() || Modules.FLY.isEnabled() || Modules.FREECAM.isActive()) {
			return;
		}
		LocalPlayer p = mc.player;
		boolean onGround = p.onGround();
		Vec3 v = p.getDeltaMovement();
		boolean moving = p.input.getMoveVector().length() > 1.0E-4f;
		if (wasOnGround && !onGround && v.y > 0.2 && moving && !p.isInWater() && !p.isInLava()) {
			double b = boost.get();
			p.setDeltaMovement(new Vec3(v.x * b, v.y, v.z * b));
		}
		wasOnGround = onGround;
	}
}
