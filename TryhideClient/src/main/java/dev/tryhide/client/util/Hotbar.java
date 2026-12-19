package dev.tryhide.client.util;

import java.util.function.Predicate;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;

/**
 * Helfer für Module, die Items aus der Hotbar benutzen (Suppen, Tränke, Goldäpfel, Perlen ...).
 *
 * Slot-Nummern: Im Inventar sind 0–8 die Hotbar und 9–35 der Rest. Im Spieler-Menü (für Inventar-Klicks) liegt die
 * Hotbar dagegen auf 36–44, siehe {@link #menuSlot(int)}.
 */
public final class Hotbar {
	private Hotbar() {
	}

	/** Hotbar-Slot (0–8) mit passendem Item. Der gerade gewählte Slot wird bevorzugt. -1 = keiner. */
	public static int find(Predicate<ItemStack> filter) {
		LocalPlayer player = Minecraft.getInstance().player;
		if (player == null) {
			return -1;
		}
		Inventory inv = player.getInventory();
		int selected = inv.getSelectedSlot();
		if (filter.test(inv.getItem(selected))) {
			return selected;
		}
		for (int slot = 0; slot < 9; slot++) {
			if (filter.test(inv.getItem(slot))) {
				return slot;
			}
		}
		return -1;
	}

	/** Slot im restlichen Inventar (9–35) mit passendem Item. -1 = keiner. */
	public static int findInInventory(Predicate<ItemStack> filter) {
		LocalPlayer player = Minecraft.getInstance().player;
		if (player == null) {
			return -1;
		}
		Inventory inv = player.getInventory();
		for (int slot = 9; slot < 36; slot++) {
			if (filter.test(inv.getItem(slot))) {
				return slot;
			}
		}
		return -1;
	}

	/** Gibt es in der Hotbar einen leeren Slot? */
	public static boolean hasEmptySlot() {
		return find(ItemStack::isEmpty) >= 0;
	}

	/** Inventar-Index (0–35) → Slot-Nummer im Spieler-Menü für {@code handleContainerInput}. */
	public static int menuSlot(int inventoryIndex) {
		return inventoryIndex < 9 ? inventoryIndex + 36 : inventoryIndex;
	}

	public static boolean isSoup(ItemStack stack) {
		return stack.is(Items.MUSHROOM_STEW) || stack.is(Items.RABBIT_STEW) || stack.is(Items.BEETROOT_SOUP);
	}

	public static boolean isSplashPotion(ItemStack stack) {
		return stack.is(Items.SPLASH_POTION);
	}

	/** Wurftrank der Heilung (I oder II). */
	public static boolean isHealingSplash(ItemStack stack) {
		if (!stack.is(Items.SPLASH_POTION)) {
			return false;
		}
		PotionContents contents = stack.get(DataComponents.POTION_CONTENTS);
		return contents != null && (contents.is(Potions.HEALING) || contents.is(Potions.STRONG_HEALING));
	}

	public static boolean isGapple(ItemStack stack, boolean allowEnchanted) {
		return stack.is(Items.GOLDEN_APPLE) || (allowEnchanted && stack.is(Items.ENCHANTED_GOLDEN_APPLE));
	}

	/**
	 * Wechselt kurz auf den Slot, macht einen Rechtsklick in die Luft und wechselt zurück, alles im selben Tick.
	 * Mit {@code pitch} wird dabei kurz in diese Höhe geschaut (90 = senkrecht nach unten, z. B. für Tränke).
	 * Minecraft schickt die Blickrichtung im Benutzen-Paket mit, deshalb reicht es, sie nur kurz zu setzen.
	 */
	public static void useFromSlot(int slot, Float pitch) {
		Minecraft mc = Minecraft.getInstance();
		LocalPlayer player = mc.player;
		if (player == null || mc.gameMode == null || slot < 0 || slot > 8) {
			return;
		}
		Inventory inv = player.getInventory();
		int oldSlot = inv.getSelectedSlot();
		float oldPitch = player.getXRot();

		inv.setSelectedSlot(slot);
		if (pitch != null) {
			player.setXRot(pitch);
		}
		mc.gameMode.useItem(player, InteractionHand.MAIN_HAND);
		if (pitch != null) {
			player.setXRot(oldPitch);
		}
		inv.setSelectedSlot(oldSlot);
	}
}
