package dev.phantom.client.modules.player;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;

import dev.phantom.client.module.Category;
import dev.phantom.client.module.Module;
import dev.phantom.client.setting.BoolSetting;
import dev.phantom.client.setting.NumberSetting;
import dev.phantom.client.util.Chat;

/**
 * Sortiert das Inventar (ohne Hotbar): erst Werkzeuge/Rüstung, dann Blöcke, dann Essen, dann der Rest, jeweils nach
 * Name. Gleiche Stapel werden vorher zusammengelegt.
 */
public class AutoSort extends Module {
	public final BoolSetting onOpen = add(new BoolSetting("Beim Öffnen",
		"Jedes Mal sortieren, wenn du dein Inventar öffnest. Aus = einmal sortieren beim Einschalten.", false));
	public final NumberSetting delay = add(new NumberSetting("Pause", "Ticks zwischen zwei Klicks.", 1, 0, 10, 1));

	private boolean running;
	private boolean wasInventoryOpen;
	private int cooldown;
	private int steps;

	public AutoSort() {
		super("AutoSort", "Sortiert dein Inventar nach Art und Name.", Category.PLAYER);
	}

	@Override
	public boolean savesState() {
		return onOpen.isOn();
	}

	@Override
	protected void onEnable() {
		running = !onOpen.isOn();
		steps = 0;
		wasInventoryOpen = false;
	}

	private static int group(ItemStack s) {
		if (s.isDamageableItem()) {
			return 0;
		}
		if (s.getItem() instanceof BlockItem) {
			return 1;
		}
		if (s.has(DataComponents.FOOD)) {
			return 2;
		}
		return 3;
	}

	private static final Comparator<ItemStack> ORDER = Comparator.comparingInt(AutoSort::group)
		.thenComparing(s -> BuiltInRegistries.ITEM.getKey(s.getItem()).getPath())
		.thenComparing(Comparator.comparingInt(ItemStack::getCount).reversed());

	@Override
	public void onTick() {
		if (!inGame() || mc.gameMode == null) {
			return;
		}
		boolean invOpen = mc.screen instanceof InventoryScreen;
		if (onOpen.isOn() && invOpen && !wasInventoryOpen) {
			running = true;
			steps = 0;
		}
		wasInventoryOpen = invOpen;
		if (!running) {
			return;
		}
		if (mc.screen != null && !invOpen) {
			return;
		}
		AbstractContainerMenu menu = mc.player.inventoryMenu;
		if (mc.player.containerMenu != menu) {
			return;
		}
		if (!menu.getCarried().isEmpty()) {
			// Etwas hängt am Mauszeiger: in einen freien Slot legen
			int free = firstEmpty();
			if (free >= 0) {
				click(menu, free);
			}
			return;
		}
		if (cooldown > 0) {
			cooldown--;
			return;
		}
		if (++steps > 400 || !step(menu)) {
			running = false;
			if (!onOpen.isOn()) {
				Chat.info("Inventar sortiert.");
				setEnabled(false);
			}
		}
		cooldown = delay.getInt();
	}

	private int firstEmpty() {
		var inv = mc.player.getInventory();
		for (int i = 9; i < 36; i++) {
			if (inv.getItem(i).isEmpty()) {
				return i;
			}
		}
		return -1;
	}

	private void click(AbstractContainerMenu menu, int slot) {
		mc.gameMode.handleContainerInput(menu.containerId, slot, 0, ContainerInput.PICKUP, mc.player);
	}

	/** Ein Schritt. false = fertig. */
	private boolean step(AbstractContainerMenu menu) {
		var inv = mc.player.getInventory();
		// 1. Gleiche, nicht volle Stapel zusammenlegen
		for (int a = 9; a < 36; a++) {
			ItemStack sa = inv.getItem(a);
			if (sa.isEmpty() || !sa.isStackable() || sa.getCount() >= sa.getMaxStackSize()) {
				continue;
			}
			for (int b = a + 1; b < 36; b++) {
				ItemStack sb = inv.getItem(b);
				if (!sb.isEmpty() && ItemStack.isSameItemSameComponents(sa, sb)) {
					click(menu, b);
					click(menu, a);
					if (!menu.getCarried().isEmpty()) {
						click(menu, b);
					}
					return true;
				}
			}
		}
		// 2. Sortieren: für jede Position das richtige Item suchen und tauschen
		List<ItemStack> wanted = new ArrayList<>();
		for (int i = 9; i < 36; i++) {
			if (!inv.getItem(i).isEmpty()) {
				wanted.add(inv.getItem(i));
			}
		}
		wanted.sort(ORDER);
		for (int t = 0; t < 27; t++) {
			int slot = 9 + t;
			ItemStack current = inv.getItem(slot);
			ItemStack target = t < wanted.size() ? wanted.get(t) : ItemStack.EMPTY;
			if (target.isEmpty()) {
				return false;
			}
			if (!current.isEmpty() && ORDER.compare(current, target) == 0) {
				continue;
			}
			int from = -1;
			for (int j = slot + 1; j < 36; j++) {
				ItemStack s = inv.getItem(j);
				if (!s.isEmpty() && ORDER.compare(s, target) == 0) {
					from = j;
					break;
				}
			}
			if (from < 0) {
				continue;
			}
			click(menu, from);
			click(menu, slot);
			if (!menu.getCarried().isEmpty()) {
				click(menu, from);
			}
			return true;
		}
		return false;
	}
}
