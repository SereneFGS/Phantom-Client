package dev.vanta.client.modules.combat;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import dev.vanta.client.module.Category;
import dev.vanta.client.module.Module;
import dev.vanta.client.setting.BoolSetting;
import dev.vanta.client.setting.ModeSetting;
import dev.vanta.client.setting.NumberSetting;
import dev.vanta.client.util.Chat;
import dev.vanta.client.util.Hotbar;
import dev.vanta.client.util.InventoryMoves;

/**
 * Hält automatisch ein Totem in der Nebenhand.
 *
 * Das Totem wird mit einem einzigen Tausch-Klick im Spieler-Inventar (Menü 0) in die Nebenhand gelegt, siehe
 * {@link InventoryMoves}. Dafür muss nichts offen sein und es geht auch nichts auf: Man läuft, kämpft und fällt weiter.
 */
public class AutoTotem extends Module {
	/** So viele Ticks Pause nach einem Tausch, falls der Server ihn ablehnt. */
	private static final int PAUSE_TICKS = 2;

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
		"Totems auch aus dem restlichen Inventar holen, nicht nur aus der Hotbar.", true));
	public final BoolSetting hotbarFirst = add(new BoolSetting("Hotbar bevorzugen",
		"Zuerst Totems aus der Hotbar nehmen. Aus = die in der Hotbar werden geschont.", true))
		.visibleWhen(fromInventory::isOn);
	public final BoolSetting hint = add(new BoolSetting("Hinweis",
		"Chat-Hinweis, wenn Totems nur noch im Inventar und nicht in der Hotbar liegen.", true))
		.visibleWhen(() -> !fromInventory.isOn());

	private int delayCounter;
	private int pause;
	private boolean hintShown;

	public AutoTotem() {
		super("AutoTotem", "Legt automatisch Totems in die Nebenhand, aus der Hotbar oder dem Inventar.",
			Category.COMBAT);
	}

	@Override
	protected void onEnable() {
		delayCounter = 0;
		pause = 0;
		hintShown = false;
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
		return offhand.is(Items.TOTEM_OF_UNDYING) || !(keepOffhand.isOn() && !offhand.isEmpty())
			&& (Hotbar.find(AutoTotem::isTotem) >= 0
				|| fromInventory.isOn() && Hotbar.findInInventory(AutoTotem::isTotem) >= 0);
	}

	@Override
	public void onTick() {
		if (!inGame() || !mc.player.isAlive() || mc.player.isSpectator()) {
			pause = 0;
			return;
		}

		ItemStack offhand = mc.player.getOffhandItem();
		if (offhand.is(Items.TOTEM_OF_UNDYING)) {
			delayCounter = 0;
			pause = 0;
			hintShown = false;
			return;
		}

		if (pause > 0) {
			pause--;
			return;
		}

		if (!isWantedNow() || keepOffhand.isOn() && !offhand.isEmpty()) {
			delayCounter = 0;
			return;
		}

		// Solange eine Kiste offen ist, nimmt der Server keine Klicks im eigenen Inventar an
		if (!InventoryMoves.isPossible()) {
			return;
		}

		int slot = fromInventory.isOn() ? InventoryMoves.find(AutoTotem::isTotem, hotbarFirst.isOn())
			: Hotbar.find(AutoTotem::isTotem);
		if (slot < 0) {
			delayCounter = 0;
			if (hint.isOn() && !hintShown && !fromInventory.isOn() && Hotbar.findInInventory(AutoTotem::isTotem) >= 0) {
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

		InventoryMoves.swapWithOffhand(slot);
		delayCounter = 0;
		pause = PAUSE_TICKS;
	}

	/** Für AutoDoubleHand: Verschiebt AutoTotem gerade ein Totem oder gleich eins? */
	public boolean isBusy() {
		if (!isEnabled() || !inGame()) {
			return false;
		}
		if (pause > 0) {
			return true;
		}
		return !mc.player.getOffhandItem().is(Items.TOTEM_OF_UNDYING) && wantsTotem();
	}

	/** Totem, das nicht gerade AutoDoubleHand in der Haupthand hält (das schützt dort schon). */
	private static boolean isTotem(ItemStack stack) {
		if (!stack.is(Items.TOTEM_OF_UNDYING)) {
			return false;
		}
		int reserved = AutoDoubleHand.reservedSlot();
		return reserved < 0 || stack != mc.player.getInventory().getItem(reserved);
	}
}
