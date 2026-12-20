package dev.phantom.client.hud;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import dev.phantom.client.gui.Draw;
import dev.phantom.client.gui.Theme;
import dev.phantom.client.module.Modules;

public final class Notifications {
	private Notifications() {
	}

	private static final long DURATION = 1800L;
	private static final List<Entry> ENTRIES = new ArrayList<>();

	private static final class Entry {
		final String title;
		final boolean state;
		final long start = System.currentTimeMillis();
		float slide;

		Entry(String title, boolean state) {
			this.title = title;
			this.state = state;
		}
	}

	public static void push(String module, boolean enabled) {
		if (Modules.NOTIFICATIONS == null || !Modules.NOTIFICATIONS.isEnabled()) {
			return;
		}
		ENTRIES.removeIf(e -> e.title.equals(module));
		ENTRIES.add(new Entry(module, enabled));
		while (ENTRIES.size() > 5) {
			ENTRIES.removeFirst();
		}
	}

	public static void render(GuiGraphicsExtractor g) {
		if (ENTRIES.isEmpty()) {
			return;
		}
		Minecraft mc = Minecraft.getInstance();
		Font font = mc.font;
		int screenW = g.guiWidth();
		int screenH = g.guiHeight();
		long now = System.currentTimeMillis();

		int y = screenH - 30;
		Iterator<Entry> it = ENTRIES.iterator();
		List<Entry> visible = new ArrayList<>();
		while (it.hasNext()) {
			Entry e = it.next();
			if (now - e.start > DURATION + 300) {
				it.remove();
			} else {
				visible.add(e);
			}
		}

		for (int i = visible.size() - 1; i >= 0; i--) {
			Entry e = visible.get(i);
			long age = now - e.start;
			float target = age > DURATION ? 0f : 1f;
			e.slide = Draw.approach(e.slide, target, HudRenderer.frameSeconds(), 14f);

			String status = e.state ? "aktiviert" : "deaktiviert";
			int w = Math.max(116, Math.max(font.width(e.title), font.width(status)) + 36);
			int h = 26;
			int x = screenW - Math.round((w + 4) * e.slide);
			int stateColor = e.state ? Theme.accent() : 0xFFE05555;

			Draw.shadow(g, x, y - h, x + w, y, 4, 0.8f);
			Draw.roundRect(g, x, y - h, x + w, y, 4, Theme.PANEL);
			Draw.icon(g, e.state ? Draw.Icon.CHECK : Draw.Icon.CLOSE, x + 8, y - h + 8, 10, stateColor);
			g.text(font, e.title, x + 25, y - h + 5, Theme.TEXT, true);
			g.text(font, status, x + 25, y - h + 14, Theme.TEXT_DIM, true);

			float progress = Math.clamp(1f - age / (float) DURATION, 0f, 1f);
			g.fill(x + 4, y - 1, x + 4 + Math.round((w - 8) * progress), y, Theme.withAlpha(stateColor, 200));

			y -= h + 4;
		}
	}
}
