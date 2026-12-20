package dev.phantom.client.modules.player;

import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;

import dev.phantom.client.module.Category;
import dev.phantom.client.module.Module;
import dev.phantom.client.setting.BoolSetting;
import dev.phantom.client.setting.NumberSetting;
import dev.phantom.client.util.Eater;
import dev.phantom.client.util.InventoryMoves;
import dev.phantom.client.util.Keys;
import dev.phantom.client.util.SlotSwap;

public class AutoEat extends Module {
	public final NumberSetting hunger = add(new NumberSetting("Essen unter",
		"Isst, wenn der Hunger unter diesen Wert fällt (20 = voll).", 14, 1, 19, 1));
	public final NumberSetting health = add(new NumberSetting("Zum Heilen unter",
		"Auch bei wenig Hunger essen, wenn du weniger Herzen hast (0 = aus). Satt heilst du von selbst.", 0, 0, 10, 0.5)
		.suffix(" Herzen"));
	public final BoolSetting fromInventory = add(new BoolSetting("Aus Inventar holen",
		"Ist in der Hotbar kein Essen, welches aus dem restlichen Inventar holen.", true));
	public final NumberSetting delay = add(new NumberSetting("Verzögerung",
		"Ticks warten, bevor gegessen wird (20 = 1 Sekunde).", 0, 0, 40, 1));

	private int waited;
	private final SlotSwap slots = new SlotSwap();
	private boolean eating;

	public AutoEat() {
		super("AutoEat", "Isst automatisch, wenn du Hunger hast.", Category.PLAYER);
	}

	@Override
	protected void onDisable() {
		stop();
	}

	private void stop() {
		waited = 0;
		if (!eating) {
			return;
		}
		eating = false;
		Keys.reset(mc.options.keyUse);
		slots.release(true);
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
		if (Eater.isBusy()) {
			return; // ein Goldapfel geht vor
		}
		if (!inGame() || !mc.player.isAlive() || mc.screen != null || mc.player.getAbilities().instabuild) {
			stop();
			return;
		}
		int food = mc.player.getFoodData().getFoodLevel();
		if (food >= 20 || food >= hunger.getInt() && !healing() && !eating || !mc.player.canEat(false)
			|| (!eating && lookingAtInteractable())) {
			stop();
			return;
		}

		int best = bestFood(0, 9);
		if (best < 0 && fromInventory.isOn()) {
			int source = bestFood(9, 36);
			best = source < 0 ? -1 : InventoryMoves.toHotbar(source);
		}
		if (best == -1) {
			stop();
			return;
		}
		if (!eating && waited++ < delay.getInt()) {
			return;
		}
		eating = true;
		slots.select(best, false);
		Keys.hold(mc.options.keyUse, true);
	}

	private boolean healing() {
		return mc.player.getHealth() < health.get() * 2;
	}

	/** Slot mit dem sättigendsten Essen in [from, to), -1 = keins. */
	private int bestFood(int from, int to) {
		Inventory inv = mc.player.getInventory();
		int best = -1;
		float bestSaturation = -1;
		for (int slot = from; slot < to; slot++) {
			ItemStack stack = inv.getItem(slot);
			if (!stack.has(DataComponents.FOOD)) {
				continue;
			}
			String path = BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath();
			if (path.contains("rotten_flesh") || path.contains("spider_eye") || path.contains("pufferfish")
				|| path.contains("chorus_fruit") || path.contains("poisonous_potato")
				|| path.contains("golden_apple") || path.equals("suspicious_stew")) {
				continue;
			}
			FoodProperties props = stack.get(DataComponents.FOOD);
			if (props != null && props.saturation() > bestSaturation) {
				bestSaturation = props.saturation();
				best = slot;
			}
		}
		return best;
	}
}
