package dev.phantom.client.modules.player;

import com.google.gson.JsonObject;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

import dev.phantom.client.module.Category;
import dev.phantom.client.module.Module;
import dev.phantom.client.setting.BoolSetting;
import dev.phantom.client.setting.ModeSetting;
import dev.phantom.client.util.SlotSwap;
import dev.phantom.client.util.Smash;

/**
 * Wechselt beim Schlagen automatisch auf die beste Waffe in der Hotbar.
 *
 * Der Mixin {@code MultiPlayerGameModeMixin} ruft {@link #beforeAttack} direkt vor jedem Schlag auf. Minecraft schickt
 * den gewählten Slot erst kurz danach an den Server, deshalb zählt der Schlag schon mit der neuen Waffe.
 * Nach einer Sekunde ohne Schlag wird auf Wunsch zurückgewechselt.
 */
public class AutoSwap extends Module {
	public final ModeSetting weapon = add(new ModeSetting("Waffe",
		"Welche Waffe bevorzugt wird. Äxte machen mehr Schaden pro Schlag, Schwerter erlauben mehr Schläge pro Sekunde. "
			+ "Hältst du einen Mace, bleibt er immer in der Hand.", "Schwert", "Schwert", "Axt", "Mace"));
	public final BoolSetting swapBack = add(new BoolSetting("Zurückwechseln",
		"Nach dem Kampf wieder den vorherigen Slot auswählen.", true));

	private final SlotSwap slots = new SlotSwap();
	private int idleTicks;

	public AutoSwap() {
		super("AutoSwap", "Wechselt beim Schlagen automatisch auf die beste Waffe.", Category.PLAYER);
	}

	@Override
	protected void onDisable() {
		slots.release(swapBack.isOn());
	}

	/** Früher gab es nur den Schalter "Axt bevorzugen". */
	@Override
	public void migrate(JsonObject settings) {
		if (!settings.has(weapon.getName()) && settings.has("Axt bevorzugen")
			&& settings.get("Axt bevorzugen").getAsBoolean()) {
			weapon.set("Axt");
		}
	}

	/** Vom Mixin direkt vor jedem Schlag aufgerufen. */
	public void beforeAttack(Entity target) {
		if (!isEnabled() || !inGame() || !(target instanceof LivingEntity)) {
			return;
		}
		if (Smash.isHolding(mc.player)) {
			idleTicks = 0;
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
			slots.select(best, false);
		}
		idleTicks = 0;
	}

	@Override
	public void onTick() {
		if (slots.isActive() && ++idleTicks > 20) {
			slots.release(swapBack.isOn());
		}
	}

	/** Grobe Bewertung nach Schaden: Schwert/Axt und Material. Keine Waffe = 0. */
	private double weaponScore(ItemStack stack) {
		if (stack.isEmpty()) {
			return 0;
		}
		String path = BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath();
		double score;
		if (path.endsWith("_sword")) {
			score = material(path, 4, 4, 5, 6, 7, 8) + (weapon.is("Schwert") ? 4 : 0);
		} else if (path.endsWith("_axe")) {
			score = material(path, 7, 7, 9, 9, 9, 10) + (weapon.is("Axt") ? 4 : 0);
		} else if (path.equals("mace")) {
			score = weapon.is("Mace") ? 20 : 6;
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
