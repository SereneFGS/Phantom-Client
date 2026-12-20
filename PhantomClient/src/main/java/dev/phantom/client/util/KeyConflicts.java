package dev.phantom.client.util;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import com.mojang.blaze3d.platform.InputConstants;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.language.I18n;

import dev.phantom.client.macros.MacroManager;
import dev.phantom.client.module.Module;
import dev.phantom.client.module.Modules;

/** Findet Tasten, auf denen mehr als eine Sache liegt. */
public final class KeyConflicts {
	private KeyConflicts() {
	}

	/**
	 * Was liegt noch auf dieser Taste?
	 * @param self das Modul, um das es geht, oder null für ein Makro
	 */
	public static List<String> of(int key, Module self) {
		List<String> names = new ArrayList<>();
		if (key < 0) {
			return names;
		}
		for (Module m : Modules.all()) {
			if (m != self && m.getKey() == key) {
				names.add(m.getTitle());
			}
		}
		if (self != null && MacroManager.all().containsKey(key)) {
			names.add(Lang.tr("Makro") + " \"" + MacroManager.all().get(key) + "\"");
		}
		return names;
	}

	/** Belegungen von Minecraft und anderen Mods auf dieser Taste. */
	public static List<String> inMinecraft(int key) {
		List<String> names = new ArrayList<>();
		if (key < 0) {
			return names;
		}
		String wanted = InputConstants.Type.KEYSYM.getOrCreate(key).getName();
		for (KeyMapping mapping : Minecraft.getInstance().options.keyMappings) {
			// Die Debug-Tasten wirken nur zusammen mit F3
			if (mapping.saveString().equals(wanted) && !mapping.getName().startsWith("key.debug")) {
				names.add(I18n.get(mapping.getName()));
			}
		}
		return names;
	}

	/** Alle Tasten, auf denen mehr als ein Modul oder Makro liegt. */
	public static Set<Integer> duplicates() {
		Set<Integer> seen = new HashSet<>(MacroManager.all().keySet());
		Set<Integer> twice = new HashSet<>();
		for (Module m : Modules.all()) {
			if (m.getKey() >= 0 && !seen.add(m.getKey())) {
				twice.add(m.getKey());
			}
		}
		return twice;
	}
}
