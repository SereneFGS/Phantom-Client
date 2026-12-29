package dev.vanta.client.gui;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

import org.lwjgl.glfw.GLFW;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;

import dev.vanta.client.VantaClient;
import dev.vanta.client.module.Module;
import dev.vanta.client.module.Modules;
import dev.vanta.client.packs.IrisShaders;
import dev.vanta.client.packs.ModFiles;
import dev.vanta.client.packs.XaeroMinimap;
import dev.vanta.client.util.Lang;

/**
 * Mods ein- und ausschalten. Installierte Mods wechseln erst beim nächsten Start (siehe {@link ModFiles}), im Tab
 * "Sofort" steht alles, was ohne Neustart geht: Shader, Minimap und die eigenen Module.
 */
public class ModsScreen extends MenuScreen {
	private static final int ROW_H = 28;

	private enum Filter {
		ALL("Alle"), ON("Aktiv"), OFF("Inaktiv");

		final String label;

		Filter(String label) {
			this.label = label;
		}
	}

	/** @param note Zusatz in Warnfarbe, "" = keiner */
	private record Row(String title, String info, String note, boolean on, boolean usable, Runnable toggle) {
	}

	private final ModFiles files = new ModFiles();
	private List<Row> rows = List.of();
	private boolean instant;
	private Filter filter = Filter.ALL;
	private String search = "";
	private String message = "";
	/** Mod, der von anderen gebraucht wird. Ein zweiter Klick schaltet sie mit aus. */
	private String confirming;

	public ModsScreen(Screen parent) {
		super("Mods", parent, 420, 300, ROW_H);
	}

	@Override
	public void added() {
		files.load();
		refresh();
	}

	// ---------------------------------------------------------------- Zeilen

	private void refresh() {
		List<Row> all = new ArrayList<>();
		if (instant) {
			addInstant(all);
		} else {
			for (ModFiles.Mod mod : files.mods()) {
				boolean on = files.isWanted(mod);
				all.add(new Row(mod.name(), mod.isFixed() ? Lang.tr("Wird immer gebraucht") : mod.version(),
					on == mod.active() ? "" : Lang.tr("Wird nach Neustart aktiv"), on, !mod.isFixed(), () -> toggle(mod)));
			}
		}
		String query = search.trim().toLowerCase(Locale.ROOT);
		rows = all.stream().filter(row -> filter == Filter.ALL || row.on() == (filter == Filter.ON))
			.filter(row -> query.isEmpty() || row.title().toLowerCase(Locale.ROOT).contains(query)).toList();
	}

	private void addInstant(List<Row> all) {
		if (IrisShaders.isLoaded()) {
			String shader = IrisShaders.chosen();
			all.add(new Row(Lang.tr("Shader"), shader.isEmpty() ? Lang.tr("Kein Shader Pack gewählt, siehe Packs") : shader, "",
				!IrisShaders.active().isEmpty(), !shader.isEmpty(), this::toggleShader));
		}
		Boolean minimap = XaeroMinimap.isLoaded() ? XaeroMinimap.isShown() : null;
		if (minimap != null) {
			all.add(new Row(Lang.tr("Minimap"), "Xaero's Minimap", "", minimap, minecraft.player != null, () -> {
				if (!XaeroMinimap.toggle()) {
					message = Lang.tr("Das hat nicht geklappt, Details stehen im Log.");
				}
			}));
		}
		for (Module module : Modules.all()) {
			if (module != Modules.CLICK_GUI) {
				all.add(new Row(module.getTitle(), module.getDescription(), "", module.isEnabled(), true, module::toggle));
			}
		}
	}

	private void toggleShader() {
		if (!IrisShaders.activate(IrisShaders.active().isEmpty() ? IrisShaders.chosen() : "")) {
			message = Lang.tr("Iris konnte den Shader nicht laden, siehe Log.");
		}
	}

