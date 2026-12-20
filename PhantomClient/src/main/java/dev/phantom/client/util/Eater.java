package dev.phantom.client.util;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;

/** Isst ein Item aus der Hotbar: Slot wechseln, Rechtsklick halten, danach alles zurücksetzen. */
public final class Eater {
	/** Wer gerade isst. Es kann immer nur ein Modul gleichzeitig essen. */
	private static Eater active;

	private final SlotSwap slots = new SlotSwap();
	private LocalPlayer player;
	private int slot;
	private int ticks;

	/** Isst gerade irgendein Modul etwas Wichtiges (z. B. einen Goldapfel)? */
	public static boolean isBusy() {
		return active != null && active.player == Minecraft.getInstance().player;
	}

	public boolean isEating() {
		return active == this;
	}

	public void start(int slot) {
		LocalPlayer current = Minecraft.getInstance().player;
		if (current == null || slot < 0 || slot > 8 || isBusy()) {
			return;
		}
		active = this;
		player = current;
		this.slot = slot;
		ticks = 0;
		slots.select(slot, false);
		Keys.hold(Minecraft.getInstance().options.keyUse, true);
	}

	/** Jeden Tick aufrufen, solange gegessen wird. Gibt false zurück, sobald das Essen vorbei ist. */
	public boolean tick() {
		if (!isEating()) {
			return false;
		}
		ticks++;
		LocalPlayer current = Minecraft.getInstance().player;
		// Nach ein paar Ticks muss Minecraft "am Benutzen" sein. Hört das auf, ist das Item gegessen.
		if (current == null || current != player || !current.isAlive() || ticks > 5 && !current.isUsingItem() || ticks > 80
			|| current.getInventory().getSelectedSlot() != slot) {
			stop();
			return false;
		}
		Keys.hold(Minecraft.getInstance().options.keyUse, true);
		return true;
	}

	public void stop() {
		if (!isEating()) {
			return;
		}
		active = null;
		player = null;
		Keys.reset(Minecraft.getInstance().options.keyUse);
		slots.release(true);
	}
}
