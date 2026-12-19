package dev.tryhide.client.modules.player;

import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;

import dev.tryhide.client.module.Category;
import dev.tryhide.client.module.Module;
import dev.tryhide.client.setting.NumberSetting;

public class AutoEat extends Module {
	public final NumberSetting hunger = add(new NumberSetting("Essen unter",
		"Isst, wenn der Hunger unter diesen Wert fällt (20 = voll).", 14, 1, 19, 1));

	private int oldSlot = -1;

	public AutoEat() {
		super("AutoEat", "Isst automatisch, wenn du Hunger hast (Essen aus der Hotbar).", Category.PLAYER);
	}

	@Override
	protected void onDisable() {
		stop();
	}

	private boolean eating() {
		return oldSlot != -1;
	}

	private void stop() {
		if (!eating()) {
			return;
		}
		mc.options.keyUse.setDown(false);
		if (mc.player != null) {
			mc.player.getInventory().setSelectedSlot(oldSlot);
		}
		oldSlot = -1;
	}

	/** Nicht essen, wenn ein Rechtsklick sonst etwas öffnen würde (Kiste, Dorfbewohner ...). */
	private boolean lookingAtInteractable() {
		HitResult hit = mc.hitResult;
		if (hit instanceof EntityHitResult) {
			return true;
		}
		if (hit instanceof BlockHitResult bhr && hit.getType() == HitResult.Type.BLOCK) {
			return mc.level.getBlockEntity(bhr.getBlockPos()) != null;
		}
		return false;
	}

	@Override
	public void onTick() {
		if (!inGame() || mc.screen != null || mc.player.getAbilities().instabuild) {
			stop();
			return;
		}
		int food = mc.player.getFoodData().getFoodLevel();
		if (food >= 20 || food >= hunger.getInt() && !eating() || !mc.player.canEat(false)
			|| (!eating() && lookingAtInteractable())) {
			stop();
			return;
		}

		Inventory inv = mc.player.getInventory();
		int best = -1;
		float bestSaturation = -1;
		for (int slot = 0; slot < 9; slot++) {
			ItemStack stack = inv.getItem(slot);
			if (!stack.has(DataComponents.FOOD)) {
				continue;
			}
			String path = BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath();
			if (path.contains("rotten_flesh") || path.contains("spider_eye") || path.contains("pufferfish")
				|| path.contains("chorus_fruit") || path.contains("poisonous_potato")) {
				continue;
			}
			FoodProperties props = stack.get(DataComponents.FOOD);
			if (props != null && props.saturation() > bestSaturation) {
				bestSaturation = props.saturation();
				best = slot;
			}
		}
		if (best == -1) {
			stop();
			return;
		}
		if (!eating()) {
			oldSlot = inv.getSelectedSlot();
		}
		inv.setSelectedSlot(best);
		mc.options.keyUse.setDown(true);
	}
}