	private void toggle(ModFiles.Mod mod) {
		boolean on = !files.isWanted(mod);
		boolean sure = mod.id().equals(confirming);
		confirming = null;
		List<ModFiles.Mod> others = on ? files.requirements(mod) : files.dependents(mod);
		String names = others.stream().map(ModFiles.Mod::name).collect(Collectors.joining(", "));
		if (!on && !others.isEmpty() && !sure) {
			confirming = mod.id();
			message = Lang.tr("Wird gebraucht von: %s. Noch einmal klicken schaltet sie mit aus.", names);
			return;
		}
		List<ModFiles.Mod> changed = new ArrayList<>(others);
		changed.add(mod);
		if (mark(changed, on) && on && !others.isEmpty()) {
			message = Lang.tr("Dazu eingeschaltet, weil gebraucht: %s.", names);
		}
	}

	private boolean mark(List<ModFiles.Mod> mods, boolean on) {
		try {
			files.setWanted(mods, on);
			return true;
		} catch (IOException e) {
			VantaClient.LOGGER.warn("Mod-Änderungen ließen sich nicht speichern", e);
			message = Lang.tr("Das hat nicht geklappt, Details stehen im Log.");
			return false;
		}
	}

	private void all(boolean on) {
		confirming = null;
		message = "";
		mark(files.mods(), on);
		refresh();
	}

	private void restart() {
		if (ModFiles.startLauncher()) {
			minecraft.stop(); // speichert Welt und Einstellungen wie beim normalen Beenden
		} else {
			message = Lang.tr("Launcher nicht gefunden. Beende das Spiel und starte es über den Vanta Launcher.");
		}
	}

	// ---------------------------------------------------------------- Zeichnen

	@Override
	protected void drawContent(GuiGraphicsExtractor g, int mx, int my) {
		int x = tab(g, x1 + PAD, "Installierte Mods", !instant, mx, my, () -> show(false));
		tab(g, x, "Sofort", instant, mx, my, () -> show(true));

		int top = y1 + HEAD_H;
		int right = x2 - PAD;
		for (int i = Filter.values().length - 1; i >= 0; i--) {
			Filter f = Filter.values()[i];
			String label = Lang.tr(f.label);
			int w = font.width(label);
			right -= w;
			Hit hit = hit(right - 4, top, w + 8, 17, () -> {
				filter = f;
				scrollToTop();
				refresh();
			});
			g.text(font, label, right, top + 5,
				f == filter ? Theme.accent() : hit.contains(mx, my) ? Theme.TEXT_DIM : Theme.TEXT_MUTED, false);
			right -= 10;
		}
		Draw.roundRect(g, x1 + PAD, top, right, top + 17, 5, Theme.TRACK);
		Draw.icon(g, Draw.Icon.SEARCH, x1 + PAD + 5, top + 5, 8, Theme.TEXT_MUTED);
		boolean caret = System.currentTimeMillis() / 500 % 2 == 0;
		g.text(font, search.isEmpty() && !caret ? Lang.tr("Tippen zum Suchen") : search + (caret ? "_" : ""), x1 + PAD + 18, top + 5,
			search.isEmpty() ? Theme.TEXT_MUTED : Theme.TEXT, false);

		int bottom = y2 - FOOT_H - 14;
		if (rows.isEmpty()) {
			drawEmpty(g, top + 22, bottom, Lang.tr("Nichts gefunden."));
		} else {
			drawList(g, top + 22, bottom, rows.size(), (i, y, hitTop, hitBottom) -> drawRow(g, rows.get(i), y, hitTop, hitBottom, mx, my));
		}

		boolean waiting = files.hasChanges();
		String note = !message.isEmpty() ? message : waiting ? Lang.tr("Änderungen werden nach dem Neustart aktiv.") : "";
		String shown = font.plainSubstrByWidth(note, x2 - x1 - 2 * PAD);
		g.text(font, shown, x1 + PAD, y2 - 36, message.isEmpty() ? Theme.TEXT_DIM : WARNING, false);
		if (shown.length() < note.length() && my >= y2 - 38 && my < y2 - 26 && mx >= x1 && mx < x2) {
			tooltip = note;
		}
		x = button(g, x1 + PAD, y2 - 23, "Zurück", false, mx, my, this::onClose);
		if (!instant) {
			x = button(g, x, y2 - 23, "Alle an", false, mx, my, () -> all(true));
			x = button(g, x, y2 - 23, "Alle aus", false, mx, my, () -> all(false));
		}
		if (waiting) {
			button(g, x, y2 - 23, "Jetzt neu starten", true, mx, my, this::restart);
		}
	}

