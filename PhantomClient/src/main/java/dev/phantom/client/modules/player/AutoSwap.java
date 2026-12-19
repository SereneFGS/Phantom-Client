package dev.phantom.client.modules.player;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

import dev.phantom.client.module.Category;
import dev.phantom.client.module.Module;
import dev.phantom.client.setting.BoolSetting;

/**
 * Wechselt beim Schlagen automatisch auf die beste Waffe in der Hotbar.
 *
 * Der Mixin {@code MultiPlayerGameModeMixin} ruft {@link #beforeAttack} direkt vor jedem Schlag auf. Minecraft schickt
 * den gewählten Slot erst kurz danach an den Server, deshalb zählt der Schlag schon mit der neuen Waffe.
 * Nach einer Sekunde ohne Schlag wird auf Wunsch zurückgewechselt.
 */
public class AutoSwap extends Module {
	public final BoolSetting preferAxe = add(new BoolSetting("Axt bevorzugen",
		"Äxte machen mehr Schaden pro Schlag, Schwerter erlauben mehr Schläge pro Sekunde.", false));
	public final BoolSetting swapBack = add(new BoolSetting("Zurückwechseln",
		"Nach dem Kampf wieder den vorherigen Slot auswählen.", true));

	private int oldSlot = -1;
	private int idleTicks;

	public AutoSwap() {
		super("AutoSwap", "Wechselt beim Schlagen automatisch auf die beste Waffe.", Category.PLAYER);
	}

	@Override
	protected void onDisable() {
		oldSlot = -1;
	}

	/** Vom Mixin direkt vor jedem Schlag aufgerufen. */
	public void beforeAttack(Entity target) {
		if (!isEnabled() || !inGame() || !(target instanceof LivingEntity)) {
			return;
		}
		Inventory inv = mc.player.getInventory();
		int best = -1;
		double bestScore = weaponScore(inv.getItem(inv.getSelectedSlot()));
		for (int slot = 0; slot < 9; slot++) {
			double score = weaponScore(inv.getItem(slot));
			if (score > bestScore) {
				bestScore = score;
				best = slot;
			}
		}
		if (best >= 0) {
			if (oldSlot < 0) {
				oldSlot = inv.getSelectedSlot();
			}
			inv.setSelectedSlot(best);
		}
		idleTicks = 0;
	}

	@Override
	public void onTick() {
		if (oldSlot < 0 || ++idleTicks <= 20) {
			return;
		}
		if (swapBack.isOn() && inGame()) {
			mc.player.getInventory().setSelectedSlot(oldSlot);
		}
		oldSlot = -1;
	}

	/** Grobe Bewertung nach Schaden: Schwert/Axt und Material. Keine Waffe = 0. */
	private double weaponScore(ItemStack stack) {
		if (stack.isEmpty()) {
			return 0;
		}
		String path = BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath();
		double score;
		if (path.endsWith("_sword")) {
			score = material(path, 4, 4, 5, 6, 7, 8) + (preferAxe.isOn() ? 0 : 4);
		} else if (path.endsWith("_axe")) {
			score = material(path, 7, 7, 9, 9, 9, 10) + (preferAxe.isOn() ? 4 : 0);
		} else if (path.equals("mace")) {
			score = 6;
		} else if (path.equals("trident")) {
			score = 9;
		} else {
			return 0;
		}
		return score + (stack.isEnchanted() ? 0.5 : 0);
	}

	private static double material(String path, double wood, double gold, double stone, double iron, double diamond,
		double netherite) {
		if (path.startsWith("netherite_")) {
			return netherite;
		}
		if (path.startsWith("diamond_")) {
			return diamond;
		}
		if (path.startsWith("iron_")) {
			return iron;
		}
		if (path.startsWith("stone_")) {
			return stone;
		}
		if (path.startsWith("golden_")) {
			return gold;
		}
		return wood;
	}
}
