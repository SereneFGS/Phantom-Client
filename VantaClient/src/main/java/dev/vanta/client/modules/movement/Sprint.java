package dev.vanta.client.modules.movement;

import net.minecraft.client.player.LocalPlayer;

import dev.vanta.client.module.Category;
import dev.vanta.client.module.Module;
import dev.vanta.client.module.Modules;
import dev.vanta.client.setting.ModeSetting;
import dev.vanta.client.setting.NumberSetting;
import dev.vanta.client.util.Rotations;

public class Sprint extends Module {
	public final ModeSetting direction = add(new ModeSetting("Richtung",
		"Vorwärts: wie normal. Alle: auch seitwärts und rückwärts sprinten.", "Vorwärts", "Vorwärts", "Alle"));
	public final NumberSetting hunger = add(new NumberSetting("Mindest-Hunger",
		"Darunter wird nicht gesprintet, um Hunger zu sparen. Unter 7 geht es ohnehin nicht.", 7, 7, 20, 1));

	public Sprint() {
		super("Sprint", "Sprintet automatisch, sobald du läufst.", Category.MOVEMENT);
	}

	/** Für {@link Rotations}: Darf gerade in jede Richtung gesprintet werden? */
	public boolean sprintsEverywhere() {
		return isEnabled() && direction.is("Alle") && Rotations.isMoving();
	}

	@Override
	public void onTick() {
		if (!inGame() || Modules.FREECAM.isActive()) {
			return;
		}
		LocalPlayer player = mc.player;
		boolean forward = player.input.getMoveVector().y > 0.5f || sprintsEverywhere();
		if (forward && !player.isShiftKeyDown() && !player.isUsingItem() && !player.horizontalCollision
			&& player.getFoodData().getFoodLevel() >= hunger.getInt()) {
			player.setSprinting(true);
		}
	}
}