	private int tab(GuiGraphicsExtractor g, int x, String label, boolean active, int mx, int my, Runnable action) {
		String text = Lang.tr(label);
		int w = font.width(text);
		Hit hit = hit(x, y1 + 6, w, 18, action);
		g.text(font, text, x, y1 + 10, active ? Theme.TEXT : hit.contains(mx, my) ? Theme.TEXT_DIM : Theme.TEXT_MUTED, false);
		if (active) {
			g.fill(x, y1 + 21, x + w, y1 + 22, Theme.accent());
		}
		return x + w + 16;
	}

	private void show(boolean instantTab) {
		instant = instantTab;
		confirming = null;
		message = "";
		scrollToTop();
		refresh();
	}

	private void drawRow(GuiGraphicsExtractor g, Row row, int y, int hitTop, int hitBottom, int mx, int my) {
		int left = x1 + PAD;
		int right = x2 - PAD;
		Hit hit = hit(left, hitTop, right - left, hitBottom - hitTop, () -> {
			if (row.usable()) {
				message = "";
				row.toggle().run();
				refresh();
			}
		});
		Draw.roundRect(g, left, y + 1, right, y + ROW_H - 1, 5, row.on() ? Theme.withAlpha(Theme.accent(), 0x24) : 0x0CFFFFFF);
		right -= 6;
		if (row.usable()) {
			if (row.on()) {
				Draw.gradient(g, right - 20, y + 9, right, y + 19, 5, Theme.accentSecondary(0f), Theme.accent());
			} else {
				Draw.roundRect(g, right - 20, y + 9, right, y + 19, 5, Theme.TRACK);
			}
			int knob = row.on() ? right - 9 : right - 19;
			Draw.roundRect(g, knob, y + 10, knob + 8, y + 18, 4, row.on() ? Theme.textOn(Theme.accent()) : Theme.TEXT_DIM);
			right -= 26;
		}
		if (!row.note().isEmpty()) {
			right -= font.width(row.note()) + 4;
			g.text(font, row.note(), right, y + 10, WARNING, false);
		}
		int w = right - left - 14;
		g.text(font, font.plainSubstrByWidth(row.title(), w), left + 8, y + 5, row.on() ? Theme.TEXT : Theme.TEXT_DIM, false);
		String info = font.plainSubstrByWidth(row.info(), w);
		g.text(font, info, left + 8, y + 15, Theme.TEXT_MUTED, false);
		if (info.length() < row.info().length() && hit.contains(mx, my)) {
			tooltip = row.info();
		}
	}

	// ---------------------------------------------------------------- Tastatur

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (event.key() == GLFW.GLFW_KEY_BACKSPACE && !search.isEmpty()) {
			search = search.substring(0, search.offsetByCodePoints(search.length(), -1));
			refresh();
			return true;
		}
		return super.keyPressed(event);
	}

	@Override
	public boolean charTyped(CharacterEvent event) {
		String s = event.codepointAsString();
		if (s != null && !s.isEmpty() && s.charAt(0) >= 32 && search.length() < 40) {
			search += s;
			scrollToTop();
			refresh();
		}
		return true;
	}
}
