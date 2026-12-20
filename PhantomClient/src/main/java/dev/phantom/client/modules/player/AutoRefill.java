package dev.phantom.client.modules.player;

import java.util.Set;

import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import dev.phantom.client.module.Category;
import dev.phantom.client.module.Module;
import dev.phantom.client.setting.BoolSetting;
import dev.phantom.client.setting.NumberSetting;

/**
 * Füllt Hotbar-Stapel aus dem Inventar nach, z. B. Blöcke beim Bauen oder Essen. Kampf-Items wie Totems, Kristalle,
 * Tränke oder Goldäpfel werden nur mit der Einstellung "Kampf-Items" nachgefüllt.
 */
public class AutoRefill extends Module {
	private static final Set<String> COMBAT_ITEMS = Set.of("totem_of_undying", "end_crystal", "respawn_anchor",
		"golden_apple", "enchanted_golden_apple", "potion", "splash_potion", "lingering_potion", "mushroom_stew",
		"ender_pearl", "experience_bottle", "wind_charge");

	public final NumberSetting threshold = add(new NumberSetting("Ab Anzahl",
		"Nachfüllen, wenn der Stapel so klein oder kleiner ist.", 8, 1, 63, 1));
	public final BoolSetting refillEmpty = add(new BoolSetting("Leere Slots",
		"Auch nachfüllen, wenn ein Slot gerade leer geworden ist.", true));
	public final BoolSetting combat = add(new BoolSetting("Kampf-Items",
		"Auch Totems, Kristalle, Tränke, Goldäpfel, Perlen usw. nachfüllen.", false));
	public final NumberSetting delay = add(new NumberSetting("Pause", "Ticks zwischen zwei Aktionen.", 2, 0, 10, 1));

	private final Item[] lastItems = new Item[9];
	private LocalPlayer owner;
	private int cooldown;

	public AutoRefill() {
		super("AutoRefill", "Füllt Stapel in der Hotbar aus dem Inventar nach.", Category.PLAYER);
	}

	@Override
	protected void onEnable() {
		owner = null; // beim nächsten Tick neu merken
		cooldown = 0;
	}

	private static boolean isCombatItem(Item item) {
		return COMBAT_ITEMS.contains(BuiltInRegistries.ITEM.getKey(item).getPath());
	}

	@Override
	public void onTick() {
		if (!inGame() || mc.gameMode == null) {
			return;
		}
		if (mc.screen != null || owner != mc.player) {
			// Was du selbst im Inventar umräumst, soll nicht wieder zurückgeholt werden
			owner = mc.player;
			for (int i = 0; i < 9; i++) {
				ItemStack stack = owner.getInventory().getItem(i);
				lastItems[i] = stack.isEmpty() ? null : stack.getItem();
			}
			return;
		}
		AbstractContainerMenu menu = mc.player.inventoryMenu;
		if (mc.player.containerMenu != menu || !menu.getCarried().isEmpty()) {
			return;
		}
		if (cooldown > 0) {
			cooldown--;
			return;
		}
		Inventory inv = mc.player.getInventory();
		for (int hotbar = 0; hotbar < 9; hotbar++) {
			ItemStack stack = inv.getItem(hotbar);
			Item wanted = null;
			if (stack.isEmpty()) {
				if (refillEmpty.isOn()) {
					wanted = lastItems[hotbar];
				}
			} else if (stack.isStackable() && stack.getCount() <= threshold.getInt()
				&& stack.getCount() < stack.getMaxStackSize()) {
				wanted = stack.getItem();
			}
			if (!stack.isEmpty()) {
				lastItems[hotbar] = stack.getItem();
			}
			if (wanted == null || !combat.isOn() && isCombatItem(wanted)) {
				continue;
			}
			int source = findSource(inv, stack, wanted);
			if (source < 0) {
				if (stack.isEmpty()) {
					lastItems[hotbar] = null;
				}
				continue;
			}
			// Spieler-Inventar: Slot 9-35 = Inventar, 36-44 = Hotbar
			int hotbarSlot = 36 + hotbar;
			mc.gameMode.handleContainerInput(menu.containerId, source, 0, ContainerInput.PICKUP, mc.player);
			mc.gameMode.handleContainerInput(menu.containerId, hotbarSlot, 0, ContainerInput.PICKUP, mc.player);
			if (!menu.getCarried().isEmpty()) {
				mc.gameMode.handleContainerInput(menu.containerId, source, 0, ContainerInput.PICKUP, mc.player);
			}
			cooldown = delay.getInt();
			return;
		}
	}

	private static int findSource(Inventory inv, ItemStack current, Item wanted) {
		for (int i = 9; i < 36; i++) {
			ItemStack other = inv.getItem(i);
			if (other.isEmpty() || other.getItem() != wanted) {
				continue;
			}
			if (!current.isEmpty() && !ItemStack.isSameItemSameComponents(current, other)) {
				continue;
			}
			return i;
		}
		return -1;
	}
}
