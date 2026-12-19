package dev.tryhide.client.modules.movement;

import net.minecraft.client.player.LocalPlayer;

import dev.tryhide.client.module.Category;
import dev.tryhide.client.module.Module;
import dev.tryhide.client.module.Modules;

public class Sprint extends Module {
	public Sprint() {
		super("Sprint", "Sprintet automatisch, sobald du nach vorne läufst.", Category.MOVEMENT);
	}

	@Override
	public void onTick() {
		if (!inGame() || Modules.FREECAM.isActive()) {
			return;
		}
		LocalPlayer player = mc.player;
		boolean forward = player.input.getMoveVector().y > 0.5f;
		if (forward && !player.isShiftKeyDown() && !player.isUsingItem() && !player.horizontalCollision
			&& player.getFoodData().getFoodLevel() > 6) {
			player.setSprinting(true);
		}
	}
}
