package dev.phantom.client.util;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.player.Inventory;

/** Hält für ein Modul einen Hotbar-Slot und stellt danach den vorherigen wieder her. */
public final class SlotSwap {
	private LocalPlayer player;
	private int oldSlot = -1;
	private int chosenSlot = -1;
	private boolean spoofing;

	/** Slot auswählen. Mit spoof sieht ihn nur der Server. */
	public void select(int slot, boolean spoof) {
		LocalPlayer current = Minecraft.getInstance().player;
		if (current == null) {
			return;
		}
		if (player != current) {
			// Neue Welt oder Respawn: der alte Slot gehört zu einem anderen Inventar
			player = current;
			oldSlot = -1;
		}
		if (spoof) {
			Placement.spoofSlot(slot);
			spoofing = true;
			return;
		}
		stopSpoof();
		Inventory inv = current.getInventory();
		if (slot != inv.getSelectedSlot()) {
			if (oldSlot < 0) {
				oldSlot = inv.getSelectedSlot();
			}
			inv.setSelectedSlot(slot);
		}
		chosenSlot = slot;
	}

	/** Ist gerade ein anderer Slot als vorher gewählt? */
	public boolean isActive() {
		return oldSlot >= 0;
	}

	private void stopSpoof() {
		if (spoofing) {
			spoofing = false;
			Placement.spoofSlot(-1);
		}
	}

	/** Fertig. restore = wieder den Slot von vorher auswählen, außer du hast inzwischen selbst gewechselt. */
	public void release(boolean restore) {
		stopSpoof();
		LocalPlayer current = Minecraft.getInstance().player;
		if (restore && oldSlot >= 0 && current != null && current == player
			&& current.getInventory().getSelectedSlot() == chosenSlot) {
			current.getInventory().setSelectedSlot(oldSlot);
		}
		oldSlot = -1;
	}
}
