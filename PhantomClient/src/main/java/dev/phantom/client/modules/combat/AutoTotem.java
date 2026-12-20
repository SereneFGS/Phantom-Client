package dev.phantom.client.modules.combat;

import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import net.minecraft.network.protocol.game.ServerboundSetCarriedItemPacket;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import dev.phantom.client.module.Category;
import dev.phantom.client.module.Module;
import dev.phantom.client.setting.BoolSetting;
import dev.phantom.client.setting.ModeSetting;
import dev.phantom.client.setting.NumberSetting;
import dev.phantom.client.util.Chat;
import dev.phantom.client.util.InventoryMoves;
import dev.phantom.client.util.Placement;

/**
 * Hält automatisch ein Totem in der Nebenhand.
 *
 * Aus der Hotbar, ohne Inventar-Klick, genau wie wenn du selbst den Slot wechselst und F drückst:
 * 1. Hotbar-Slot mit dem Totem auswählen
 * 2. Haupt- und Nebenhand tauschen
 * 3. Zurück zum vorherigen Slot
 *
 * Aus dem restlichen Inventar (Einstellung "Ganzes Inventar") geht es mit einem Tausch-Klick, siehe {@link InventoryMoves}.
 */
public class AutoTotem extends Module {
	/** So viele Ticks wird nach einem Tausch höchstens auf die Antwort vom Server gewartet. */
	private static final int PENDING_TIMEOUT_TICKS = 20;

	public final ModeSetting mode = add(new ModeSetting("Modus",
		"Immer: ein Totem bleibt immer in der Nebenhand. Wenig Leben: erst unter der Herz-Grenze.", "Immer", "Immer",
		"Wenig Leben"));
	public final NumberSetting hearts = add(new NumberSetting("Herz-Grenze",
		"Unter so vielen Herzen kommt ein Totem in die Nebenhand (Absorption zählt mit).", 5, 0.5, 10, 0.5)
		.suffix(" Herzen")).visibleWhen(() -> mode.is("Wenig Leben"));
	public final NumberSetting delay = add(new NumberSetting("Verzögerung",
		"Ticks warten, bevor ein neues Totem in die Nebenhand kommt (20 = 1 Sekunde).", 0, 0, 20, 1));
	public final BoolSetting keepOffhand = add(new BoolSetting("Nebenhand behalten",
		"Nur nachlegen, wenn die Nebenhand leer ist. Ein Schild o. Ä. bleibt dann drin.", false));
	public final BoolSetting fromInventory = add(new BoolSetting("Ganzes Inventar",
		"Totems auch per Inventar-Klick aus dem restlichen Inventar holen, nicht nur aus der Hotbar.", true));
	public final BoolSetting hotbarFirst = add(new BoolSetting("Hotbar bevorzugen",
		"Zuerst Totems aus der Hotbar nehmen. Aus = die in der Hotbar werden geschont.", true))
		.visibleWhen(fromInventory::isOn);
	public final BoolSetting hint = add(new BoolSetting("Hinweis",
		"Chat-Hinweis, wenn Totems nur noch im Inventar und nicht in der Hotbar liegen.", true))
		.visibleWhen(() -> !fromInventory.isOn());
	public final BoolSetting showCount = add(new BoolSetting("Anzahl anzeigen",
		"Restliche Totems hinter dem Modulnamen in der ArrayList anzeigen.", true));

	private int delayCounter;
	private int pendingTicks;
	private boolean hintShown;

	public AutoTotem() {
		super("AutoTotem", "Legt automatisch Totems in die Nebenhand, aus der Hotbar oder dem Inventar.",
			Category.COMBAT);
	}

	@Override
	protected void onEnable() {
		delayCounter = 0;
		pendingTicks = 0;
		hintShown = false;
	}

	/** Im ArrayList: wie viele Totems noch einsatzbereit sind (Hotbar + Nebenhand, mit Option auch Inventar). */
	@Override
	public String getSuffix() {
		if (!inGame() || !showCount.isOn()) {
			return null;
		}
		Inventory inv = mc.player.getInventory();
		int count = mc.player.getOffhandItem().is(Items.TOTEM_OF_UNDYING) ? 1 : 0;
		int lastSlot = fromInventory.isOn() ? 36 : 9;
		for (int slot = 0; slot < lastSlot; slot++) {
			if (inv.getItem(slot).is(Items.TOTEM_OF_UNDYING)) {
				count++;
			}
		}
		return Integer.toString(count);
	}

	private boolean isWantedNow() {
		return mode.is("Immer") || mc.player.getHealth() + mc.player.getAbsorptionAmount() < hearts.get() * 2;
	}

