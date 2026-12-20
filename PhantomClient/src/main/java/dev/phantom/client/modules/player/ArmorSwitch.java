package dev.phantom.client.modules.player;

import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import dev.phantom.client.module.ActionModule;
import dev.phantom.client.module.Category;
import dev.phantom.client.util.Chat;
import dev.phantom.client.util.Hotbar;
import dev.phantom.client.util.Gear;

/**
 * Wechselt per Tastendruck zwischen Elytra und Brustplatte.
 *
 * Trägst du eine Elytra, wird die beste Brustplatte aus dem Inventar angezogen, sonst die Elytra. Getauscht wird mit
 * drei Klicks: Teil aufnehmen, auf den Brust-Slot (6) klicken, altes Teil zurücklegen.
 * Leg dir dafür im ClickGUI eine Taste fest.
 */
public class ArmorSwitch extends ActionModule {
	private static final int CHEST_MENU_SLOT = 6;

	public ArmorSwitch() {
		super("ArmorSwitch", "Wechselt per Taste zwischen Elytra und Brustplatte.", Category.PLAYER);
	}

	@Override
	protected void run() {
		LocalPlayer player = mc.player;
		if (player.containerMenu != player.inventoryMenu) {
			return;
		}
		ItemStack worn = player.getItemBySlot(EquipmentSlot.CHEST);
		boolean wearingElytra = worn.is(Items.ELYTRA);

		Inventory inv = player.getInventory();
		int target = -1;
		double bestScore = 0;
		for (int i = 0; i < 36; i++) {
			ItemStack stack = inv.getItem(i);
			if (wearingElytra) {
				double score = player.getEquipmentSlotForItem(stack) == EquipmentSlot.CHEST
					? Gear.armorScore(stack) : 0;
				if (score > bestScore) {
					bestScore = score;
					target = i;
				}
			} else if (stack.is(Items.ELYTRA)) {
				target = i;
				break;
			}
		}
		if (target < 0) {
			Chat.info(wearingElytra ? "ArmorSwitch: keine Brustplatte im Inventar." : "ArmorSwitch: keine Elytra im Inventar.");
			return;
		}

		int menuId = player.inventoryMenu.containerId;
		int from = Hotbar.menuSlot(target);
		if (worn.isEmpty()) {
			mc.gameMode.handleContainerInput(menuId, from, 0, ContainerInput.QUICK_MOVE, player);
		} else {
			mc.gameMode.handleContainerInput(menuId, from, 0, ContainerInput.PICKUP, player);
			mc.gameMode.handleContainerInput(menuId, CHEST_MENU_SLOT, 0, ContainerInput.PICKUP, player);
			mc.gameMode.handleContainerInput(menuId, from, 0, ContainerInput.PICKUP, player);
		}
	}
}
