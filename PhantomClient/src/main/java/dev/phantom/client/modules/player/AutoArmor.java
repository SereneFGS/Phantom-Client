package dev.phantom.client.modules.player;

import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import dev.phantom.client.module.Category;
import dev.phantom.client.module.Module;
import dev.phantom.client.module.Modules;
import dev.phantom.client.setting.BoolSetting;
import dev.phantom.client.setting.NumberSetting;
import dev.phantom.client.util.Hotbar;

/**
 * Zieht automatisch die beste Rüstung aus deinem Inventar an.
 *
 * Ablauf: Für jeden Rüstungsplatz (Kopf, Brust, Beine, Füße) wird im Inventar das beste passende Teil gesucht.
 * "Besser" heißt hier: besseres Material (Netherit > Diamant > Eisen > Kette > Gold > Leder), verzaubert gibt einen
 * kleinen Bonus. Ist der Platz leer, reicht ein Shift-Klick (QUICK_MOVE). Sonst wird getauscht: Teil aufnehmen, auf
 * den Rüstungsplatz klicken (tauscht) und das alte Teil zurücklegen.
 *
 * Slot-Nummern im Spieler-Menü: 5 = Kopf, 6 = Brust, 7 = Beine, 8 = Füße.
 */
public class AutoArmor extends Module {
	private static final EquipmentSlot[] SLOTS = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS,
		EquipmentSlot.FEET};
	private static final int[] MENU_SLOTS = {5, 6, 7, 8};

	public final NumberSetting delay = add(new NumberSetting("Verzögerung",
		"Ticks zwischen zwei Rüstungswechseln.", 2, 0, 20, 1));
	public final BoolSetting keepElytra = add(new BoolSetting("Elytra behalten",
		"Eine angezogene Elytra nicht gegen eine Brustplatte tauschen.", true));

	private int cooldown;

	public AutoArmor() {
		super("AutoArmor", "Zieht automatisch die beste Rüstung aus dem Inventar an.", Category.PLAYER);
	}

	@Override
	public void onTick() {
		if (cooldown > 0) {
			cooldown--;
			return;
		}
		if (!inGame() || mc.gameMode == null || Modules.AUTO_MEND.holdsArmorOff()) {
			return;
		}
		LocalPlayer player = mc.player;
		// Nur mit geschlossenem oder eigenem Inventar, nicht während eine Kiste offen ist.
		if ((mc.screen != null && !(mc.screen instanceof InventoryScreen)) || player.containerMenu != player.inventoryMenu) {
			return;
		}

		Inventory inv = player.getInventory();
		int menuId = player.inventoryMenu.containerId;
		for (int i = 0; i < SLOTS.length; i++) {
			EquipmentSlot slot = SLOTS[i];
			ItemStack worn = player.getItemBySlot(slot);
			if (slot == EquipmentSlot.CHEST && keepElytra.isOn() && worn.is(Items.ELYTRA)) {
				continue;
			}

			int best = -1;
			double bestScore = armorScore(worn);
			for (int j = 0; j < 36; j++) {
				ItemStack stack = inv.getItem(j);
				if (stack.isEmpty() || player.getEquipmentSlotForItem(stack) != slot) {
					continue;
				}
				double score = armorScore(stack);
				if (score > bestScore) {
					bestScore = score;
					best = j;
				}
			}
			if (best < 0) {
				continue;
			}

			int from = Hotbar.menuSlot(best);
			if (worn.isEmpty()) {
				mc.gameMode.handleContainerInput(menuId, from, 0, ContainerInput.QUICK_MOVE, player);
			} else {
				mc.gameMode.handleContainerInput(menuId, from, 0, ContainerInput.PICKUP, player);
				mc.gameMode.handleContainerInput(menuId, MENU_SLOTS[i], 0, ContainerInput.PICKUP, player);
				mc.gameMode.handleContainerInput(menuId, from, 0, ContainerInput.PICKUP, player);
			}
			cooldown = delay.getInt();
			return; // ein Wechsel pro Durchgang
		}
	}

	/** Bewertung eines Rüstungsteils. 0 = keine richtige Rüstung (leer, Elytra, Kürbis ...). */
	public static double armorScore(ItemStack stack) {
		if (stack.isEmpty()) {
			return 0;
		}
		String path = BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath();
		double tier;
		if (path.startsWith("netherite_")) {
			tier = 6;
		} else if (path.startsWith("diamond_")) {
			tier = 5;
		} else if (path.startsWith("iron_")) {
			tier = 4;
		} else if (path.equals("turtle_helmet")) {
			tier = 3.5;
		} else if (path.startsWith("chainmail_")) {
			tier = 3;
		} else if (path.startsWith("golden_")) {
			tier = 2;
		} else if (path.startsWith("leather_")) {
			tier = 1;
		} else {
			return 0;
		}
		return tier + (stack.isEnchanted() ? 0.5 : 0);
	}
}
