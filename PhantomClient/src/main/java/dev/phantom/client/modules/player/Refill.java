package dev.phantom.client.modules.player;

import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import dev.phantom.client.module.Category;
import dev.phantom.client.module.Module;
import dev.phantom.client.setting.BoolSetting;
import dev.phantom.client.setting.NumberSetting;
import dev.phantom.client.util.Hotbar;

/**
 * Füllt leere Hotbar-Slots mit Suppen, Heiltränken oder Goldäpfeln aus dem Inventar auf (Gegenstück zu AutoRefill,
 * das Kampf-Items absichtlich auslässt).
 *
 * Ein Shift-Klick (QUICK_MOVE) auf einen Slot im oberen Inventar schiebt das Item in die Hotbar. Das wird
 * wiederholt, bis die Hotbar voll ist oder nichts Passendes mehr da ist.
 */
public class Refill extends Module {
	public final BoolSetting soups = add(new BoolSetting("Suppen", "Suppen nachfüllen.", true));
	public final BoolSetting potions = add(new BoolSetting("Heiltränke", "Wurftränke der Heilung nachfüllen.", true));
	public final BoolSetting gapples = add(new BoolSetting("Goldäpfel", "Goldäpfel nachfüllen.", false));
	public final BoolSetting crystals = add(new BoolSetting("Endkristalle", "Endkristalle nachfüllen.", false));
	public final BoolSetting pearls = add(new BoolSetting("Enderperlen", "Enderperlen nachfüllen.", false));
	public final BoolSetting totems = add(new BoolSetting("Totems", "Totems nachfüllen.", false));
	public final BoolSetting onlyInventory = add(new BoolSetting("Nur im Inventar",
		"Nur auffüllen, solange du dein Inventar geöffnet hast.", true));
	public final NumberSetting delay = add(new NumberSetting("Verzögerung", "Ticks zwischen zwei Klicks.", 1, 0, 10, 1));

	private int cooldown;

	public Refill() {
		super("Refill", "Füllt die Hotbar mit Suppen, Heiltränken oder Goldäpfeln auf.", Category.PLAYER);
	}

	private boolean wanted(ItemStack stack) {
		return (soups.isOn() && Hotbar.isSoup(stack)) || (potions.isOn() && Hotbar.isHealingSplash(stack))
			|| (gapples.isOn() && Hotbar.isGapple(stack, false))
			|| (crystals.isOn() && stack.is(Items.END_CRYSTAL)) || (pearls.isOn() && stack.is(Items.ENDER_PEARL))
			|| (totems.isOn() && stack.is(Items.TOTEM_OF_UNDYING));
	}

	@Override
	public void onTick() {
		if (cooldown > 0) {
			cooldown--;
			return;
		}
		if (!inGame() || mc.gameMode == null) {
			return;
		}
		boolean inventoryOpen = mc.screen instanceof InventoryScreen;
		if ((onlyInventory.isOn() && !inventoryOpen) || (mc.screen != null && !inventoryOpen)) {
			return;
		}
		LocalPlayer player = mc.player;
		if (player.containerMenu != player.inventoryMenu || !Hotbar.hasEmptySlot()) {
			return;
		}
		int slot = Hotbar.findInInventory(this::wanted);
		if (slot < 0) {
			return;
		}
		mc.gameMode.handleContainerInput(player.inventoryMenu.containerId, slot, 0, ContainerInput.QUICK_MOVE, player);
		cooldown = delay.getInt();
	}
}
