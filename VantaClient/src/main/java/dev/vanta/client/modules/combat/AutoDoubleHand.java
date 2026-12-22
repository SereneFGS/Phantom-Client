package dev.vanta.client.modules.combat;

import java.util.concurrent.ThreadLocalRandom;

import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.boss.enderdragon.EndCrystal;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Items;

import dev.vanta.client.module.Category;
import dev.vanta.client.module.Module;
import dev.vanta.client.module.Modules;
import dev.vanta.client.setting.BoolSetting;
import dev.vanta.client.setting.NumberSetting;
import dev.vanta.client.util.InventoryMoves;
import dev.vanta.client.util.PopTracker;

/**
 * Nimmt bei Gefahr ein Totem in die Haupthand, sodass du in beiden Händen eins hast ("Double Hand").
 *
 * Gewechselt wird nur der gewählte Hotbar-Slot. Liegt kein Totem in der Hotbar, kommt eins mit einem Tausch-Klick aus
 * dem Inventar in den bevorzugten Slot (wie bei AutoTotem, ohne das Inventar zu öffnen).
 *
 * Zusammenspiel mit AutoTotem: AutoTotem lässt das Totem im Slot von AutoDoubleHand liegen ({@link #reservedSlot()}),
 * und AutoDoubleHand holt nichts aus dem Inventar, solange AutoTotem gerade selbst ein Totem verschiebt.
 */
public class AutoDoubleHand extends Module {
	public final BoolSetting lowHealth = add(new BoolSetting("Wenig Herzen",
		"Wechseln, wenn du unter der Herz-Grenze bist.", true));
	public final NumberSetting hearts = add(new NumberSetting("Herz-Grenze",
		"Unter so vielen Herzen wird gewechselt (Absorption zählt mit).", 4, 0.5, 10, 0.5).suffix(" Herzen"));
	public final BoolSetting afterPop = add(new BoolSetting("Nach Totem-Pop",
		"Direkt wechseln, nachdem eins deiner Totems verbraucht wurde.", true));
	public final BoolSetting nearDanger = add(new BoolSetting("Gefahr in der Nähe",
		"Wechseln, wenn ein Gegner oder End-Kristall in der Nähe ist.", false));
	public final NumberSetting dangerRange = add(new NumberSetting("Gefahr-Reichweite",
		"So nah müssen Gegner oder Kristalle sein.", 6, 2, 12, 0.5).suffix("m")).visibleWhen(nearDanger::isOn);
	public final NumberSetting slot = add(new NumberSetting("Bevorzugter Slot",
		"In diesen Hotbar-Slot kommt ein Totem aus dem Inventar.", 9, 1, 9, 1));
	public final NumberSetting delay = add(new NumberSetting("Verzögerung",
		"So viele Ticks warten, bevor gewechselt wird (20 = 1 Sekunde).", 0, 0, 10, 1));
	public final NumberSetting delayRandom = add(new NumberSetting("Zufall",
		"Bis zu so viele Ticks kommen jedes Mal zufällig dazu.", 1, 0, 5, 1));
	public final BoolSetting switchBack = add(new BoolSetting("Zurückwechseln",
		"Wieder den alten Slot nehmen, wenn die Gefahr vorbei ist und die Herzen über der Grenze sind.", true));
	public final BoolSetting fromInventory = add(new BoolSetting("Aus dem Inventar",
		"Liegt kein Totem in der Hotbar, eins aus dem Inventar holen.", true));

	/** So lange (Ticks) gilt ein Totem-Pop als Auslöser. */
	private static final int POP_TICKS = 40;

	private int wait = -1;
	private int previousSlot = -1;
	/** Slot, in dem das Totem für die Haupthand liegt, -1 = keiner. */
	private int reserved = -1;
	private int lastPops;
	private int popTicks;
	private int pause;

	public AutoDoubleHand() {
		super("AutoDoubleHand", "Nimmt bei Gefahr ein Totem in die Haupthand, sodass du in beiden Händen eins hast.",
			Category.COMBAT);
	}

