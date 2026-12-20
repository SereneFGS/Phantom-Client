package dev.phantom.client.modules.player;

import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.client.gui.screens.inventory.ShulkerBoxScreen;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;

import dev.phantom.client.module.Category;
import dev.phantom.client.module.Module;
import dev.phantom.client.module.Modules;
import dev.phantom.client.setting.BoolSetting;
import dev.phantom.client.setting.NumberSetting;

/**
 * Räumt geöffnete Kisten und Shulkerkisten automatisch in dein Inventar.
 */
public class ChestStealer extends Module {
	public final NumberSetting delay = add(
		new NumberSetting("Verzögerung", "Ticks zwischen zwei Stacks (20 Ticks = 1 Sekunde).", 2, 0, 20, 1));
	public final BoolSetting autoClose = add(new BoolSetting("Schließen", "Kiste schließen, wenn sie leer ist.", true));
	public final BoolSetting shulkers = add(new BoolSetting("Shulker", "Auch Shulkerkisten leeren.", true));

	public final BoolSetting skipMenus = add(new BoolSetting("Nur echte Kisten",
		"Server-Menüs (z. B. Spielauswahl) und umbenannte Kisten in Ruhe lassen.", true));

	public final BoolSetting skipJunk = add(new BoolSetting("Müll liegen lassen",
		"Nicht nehmen, was der InventoryCleaner wegwerfen würde.", false));
	public final NumberSetting startDelay = add(new NumberSetting("Start-Verzögerung",
		"Ticks warten, nachdem die Kiste aufgegangen ist.", 3, 0, 40, 1));

	private int timer;
	private int lastContainer = -1;
	private int lastSlot = -1;
	private int sameSlotCount;
	private final java.util.Set<Integer> stuck = new java.util.HashSet<>();

	public ChestStealer() {
		super("ChestStealer", "Räumt geöffnete Kisten automatisch in dein Inventar.", Category.PLAYER);
	}

	@Override
	public void onTick() {
		if (!inGame() || mc.gameMode == null) {
			return;
		}
		int containerSlots;
		if (mc.screen instanceof ContainerScreen chest) {
			containerSlots = chest.getMenu().getRowCount() * 9;
		} else if (shulkers.isOn() && mc.screen instanceof ShulkerBoxScreen) {
			containerSlots = 27;
		} else {
			lastContainer = -1;
			return;
		}

		if (skipMenus.isOn() && !(mc.screen.getTitle().getContents() instanceof TranslatableContents)) {
			return;
		}
		AbstractContainerMenu menu = mc.player.containerMenu;
		if (menu.containerId != lastContainer) {
			lastContainer = menu.containerId;
			timer = startDelay.getInt();
			lastSlot = -1;
			sameSlotCount = 0;
			stuck.clear();
		}
		if (timer > 0) {
			timer--;
			return;
		}

		for (int i = 0; i < containerSlots && i < menu.slots.size(); i++) {
			Slot slot = menu.slots.get(i);
			if (slot.getItem().isEmpty() || stuck.contains(i)
				|| skipJunk.isOn() && Modules.INVENTORY_CLEANER.isJunk(slot.getItem())) {
				continue;
			}
			// Bleibt ein Slot voll (Inventar voll), nach drei Versuchen überspringen.
			if (i == lastSlot && ++sameSlotCount >= 3) {
				stuck.add(i);
				sameSlotCount = 0;
				continue;
			}
			if (i != lastSlot) {
				lastSlot = i;
				sameSlotCount = 0;
			}
			mc.gameMode.handleContainerInput(menu.containerId, i, 0, ContainerInput.QUICK_MOVE, mc.player);
			timer = delay.getInt();
			return;
		}

		// Nur schließen, wenn wirklich alles herausgeholt wurde.
		if (autoClose.isOn() && stuck.isEmpty()) {
			mc.player.closeContainer();
		}
	}
}
