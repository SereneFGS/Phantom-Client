package dev.phantom.client.modules.player;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import java.util.function.ToDoubleFunction;

import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.ItemStack;

import dev.phantom.client.blocksearch.JunkList;
import dev.phantom.client.module.Category;
import dev.phantom.client.module.Module;
import dev.phantom.client.setting.BoolSetting;
import dev.phantom.client.setting.NumberSetting;
import dev.phantom.client.util.Gear;

/** Wirft Müll aus dem Inventar. Eigene Items: /muell add <Item> */
public class InventoryCleaner extends Module {
	private record Junk(BoolSetting enabled, Predicate<String> matcher) {
	}

	public final NumberSetting delay = add(new NumberSetting("Pause", "Ticks zwischen zwei Würfen.", 3, 1, 20, 1));
	public final BoolSetting hotbar = add(new BoolSetting("Hotbar auch", "Auch Müll aus der Hotbar werfen.", false));

	public final BoolSetting worseArmor = add(new BoolSetting("Schlechtere Rüstung",
		"Rüstung wegwerfen, wenn du für denselben Platz eine mindestens so gute hast.", false));
	public final BoolSetting worseTools = add(new BoolSetting("Schlechtere Werkzeuge",
		"Waffen und Werkzeuge wegwerfen, wenn du ein mindestens so gutes derselben Art hast.", false));

	private final List<Junk> junk = new ArrayList<>();
	private final BoolSetting custom;
	private int cooldown;

	public InventoryCleaner() {
		super("InventoryCleaner", "Wirft Müll aus dem Inventar. Eigene Items: /muell add <Item>", Category.PLAYER);
		junk("Verrottetes Fleisch", true, p -> p.equals("rotten_flesh"));
		junk("Giftige Kartoffeln", true, p -> p.equals("poisonous_potato"));
		junk("Spinnenaugen", false, p -> p.equals("spider_eye"));
		junk("Samen", false, p -> p.endsWith("_seeds"));
		junk("Erde & Kies", false, p -> p.equals("dirt") || p.equals("gravel") || p.equals("coarse_dirt"));
		junk("Granit, Diorit, Andesit", false, p -> p.equals("granite") || p.equals("diorite") || p.equals("andesite"));
		junk("Tuff & Tiefenschiefer", false, p -> p.equals("tuff") || p.equals("cobbled_deepslate"));
		junk("Netherrack", false, p -> p.equals("netherrack"));
		custom = add(new BoolSetting("Eigene Items", "Items aus /muell add.", true));
	}

	private void junk(String name, boolean on, Predicate<String> matcher) {
		junk.add(new Junk(add(new BoolSetting(name, name + " wegwerfen.", on)), matcher));
	}

	/** Auch für ChestStealer. */
	public boolean isJunk(ItemStack stack) {
		if (stack.isEmpty()) {
			return false;
		}
		var key = BuiltInRegistries.ITEM.getKey(stack.getItem());
		if (custom.isOn() && JunkList.ids().contains(key.toString())) {
			return true;
		}
		String path = key.getPath();
		for (Junk j : junk) {
			if (j.enabled().isOn() && j.matcher().test(path)) {
				return true;
			}
		}
		return false;
	}

	/** Gibt es dasselbe in besser? Umbenannte Items bleiben immer. */
	private boolean isOutclassed(Inventory inv, int index) {
		ItemStack stack = inv.getItem(index);
		if (stack.isEmpty() || stack.has(DataComponents.CUSTOM_NAME)) {
			return false;
		}
		double armor = worseArmor.isOn() ? Gear.armorScore(stack) : 0;
		if (armor > 0) {
			EquipmentSlot slot = mc.player.getEquipmentSlotForItem(stack);
			return Gear.armorScore(mc.player.getItemBySlot(slot)) >= armor || isBeaten(inv, index, armor,
				other -> mc.player.getEquipmentSlotForItem(other) == slot ? Gear.armorScore(other) : 0);
		}
		String type = worseTools.isOn() ? Gear.toolType(stack) : null;
		return type != null && isBeaten(inv, index, Gear.toolScore(stack),
			other -> type.equals(Gear.toolType(other)) ? Gear.toolScore(other) : 0);
	}

	/** Bei gleich guten bleibt das vordere, in der Hotbar also das, was du benutzt. */
	private static boolean isBeaten(Inventory inv, int index, double score, ToDoubleFunction<ItemStack> scoreOf) {
		for (int i = 0; i < 36; i++) {
			double other = i == index || inv.getItem(i).isEmpty() ? 0 : scoreOf.applyAsDouble(inv.getItem(i));
			if (other > score || other == score && i < index) {
				return true;
			}
		}
		return false;
	}

	@Override
	public void onTick() {
		if (!inGame() || mc.screen != null || mc.gameMode == null) {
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
		var inv = mc.player.getInventory();
		int start = hotbar.isOn() ? 0 : 9;
		for (int i = start; i < 36; i++) {
			if (!isJunk(inv.getItem(i)) && !isOutclassed(inv, i)) {
				continue;
			}
			int menuSlot = i < 9 ? 36 + i : i;
			mc.gameMode.handleContainerInput(menu.containerId, menuSlot, 1, ContainerInput.THROW, mc.player);
			cooldown = delay.getInt();
			return;
		}
	}
}