	@Override
	protected void onDisable() {
		wait = -1;
		previousSlot = -1;
		reserved = -1;
	}

	/** Für AutoTotem: Hotbar-Slot, den AutoDoubleHand gerade für die Haupthand nutzt, sonst -1. */
	public static int reservedSlot() {
		AutoDoubleHand m = Modules.AUTO_DOUBLE_HAND;
		return m != null && m.isEnabled() ? m.reserved : -1;
	}

	@Override
	public void onTick() {
		LocalPlayer player = mc.player;
		if (!inGame() || !player.isAlive() || player.isSpectator()) {
			wait = -1;
			reserved = -1;
			return;
		}
		int pops = PopTracker.ownPops();
		if (pops > lastPops) {
			popTicks = POP_TICKS;
		} else if (popTicks > 0) {
			popTicks--;
		}
		lastPops = pops;
		if (pause > 0) {
			pause--;
		}

		Inventory inv = player.getInventory();
		boolean holding = player.getMainHandItem().is(Items.TOTEM_OF_UNDYING);
		reserved = holding ? inv.getSelectedSlot() : -1;

		if (!danger(player)) {
			wait = -1;
			if (holding && switchBack.isOn() && previousSlot >= 0 && previousSlot != inv.getSelectedSlot()
				&& mc.screen == null) {
				inv.setSelectedSlot(previousSlot);
				reserved = -1;
			}
			previousSlot = -1;
			return;
		}
		if (holding || mc.screen != null && !(mc.screen instanceof ChatScreen)) {
			return;
		}
		if (wait < 0) {
			int extra = delayRandom.getInt();
			wait = delay.getInt() + (extra > 0 ? ThreadLocalRandom.current().nextInt(extra + 1) : 0);
		}
		if (wait > 0) {
			wait--;
			return;
		}

		int target = hotbarTotem(inv);
		if (target < 0 && fromInventory.isOn() && pause == 0 && !autoTotemBusy()) {
			int source = -1;
			for (int i = 9; i < 36; i++) {
				if (inv.getItem(i).is(Items.TOTEM_OF_UNDYING)) {
					source = i;
					break;
				}
			}
			int preferred = slot.getInt() - 1;
			if (source >= 0 && InventoryMoves.toHotbarSlot(source, preferred)) {
				target = preferred;
				pause = 2; // falls der Server den Klick ablehnt, nicht sofort noch einmal
			}
		}
		if (target < 0) {
			return;
		}
		if (previousSlot < 0) {
			previousSlot = inv.getSelectedSlot();
		}
		inv.setSelectedSlot(target);
		reserved = target;
		wait = -1;
	}

	/** Totem in der Hotbar, der bevorzugte Slot zuerst. */
	private int hotbarTotem(Inventory inv) {
		int preferred = slot.getInt() - 1;
		if (inv.getItem(preferred).is(Items.TOTEM_OF_UNDYING)) {
			return preferred;
		}
		for (int i = 0; i < 9; i++) {
			if (inv.getItem(i).is(Items.TOTEM_OF_UNDYING)) {
				return i;
			}
		}
		return -1;
	}

	/** Holt AutoTotem gerade selbst ein Totem? Dann nicht dasselbe anfassen. */
	private static boolean autoTotemBusy() {
		AutoTotem totem = Modules.AUTO_TOTEM;
		return totem != null && totem.isEnabled() && totem.isBusy();
	}

	private boolean danger(LocalPlayer player) {
		if (lowHealth.isOn() && player.getHealth() + player.getAbsorptionAmount() < hearts.get() * 2) {
			return true;
		}
		if (afterPop.isOn() && popTicks > 0) {
			return true;
		}
		if (!nearDanger.isOn()) {
			return false;
		}
		double max = dangerRange.get() * dangerRange.get();
		for (Entity e : mc.level.entitiesForRendering()) {
			if (e.distanceToSqr(player) > max) {
				continue;
			}
			if (e instanceof EndCrystal || e instanceof Player other && other != player && other.isAlive()
				&& !other.isSpectator() && !AntiBot.isBot(other)) {
				return true;
			}
		}
		return false;
	}
}
