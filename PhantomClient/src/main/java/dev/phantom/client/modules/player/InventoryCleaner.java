package dev.phantom.client.modules.player;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.ItemStack;

import dev.phantom.client.blocksearch.JunkList;
import dev.phantom.client.module.Category;
import dev.phantom.client.module.Module;
import dev.phantom.client.setting.BoolSetting;
import dev.phantom.client.setting.NumberSetting;

/** Wirft Müll aus dem Inventar. Eigene Items: /muell add <Item> */
public class InventoryCleaner extends Module {
	private record Junk(BoolSetting enabled, Predicate<String> matcher) {
	}

	public final NumberSetting delay = add(new NumberSetting("Pause", "Ticks zwischen zwei Würfen.", 3, 1, 20, 1));
	public final BoolSetting hotbar = add(new BoolSetting("Hotbar auch", "Auch Müll aus der Hotbar werfen.", false));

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

	private boolean isJunk(ItemStack stack) {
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
			if (!isJunk(inv.getItem(i))) {
				continue;
			}
			int menuSlot = i < 9 ? 36 + i : i;
			mc.gameMode.handleContainerInput(menu.containerId, menuSlot, 1, ContainerInput.THROW, mc.player);
			cooldown = delay.getInt();
			return;
		}
	}
}
