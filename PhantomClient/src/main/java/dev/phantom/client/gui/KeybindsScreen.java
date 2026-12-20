package dev.phantom.client.gui;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.lwjgl.glfw.GLFW;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;

import dev.phantom.client.config.Config;
import dev.phantom.client.macros.MacroManager;
import dev.phantom.client.module.Module;
import dev.phantom.client.module.Modules;
import dev.phantom.client.util.KeyConflicts;
import dev.phantom.client.util.KeyNames;
import dev.phantom.client.util.Lang;

/** Alle Tasten des Clients an einem Ort: Module und Makros, mit Warnung bei doppelt belegten Tasten. */
public class KeybindsScreen extends MenuScreen {
	private static final int ROW_H = 20;

	/**
	 * Eine Belegung, module ist null bei einem Makro.
	 * @param warning was sonst noch auf der Taste liegt
	 * @param note Belegungen von Minecraft auf derselben Taste
	 */
	private record Row(Module module, String name, int key, String warning, String note) {
		boolean isSame(Row other) {
			return other != null && module == other.module && (module != null || key == other.key);
		}
	}

	private List<Row> rows = List.of();
	private Row binding;
	private boolean showAll;

	public KeybindsScreen(Screen parent) {
		super("Tasten", parent, 360, 280, ROW_H);
	}

	@Override
	public void added() {
		refresh();
	}

	private void refresh() {
		List<Row> list = new ArrayList<>();
		for (Module m : Modules.all()) {
			if (showAll || m.getKey() >= 0) {
				list.add(row(m, m.getTitle(), m.getKey()));
			}
		}
		for (Map.Entry<Integer, String> macro : MacroManager.all().entrySet()) {
			list.add(row(null, Lang.tr("Makro") + ": " + macro.getValue(), macro.getKey()));
		}
		// Doppelte zuerst, dann belegte, dann nach Namen
		list.sort(Comparator.comparing((Row row) -> row.warning().isEmpty()).thenComparing(row -> row.key() < 0)
			.thenComparing(Row::name, String.CASE_INSENSITIVE_ORDER));
		rows = list;
	}

	private static Row row(Module module, String name, int key) {
		return new Row(module, name, key, String.join(", ", KeyConflicts.of(key, module)), String.join(", ", KeyConflicts.inMinecraft(key)));
	}

	@Override
	protected void drawContent(GuiGraphicsExtractor g, int mx, int my) {
		drawTitle(g, Lang.tr("Tasten"));
		Set<Integer> twice = KeyConflicts.duplicates();
		if (!twice.isEmpty()) {
			String text = twice.size() == 1 ? Lang.tr("1 Taste doppelt belegt") : Lang.tr("%s Tasten doppelt belegt", twice.size());
			g.text(font, text, x2 - PAD - font.width(text), y1 + 11, WARNING, false);
		}
		int top = y1 + HEAD_H;
		int bottom = y2 - FOOT_H;
		if (rows.isEmpty()) {
			drawEmpty(g, top, bottom, Lang.tr("Noch keine Tasten belegt."));
		} else {
			drawList(g, top, bottom, rows.size(), (i, y, hitTop, hitBottom) -> drawRow(g, rows.get(i), y, hitTop, hitBottom, mx, my));
		}
		int x = button(g, x1 + PAD, y2 - 23, "Zurück", false, mx, my, this::onClose);
		x = button(g, x, y2 - 23, showAll ? "Nur belegte" : "Alle Module", false, mx, my, () -> {
			showAll = !showAll;
			scrollToTop();
			refresh();
		});
		if (binding != null) {
			g.text(font, font.plainSubstrByWidth(Lang.tr("Entf = keine Taste, Esc = abbrechen"), x2 - PAD - x), x + 2, y2 - 18, Theme.TEXT_DIM, false);
		}
	}

	private void drawRow(GuiGraphicsExtractor g, Row row, int y, int hitTop, int hitBottom, int mx, int my) {
		int left = x1 + PAD;
		int right = x2 - PAD;
		boolean active = row.isSame(binding);
		boolean conflict = !row.warning().isEmpty();
		Draw.roundRect(g, left, y + 1, right, y + ROW_H - 1, 4, active ? Theme.withAlpha(Theme.accent(), 0x30) : conflict ? 0x22FFC46B : 0x0CFFFFFF);
		int x = right - 14;
		if (row.key() >= 0) {
			iconButton(g, Draw.Icon.CLOSE, x, y + 6, hitTop, hitBottom, row.module() == null ? "Makro löschen" : "Taste entfernen", Theme.TEXT_MUTED, mx, my,
				() -> assign(row, -1));
		}
		String key = active ? Lang.tr("Drücken...") : row.key() < 0 ? Lang.tr("Keine") : KeyNames.display(row.key());
		x -= 8 + font.width(key);
		g.text(font, key, x, y + 6, active ? Theme.accent() : conflict ? WARNING : row.key() < 0 ? Theme.TEXT_MUTED : Theme.TEXT, false);
		// Nach dem Löschen-Knopf eintragen, denn es gilt der erste Treffer
		Hit hit = hit(left, hitTop, right - left, hitBottom - hitTop, () -> binding = row);
		String note = conflict ? Lang.tr("auch: %s", row.warning()) : row.note().isEmpty() ? "" : "Minecraft: " + row.note();
		int nameWidth = Math.min(font.width(row.name()), x - left - 14);
		g.text(font, font.plainSubstrByWidth(row.name(), nameWidth), left + 8, y + 6, Theme.TEXT, false);
		int space = x - left - 8 - nameWidth - 16;
		if (space > 30) {
			g.text(font, font.plainSubstrByWidth(note, space), left + 8 + nameWidth + 8, y + 6, conflict ? WARNING : Theme.TEXT_MUTED, false);
		}
		if (hit.contains(mx, my) && tooltip.isEmpty()) {
			tooltip = conflict ? Lang.tr("Diese Taste löst mehrere Dinge aus: %s", row.warning())
				: row.note().isEmpty() ? Lang.tr("Klicken, dann Taste drücken.") : Lang.tr("Minecraft benutzt diese Taste auch: %s", row.note());
		}
	}

	private void assign(Row row, int key) {
		binding = null;
		if (row.module() != null) {
			row.module().setKey(key);
			Config.save();
		} else {
			MacroManager.move(row.key(), key);
		}
		refresh();
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (binding == null) {
			return super.keyPressed(event);
		}
		int key = event.key();
		if (key == GLFW.GLFW_KEY_ESCAPE) {
			binding = null;
		} else {
			assign(binding, key == GLFW.GLFW_KEY_DELETE || key == GLFW.GLFW_KEY_BACKSPACE ? -1 : key);
		}
		return true;
	}
}
