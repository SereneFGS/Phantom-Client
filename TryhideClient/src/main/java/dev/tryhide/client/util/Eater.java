package dev.tryhide.client.util;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;

/**
 * Isst ein Item aus der Hotbar komplett auf (z. B. einen Goldapfel), so wie AutoEat: Slot wählen und die
 * Rechtsklick-Taste festhalten, bis Minecraft mit dem Essen fertig ist. Danach zurück zum alten Slot.
 */
public final class Eater {
	private int oldSlot = -1;
	private int ticks;

	public boolean isEating() {
		return oldSlot != -1;
	}

	public void start(int slot) {
		LocalPlayer player = Minecraft.getInstance().player;
		if (player == null || slot < 0 || slot > 8) {
			return;
		}
		if (!isEating()) {
			oldSlot = player.getInventory().getSelectedSlot();
		}
		player.getInventory().setSelectedSlot(slot);
		Minecraft.getInstance().options.keyUse.setDown(true);
		ticks = 0;
	}

	/** Jeden Tick aufrufen, solange gegessen wird. Gibt false zurück, sobald das Essen vorbei ist. */
	public boolean tick() {
		if (!isEating()) {
			return false;
		}
		LocalPlayer player = Minecraft.getInstance().player;
		ticks++;
		// Nach ein paar Ticks muss Minecraft "am Benutzen" sein. Hört das auf, ist das Item gegessen.
		if (player == null || (ticks > 5 && !player.isUsingItem()) || ticks > 80) {
			stop();
			return false;
		}
		Minecraft.getInstance().options.keyUse.setDown(true);
		return true;
	}

	public void stop() {
		if (!isEating()) {
			return;
		}
		Minecraft mc = Minecraft.getInstance();
		mc.options.keyUse.setDown(false);
		if (mc.player != null) {
			mc.player.getInventory().setSelectedSlot(oldSlot);
		}
		oldSlot = -1;
	}
}
