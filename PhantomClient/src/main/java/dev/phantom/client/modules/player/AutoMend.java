package dev.phantom.client.modules.player;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.projectile.throwableitemprojectile.ThrownExperienceBottle;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;

import dev.phantom.client.module.Category;
import dev.phantom.client.module.Module;
import dev.phantom.client.setting.BoolSetting;
import dev.phantom.client.setting.NumberSetting;
import dev.phantom.client.util.Chat;
import dev.phantom.client.util.Hotbar;

/**
 * Wirft Erfahrungsfläschchen vor deine Füße, bis alles mit Mending repariert ist.
 *
 * Damit nichts verschwendet wird, zählt AutoMend mit: Jeder Erfahrungspunkt repariert 2 Haltbarkeit, ein Fläschchen gibt
 * im Schnitt 7 Punkte. Was schon unterwegs ist (geworfene Fläschchen und Kugeln in der Nähe), wird vom Schaden
 * abgezogen. Nur wenn danach noch etwas fehlt, fliegt das nächste.
 *
 * Mending sucht sich für jede Kugel zufällig ein beschädigtes Teil aus, das man trägt oder in der Hand hält.
 */
public class AutoMend extends Module {
	private static final EquipmentSlot[] WORN = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS,
		EquipmentSlot.FEET};
	private static final int REPAIR_PER_POINT = 2;
	private static final int REPAIR_PER_BOTTLE = 7 * REPAIR_PER_POINT;
	/** Nach so vielen Ticks muss ein Fläschchen auf dem Boden zerplatzt sein. */
	private static final int FLIGHT_TICKS = 12;

	public final NumberSetting delay = add(new NumberSetting("Verzögerung", "Ticks zwischen zwei Würfen.", 2, 1, 20, 1));
	public final NumberSetting rest = add(new NumberSetting("Rest",
		"Aufhören, wenn insgesamt höchstens so viel Haltbarkeit fehlt. Spart das letzte, fast leere Fläschchen.", 4, 0, 50,
		1));
	public final BoolSetting takeOff = add(new BoolSetting("Volle Teile ausziehen",
		"Fertig reparierte Rüstung kurz ins Inventar legen, damit die Erfahrung an die anderen Teile geht. Am Ende, oder wenn dich jemand schlägt, wird sie wieder angezogen.",
		false));

	/** Ausgezogene Teile, die wieder angezogen werden müssen. */
	private final List<EquipmentSlot> removed = new ArrayList<>();
	/** Ticks seit den letzten Würfen, solange sie noch unterwegs sein können. */
	private final List<Integer> thrown = new ArrayList<>();
	private LocalPlayer owner;
	private int wait;
	private int keepOn;
	private boolean threw;

	public AutoMend() {
		super("AutoMend", "Repariert Rüstung und Handitems mit Mending durch Erfahrungsfläschchen.", Category.PLAYER);
	}

	/** Nach einem Neustart nicht von selbst Fläschchen werfen. */
	@Override
	public boolean savesState() {
		return false;
	}

	@Override
	public String getSuffix() {
		return inGame() ? Integer.toString(missing(mc.player)) : null;
	}

	@Override
	protected void onEnable() {
		removed.clear();
		thrown.clear();
		wait = 0;
		keepOn = 0;
		threw = false;
	}

	@Override
	protected void onDisable() {
		if (inGame() && mc.player == owner && mc.gameMode != null && mc.player.containerMenu == mc.player.inventoryMenu) {
			while (putBackOn(mc.player)) {
				// alle Teile auf einmal
			}
		}
		removed.clear();
	}

	/** Für AutoArmor: solange Teile absichtlich ausgezogen sind, nichts anziehen. */
	public boolean holdsArmorOff() {
		return isEnabled() && !removed.isEmpty();
	}

	private static boolean hasMending(ItemStack stack) {
		return stack.isDamageableItem()
			&& stack.getEnchantments().keySet().stream().anyMatch(e -> e.is(Enchantments.MENDING));
	}

	/** Fehlende Haltbarkeit aller Teile, die Mending gerade reparieren würde. */
	private static int missing(LocalPlayer player) {
		int sum = 0;
		for (EquipmentSlot slot : EquipmentSlot.values()) {
			ItemStack stack = player.getItemBySlot(slot);
			if (hasMending(stack)) {
				sum += stack.getDamageValue();
			}
		}
		return sum;
	}

	/** Reparatur, die schon unterwegs ist. */
	private int pending(LocalPlayer player) {
		int bottles = 0;
		int points = 0;
		for (Entity entity : mc.level.entitiesForRendering()) {
			if (entity.distanceToSqr(player) > 8 * 8) {
				continue;
			}
			if (entity instanceof ThrownExperienceBottle) {
				bottles++;
			} else if (entity instanceof ExperienceOrb orb) {
				points += orb.getValue();
			}
		}
		// Frisch geworfene Fläschchen kennt der Client erst, wenn der Server sie meldet
		return Math.max(bottles, thrown.size()) * REPAIR_PER_BOTTLE + points * REPAIR_PER_POINT;
	}

	@Override
	public void onTick() {
		if (!inGame() || mc.gameMode == null || !mc.player.isAlive()) {
			return;
		}
		LocalPlayer player = mc.player;
		if (owner != player) {
			owner = player;
			removed.clear();
			thrown.clear();
		}
		thrown.replaceAll(age -> age + 1);
		thrown.removeIf(age -> age > FLIGHT_TICKS + latencyTicks());
		if (wait > 0) {
			wait--;
		}
		keepOn = player.hurtTime > 0 ? 100 : Math.max(0, keepOn - 1);

		boolean inventoryFree = player.containerMenu == player.inventoryMenu;
		if (keepOn > 0 && inventoryFree && putBackOn(player)) {
			return; // angegriffen: Rüstung zuerst
		}
		int open = missing(player);
		if (open <= rest.getInt()) {
			if (open > 0 && pending(player) > 0 || inventoryFree && putBackOn(player)) {
				return;
			}
			Chat.info(threw ? "AutoMend: alles repariert." : "AutoMend: nichts zu reparieren.");
			setEnabled(false);
			return;
		}
		if (takeOff.isOn() && keepOn == 0 && inventoryFree && mc.screen == null) {
			takeOffRepaired(player);
		}
	}

	private int latencyTicks() {
		PlayerInfo info = mc.getConnection() == null ? null : mc.getConnection().getPlayerInfo(mc.player.getUUID());
		return info == null ? 2 : 2 + Math.min(20, info.getLatency() / 50);
	}

	@Override
	public void onInteract() {
		if (wait > 0 || !inGame() || mc.gameMode == null || mc.player != owner || mc.player.isUsingItem()) {
			return;
		}
		if (missing(mc.player) - pending(mc.player) <= rest.getInt()) {
			return;
		}
		int slot = Hotbar.find(stack -> stack.is(Items.EXPERIENCE_BOTTLE));
		if (slot < 0) {
			int from = Hotbar.findInInventory(stack -> stack.is(Items.EXPERIENCE_BOTTLE));
			if (from < 0) {
				Chat.info("AutoMend: keine Erfahrungsfläschchen mehr.");
				setEnabled(false);
				return;
			}
			if (mc.player.containerMenu == mc.player.inventoryMenu) {
				// In einen leeren Hotbar-Slot holen, sonst in den letzten
				int free = Hotbar.find(ItemStack::isEmpty);
				mc.gameMode.handleContainerInput(mc.player.inventoryMenu.containerId, Hotbar.menuSlot(from),
					free < 0 ? 8 : free, ContainerInput.SWAP, mc.player);
				wait = 2;
			}
			return;
		}
		Hotbar.useFromSlot(slot, 90f);
		thrown.add(0);
		threw = true;
		wait = delay.getInt();
	}

	// ------------------------------------------------------------------ Rüstung aus- und anziehen

	/** Zieht ein fertiges Teil aus, wenn ein anderes noch Erfahrung braucht. */
	private void takeOffRepaired(LocalPlayer player) {
		if (player.getInventory().getFreeSlot() < 0) {
			return;
		}
		for (int i = 0; i < WORN.length; i++) {
			ItemStack stack = player.getItemBySlot(WORN[i]);
			if (hasMending(stack) && !stack.isDamaged() && !removed.contains(WORN[i])) {
				mc.gameMode.handleContainerInput(player.inventoryMenu.containerId, 5 + i, 0, ContainerInput.QUICK_MOVE,
					player);
				removed.add(WORN[i]);
				return;
			}
		}
	}

	/** Zieht ein ausgezogenes Teil wieder an. false = es war keins mehr übrig. */
	private boolean putBackOn(LocalPlayer player) {
		while (!removed.isEmpty()) {
			EquipmentSlot slot = removed.removeLast();
			if (!player.getItemBySlot(slot).isEmpty()) {
				continue;
			}
			Inventory inv = player.getInventory();
			for (int i = 0; i < 36; i++) {
				ItemStack stack = inv.getItem(i);
				if (hasMending(stack) && !stack.isDamaged() && player.getEquipmentSlotForItem(stack) == slot) {
					mc.gameMode.handleContainerInput(player.inventoryMenu.containerId, Hotbar.menuSlot(i), 0,
						ContainerInput.QUICK_MOVE, player);
					return true;
				}
			}
		}
		return false;
	}
}
