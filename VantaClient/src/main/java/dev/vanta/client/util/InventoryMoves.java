package dev.vanta.client.util;

import java.util.function.Predicate;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;

/**
 * Items per Slot-Klick aus dem ganzen Inventar holen, auch wenn es geschlossen ist.
 *
 * Es ist immer ein einziger Tausch-Klick, derselbe wie mit den Zahlentasten oder F über einem Slot im Inventar. So kann
 * nie ein Item an der Maus hängen bleiben.
 */
public final class InventoryMoves {
	/** Knopf-Nummer der Nebenhand bei einem Tausch-Klick. */
	private static final int OFFHAND_BUTTON = 40;

	private InventoryMoves() {
	}

	/** Darf gerade geklickt werden? Auch mit offenem Chat oder ClickGUI, aber nicht, solange eine Kiste offen ist oder ein Item an der Maus hängt. */
	public static boolean isPossible() {
		Minecraft mc = Minecraft.getInstance();
		LocalPlayer player = mc.player;
		return player != null && mc.gameMode != null && player.containerMenu == player.inventoryMenu
			&& player.inventoryMenu.getCarried().isEmpty();
	}

	/** Slot (0–35) mit passendem Item, -1 = keiner. */
	public static int find(Predicate<ItemStack> filter, boolean hotbarFirst) {
		int hotbar = Hotbar.find(filter);
		int rest = Hotbar.findInInventory(filter);
		if (hotbarFirst) {
			return hotbar >= 0 ? hotbar : rest;
		}
		return rest >= 0 ? rest : hotbar;
	}

	/** Tauscht einen Slot (0–35) mit der Nebenhand. */
	public static void swapWithOffhand(int slot) {
		swap(slot, OFFHAND_BUTTON);
	}

	/**
	 * Hotbar-Slot mit passendem Item. Liegt es nur im Inventar und ist das erlaubt, wird es in die Hotbar geholt.
	 * @return 0–8 oder -1, wenn es nichts Passendes gibt
	 */
	public static int toHotbar(Predicate<ItemStack> filter, boolean fromInventory) {
		int slot = Hotbar.find(filter);
		if (slot >= 0 || !fromInventory) {
			return slot;
		}
		int source = Hotbar.findInInventory(filter);
		return source < 0 ? -1 : toHotbar(source);
	}

	/**
	 * Holt einen Slot (9–35) in die Hotbar.
	 * @return Hotbar-Slot oder -1, wenn gerade nicht geklickt werden darf
	 */
	public static int toHotbar(int source) {
		if (!isPossible()) {
			return -1;
		}
		int target = targetSlot(Minecraft.getInstance().player.getInventory());
		swap(source, target);
		return target;
	}

	/**
	 * Holt einen Slot (9–35) in einen bestimmten Hotbar-Slot (0–8). Was dort lag, landet an seiner Stelle.
	 * @return false, wenn gerade nicht geklickt werden darf
	 */
	public static boolean toHotbarSlot(int source, int hotbarSlot) {
		if (!isPossible() || source < 9 || source > 35 || hotbarSlot < 0 || hotbarSlot > 8) {
			return false;
		}
		swap(source, hotbarSlot);
		return true;
	}

	private static void swap(int slot, int button) {
		Minecraft mc = Minecraft.getInstance();
		mc.gameMode.handleContainerInput(mc.player.inventoryMenu.containerId, Hotbar.menuSlot(slot), button,
			ContainerInput.SWAP, mc.player);
	}

	/** Am liebsten ein leerer Slot, dann einer mit Blöcken, sonst der letzte. Nie das, was du in der Hand hast. */
	private static int targetSlot(Inventory inv) {
		int selected = inv.getSelectedSlot();
		int blocks = -1;
		for (int slot = 0; slot < 9; slot++) {
			ItemStack stack = inv.getItem(slot);
			if (stack.isEmpty()) {
				return slot;
			}
			if (slot != selected && stack.getItem() instanceof BlockItem) {
				blocks = slot;
			}
		}
		return blocks >= 0 ? blocks : selected == 8 ? 7 : 8;
	}
}