	/** Für Offhand: Soll die Nebenhand gerade ein Totem halten, und gibt es eins? */
	public boolean wantsTotem() {
		if (!isEnabled() || !inGame() || !isWantedNow()) {
			return false;
		}
		ItemStack offhand = mc.player.getOffhandItem();
		Inventory inv = mc.player.getInventory();
		return offhand.is(Items.TOTEM_OF_UNDYING) || !(keepOffhand.isOn() && !offhand.isEmpty())
			&& (findHotbarTotem(inv) >= 0 || fromInventory.isOn() && findInventoryTotem(inv) >= 0);
	}

	@Override
	public void onTick() {
		if (!inGame() || !mc.player.isAlive() || mc.player.isSpectator()) {
			pendingTicks = 0;
			return;
		}
		ClientPacketListener connection = mc.getConnection();
		if (connection == null) {
			return;
		}

		ItemStack offhand = mc.player.getOffhandItem();
		if (offhand.is(Items.TOTEM_OF_UNDYING)) {
			delayCounter = 0;
			pendingTicks = 0;
			hintShown = false;
			return;
		}

		// Gerade getauscht: warten, bis der Server die Nebenhand aktualisiert. Sonst würde bei hohem Ping
		// doppelt getauscht und das Totem flöge wieder aus der Nebenhand.
		if (pendingTicks > 0) {
			pendingTicks--;
			return;
		}

		if (!isWantedNow() || keepOffhand.isOn() && !offhand.isEmpty()) {
			delayCounter = 0;
			return;
		}

		// In Kisten, Öfen usw. nichts machen. Das eigene Inventar darf offen sein.
		if (mc.screen instanceof AbstractContainerScreen<?> && !(mc.screen instanceof InventoryScreen)) {
			return;
		}

		Inventory inv = mc.player.getInventory();
		int totemSlot = findHotbarTotem(inv);
		int inventorySlot = fromInventory.isOn() && (totemSlot < 0 || !hotbarFirst.isOn()) ? findInventoryTotem(inv) : -1;
		if (inventorySlot >= 0) {
			totemSlot = -1;
		}
		if (totemSlot < 0 && inventorySlot < 0) {
			delayCounter = 0;
			if (hint.isOn() && !hintShown && !fromInventory.isOn() && findInventoryTotem(inv) >= 0) {
				Chat.info("AutoTotem: Deine Totems liegen nur im Inventar. Leg welche in die Hotbar oder schalte \"Ganzes Inventar\" an.");
				hintShown = true;
			}
			return;
		}
		hintShown = false;

		if (delayCounter < delay.getInt()) {
			delayCounter++;
			return;
		}

		if (totemSlot >= 0) {
			swapIntoOffhand(connection, Placement.serverSlot(inv.getSelectedSlot()), totemSlot);
		} else if (InventoryMoves.isPossible()) {
			InventoryMoves.swapWithOffhand(inventorySlot);
		} else {
			return;
		}
		delayCounter = 0;
		pendingTicks = PENDING_TIMEOUT_TICKS;
	}

	/** Sucht ein Totem in der Hotbar. Der gerade gewählte Slot wird bevorzugt, dann muss nicht gewechselt werden. */
	private static int findHotbarTotem(Inventory inv) {
		int selected = inv.getSelectedSlot();
		if (inv.getItem(selected).is(Items.TOTEM_OF_UNDYING)) {
			return selected;
		}
		for (int slot = 0; slot < 9; slot++) {
			if (inv.getItem(slot).is(Items.TOTEM_OF_UNDYING)) {
				return slot;
			}
		}
		return -1;
	}

	/** Slot (9–35) mit einem Totem im restlichen Inventar, -1 = keiner. */
	private static int findInventoryTotem(Inventory inv) {
		for (int slot = 9; slot < 36; slot++) {
			if (inv.getItem(slot).is(Items.TOTEM_OF_UNDYING)) {
				return slot;
			}
		}
		return -1;
	}

	/** Dieselben Pakete wie Slot-Wechsel + F-Taste. */
	private static void swapIntoOffhand(ClientPacketListener connection, int originalSlot, int totemSlot) {
		boolean switchSlot = totemSlot != originalSlot;
		if (switchSlot) {
			connection.send(new ServerboundSetCarriedItemPacket(totemSlot));
		}
		connection.send(new ServerboundPlayerActionPacket(ServerboundPlayerActionPacket.Action.SWAP_ITEM_WITH_OFFHAND,
			BlockPos.ZERO, Direction.DOWN));
		if (switchSlot) {
			connection.send(new ServerboundSetCarriedItemPacket(originalSlot));
		}
	}
}
