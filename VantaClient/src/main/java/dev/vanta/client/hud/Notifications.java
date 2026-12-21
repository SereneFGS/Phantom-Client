package dev.vanta.client.hud;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import dev.vanta.client.gui.ClientFont;
import dev.vanta.client.gui.Draw;
import dev.vanta.client.gui.Theme;
import dev.vanta.client.module.Modules;
import dev.vanta.client.modules.client.CleanHud;
import dev.vanta.client.util.Lang;

public final class Notifications {
	private Notifications() {
	}

	private static final long DURATION = 1800L;
	private static final List<Entry> ENTRIES = new ArrayList<>();

	private enum Kind {
		ON, OFF, ERROR, INFO
	}

	private static final class Entry {
		final String title;
		final String text;
		final Kind kind;
		final long duration;
		final long start = System.currentTimeMillis();
		float slide;

		Entry(String title, String text, Kind kind, long duration) {
			this.title = title;
			this.text = text;
			this.kind = kind;
			this.duration = duration;
		}
	}

	public static void push(String module, boolean enabled) {
		if (togglesMuted) {
			return;
		}
		if (Modules.NOTIFICATIONS == null || !Modules.NOTIFICATIONS.isEnabled()) {
			return;
		}
		add(new Entry(module, Lang.tr(enabled ? "aktiviert" : "deaktiviert"), enabled ? Kind.ON : Kind.OFF, DURATION));
	}

	private static boolean togglesMuted;

	/** Führt action aus, ohne jedes umgeschaltete Modul zu melden (z. B. beim Laden eines Profils). */
	public static void withoutToggles(Runnable action) {
		togglesMuted = true;
		try {
			action.run();
		} finally {
			togglesMuted = false;
		}
	}

	/** Fehler eines Moduls. Kommt auch, wenn die Meldungen für an und aus abgeschaltet sind. */
	public static void error(String title, String text) {
		Minecraft.getInstance().execute(() -> add(new Entry(title, text, Kind.ERROR, 6000L)));
	}

	public static void info(String title, String text) {
		Minecraft.getInstance().execute(() -> add(new Entry(title, text, Kind.INFO, 4000L)));
	}

	private static void add(Entry entry) {
		if (CleanHud.active()) {
			return;
		}
		ENTRIES.removeIf(e -> e.title.equals(entry.title));
		ENTRIES.add(entry);
		while (ENTRIES.size() > 5) {
			ENTRIES.removeFirst();
		}
	}

	public static void render(GuiGraphicsExtractor g) {
		if (CleanHud.active()) {
			ENTRIES.clear();
		}
		if (ENTRIES.isEmpty()) {
			return;
		}
		Minecraft mc = Minecraft.getInstance();
		Font font = ClientFont.get();
		int screenW = g.guiWidth();
		int screenH = g.guiHeight();
		long now = System.currentTimeMillis();

		int y = screenH - 30;
		ENTRIES.removeIf(e -> now - e.start > e.duration + 300);
		for (int i = ENTRIES.size() - 1; i >= 0; i--) {
			Entry e = ENTRIES.get(i);
			long age = now - e.start;
			float target = age > e.duration ? 0f : 1f;
			e.slide = Draw.approach(e.slide, target, HudRenderer.frameSeconds(), 14f);

			int w = Math.max(116, Math.max(font.width(e.title), font.width(e.text)) + 36);
			int h = 26;
			int x = screenW - Math.round((w + 4) * e.slide);
			boolean good = e.kind == Kind.ON || e.kind == Kind.INFO;
			int stateColor = good ? Theme.accent() : 0xFFE05555;

			Draw.card(g, x, y - h, x + w, y, 6, Theme.PANEL, 1f);
			Draw.icon(g, good ? Draw.Icon.CHECK : Draw.Icon.CLOSE, x + 8, y - h + 8, 10, stateColor);
			g.text(font, e.title, x + 25, y - h + 5, Theme.TEXT, true);
			g.text(font, e.text, x + 25, y - h + 14, Theme.TEXT_DIM, true);

			float progress = Math.clamp(1f - age / (float) e.duration, 0f, 1f);
			g.fill(x + 6, y - 1, x + 6 + Math.round((w - 12) * progress), y, Theme.withAlpha(stateColor, 200));

			y -= h + 4;
		}
	}
}
