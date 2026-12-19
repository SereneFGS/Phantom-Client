package dev.tryhide.client.modules.hud;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import dev.tryhide.client.gui.Theme;
import dev.tryhide.client.module.Category;
import dev.tryhide.client.module.Module;
import dev.tryhide.client.module.Modules;
import dev.tryhide.client.setting.BoolSetting;
import dev.tryhide.client.setting.ModeSetting;
import dev.tryhide.client.setting.NumberSetting;

/**
 * Liste der aktiven Module am rechten Bildschirmrand, sortiert nach Breite.
 */
public class ArrayListHud extends Module {
	public final ModeSetting colorMode = add(
		new ModeSetting("Farbe", "Farbe der Einträge.", "Welle", "Welle", "Akzent", "Weiß"));
	public final BoolSetting suffix = add(new BoolSetting("Zusatzinfo", "Zeigt z. B. den Modus hinter dem Namen.", true));
	public final BoolSetting sideBar = add(new BoolSetting("Seitenleiste", "Farbiger Balken rechts.", true));
	public final NumberSetting background = add(
		new NumberSetting("Hintergrund", "Deckkraft des Hintergrunds.", 140, 0, 255, 5));
	public final NumberSetting offsetY = add(new NumberSetting("Abstand oben", "Abstand vom oberen Rand.", 2, 0, 100, 1));

	private final Map<Module, Float> anim = new HashMap<>();

	public ArrayListHud() {
		super("ArrayList", "Zeigt alle aktiven Module am rechten Rand.", Category.HUD);
		setEnabledSilently(true);
	}

	private String label(Module m) {
		String s = m.getName();
		if (suffix.isOn()) {
			String extra = m.getSuffix();
			if (extra != null && !extra.isEmpty()) {
				s += " §7" + extra;
			}
		}
		return s;
	}

	@Override
	public void onRender2D(GuiGraphicsExtractor g, float partialTicks) {
		if (!inGame()) {
			return;
		}
		Font font = mc.font;
		int screenW = g.guiWidth();

		for (Module m : Modules.all()) {
			if (!m.showsInArrayList()) {
				continue;
			}
			float current = anim.getOrDefault(m, 0f);
			float target = m.isEnabled() ? 1f : 0f;
			current += (target - current) * 0.2f;
			if (Math.abs(target - current) < 0.01f) {
				current = target;
			}
			anim.put(m, current);
		}

		List<Module> shown = new ArrayList<>();
		for (Map.Entry<Module, Float> e : anim.entrySet()) {
			if (e.getValue() > 0.01f) {
				shown.add(e.getKey());
			}
		}
		shown.sort(Comparator.comparingInt((Module m) -> font.width(label(m))).reversed()
			.thenComparing(Module::getName));

		int rowH = 11;
		float y = offsetY.getInt();
		int bgAlpha = background.getInt();
		int index = 0;
		for (Module m : shown) {
			float a = anim.get(m);
			String text = label(m);
			int textW = font.width(text);
			int w = textW + 6 + (sideBar.isOn() ? 2 : 0);
			int x = screenW - Math.round(w * a);
			int yi = Math.round(y);

			int color = switch (colorMode.get()) {
				case "Akzent" -> Theme.accent(index * 0.03f);
				case "Weiß" -> 0xFFFFFFFF;
				default -> Theme.wave(index * 0.07f);
			};

			if (bgAlpha > 0) {
				g.fill(x, yi, screenW, yi + rowH, (bgAlpha << 24) | 0x0C0C10);
			}
			if (sideBar.isOn()) {
				g.fill(screenW - 2, yi, screenW, yi + rowH, color);
			}
			g.text(font, text, x + 3, yi + 2, color, true);

			y += rowH * a;
			index++;
		}
	}
}
