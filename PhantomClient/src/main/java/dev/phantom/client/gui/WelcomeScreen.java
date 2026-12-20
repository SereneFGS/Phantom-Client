package dev.phantom.client.gui;

import java.util.List;

import org.lwjgl.glfw.GLFW;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

import dev.phantom.client.config.Config;
import dev.phantom.client.module.Modules;
import dev.phantom.client.util.KeyNames;
import dev.phantom.client.util.Lang;

/** Kurze Einführung beim ersten Start, später über das Fragezeichen im ClickGUI. */
public class WelcomeScreen extends MenuScreen {
	private record Point(Draw.Icon icon, String title, String text) {
	}

	private record Page(String title, List<Point> points) {
	}

	private static final List<Page> PAGES = List.of(
		new Page("Willkommen bei Phantom Client", List.of(
			new Point(Draw.Icon.CLIENT, "Menü öffnen", "Drücke %s, sobald du im Spiel bist. Dort findest du alle Module."),
			new Point(Draw.Icon.SEARCH, "Suchen", "Tippe im Menü einfach los, dann siehst du nur noch passende Module."))),
		new Page("So bedienst du das Menü", List.of(
			new Point(Draw.Icon.CHECK, "Linksklick", "Schaltet ein Modul ein oder aus."),
			new Point(Draw.Icon.EDIT, "Rechtsklick", "Klappt die Einstellungen auf. Der kleine Pfeil setzt einen geänderten Wert zurück."),
			new Point(Draw.Icon.KEYS, "Mittelklick", "Legt eine Taste fest. Alle Tasten siehst du unten unter \"Tasten\"."),
			new Point(Draw.Icon.STAR, "Stern", "Merkt sich ein Modul als Favorit."))),
		new Page("Das Wichtigste", List.of(
			new Point(Draw.Icon.HUD, "HUD bearbeiten", "Schiebt Anzeigen und Menü-Panels dorthin, wo du sie haben willst."),
			new Point(Draw.Icon.SAVE, "Profile", "Speichert alle Einstellungen unter einem Namen, z. B. PvP oder Farmen."),
			new Point(Draw.Icon.RENDER, "Packs", "Wechselt Texture, Resource, Data und Shader Packs."),
			new Point(Draw.Icon.UTILITY, "Mehr FPS", "Unter Client → Leistung schaltet der FPS-Modus Animationen und Effekte aus."))));

	private int page;

	public WelcomeScreen(Screen parent) {
		super("Einführung", parent, 330, 218, 20);
	}

	@Override
	protected void drawContent(GuiGraphicsExtractor g, int mx, int my) {
		Page current = PAGES.get(page);
		drawTitle(g, Lang.tr(current.title()));
		int y = y1 + HEAD_H + 6;
		for (Point point : current.points()) {
			Draw.icon(g, point.icon(), x1 + PAD, y + 1, 12, Theme.accent());
			g.text(font, Lang.tr(point.title()), x1 + PAD + 20, y, Theme.TEXT, false);
			y += 11;
			String key = Modules.CLICK_GUI.getKey() < 0 ? "?" : KeyNames.display(Modules.CLICK_GUI.getKey());
			for (FormattedCharSequence line : font.split(Component.literal(Lang.tr(point.text(), key)), x2 - x1 - 2 * PAD - 20)) {
				g.text(font, line, x1 + PAD + 20, y, Theme.TEXT_DIM, false);
				y += 10;
			}
			y += 6;
		}
		if (page == 0) {
			g.text(font, "Sprache / Language", x1 + PAD + 20, y + 4, Theme.TEXT, false);
			int x = button(g, x1 + PAD + 20, y + 17, "Deutsch", !Lang.isEnglish(), mx, my, () -> Modules.CLICK_GUI.language.set("Deutsch"));
			button(g, x, y + 17, "English", Lang.isEnglish(), mx, my, () -> Modules.CLICK_GUI.language.set("English"));
		}

		boolean last = page == PAGES.size() - 1;
		for (int i = 0; i < PAGES.size(); i++) {
			int x = (x1 + x2) / 2 - PAGES.size() * 5 + i * 10;
			Draw.roundRect(g, x, y2 - 17, x + 5, y2 - 12, 2, i == page ? Theme.accent() : Theme.TRACK);
		}
		button(g, x1 + PAD, y2 - 23, page == 0 ? "Überspringen" : "Zurück", false, mx, my, page == 0 ? this::onClose : () -> page--);
		String next = last ? "Menü öffnen" : "Weiter";
		button(g, x2 - PAD - font.width(Lang.tr(next)) - 16, y2 - 23, next, true, mx, my, this::next);
	}

	private void next() {
		if (page < PAGES.size() - 1) {
			page++;
		} else {
			Config.save();
			minecraft.setScreen(parent != null ? parent : new ClickGuiScreen());
		}
	}

	@Override
	public void onClose() {
		Config.save();
		super.onClose();
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (event.key() == GLFW.GLFW_KEY_ENTER || event.key() == GLFW.GLFW_KEY_RIGHT) {
			next();
			return true;
		}
		if (event.key() == GLFW.GLFW_KEY_LEFT && page > 0) {
			page--;
			return true;
		}
		return super.keyPressed(event);
	}
}
