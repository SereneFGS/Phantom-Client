package dev.vanta.client.gui;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.function.Consumer;

import org.lwjgl.PointerBuffer;
import org.lwjgl.glfw.GLFW;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.util.tinyfd.TinyFileDialogs;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.util.Util;

import dev.vanta.client.VantaClient;
import dev.vanta.client.config.Profiles;
import dev.vanta.client.util.Lang;

/** Profile speichern, laden, umbenennen, löschen und als Datei austauschen. */
public class ProfilesScreen extends MenuScreen {
	private static final int ROW_H = 24;
	private static final int DANGER = 0xFFE05555;

	private List<String> profiles = List.of();
	private String message = "";
	/** Text im Eingabefeld oder null, wenn gerade kein Name eingegeben wird. */
	private String input;
	/** Profil, das umbenannt wird, null = neues Profil. */
	private String renaming;
	/** Löschen braucht einen zweiten Klick. */
	private String deleting;
	private volatile boolean dialogOpen;

	public ProfilesScreen(Screen parent) {
		super("Profile", parent, 380, 260, ROW_H);
	}

	@Override
	public void added() {
		refresh();
	}

	private void refresh() {
		profiles = Profiles.list();
		deleting = null;
	}

	private interface Action {
		void run() throws IOException;
	}

	/** Führt etwas mit Dateien aus und meldet das Ergebnis unten im Fenster. */
	private void attempt(Action action, String success, Object... values) {
		try {
			action.run();
			message = Lang.tr(success, values);
		} catch (IOException | RuntimeException e) {
			VantaClient.LOGGER.warn("Profil-Aktion fehlgeschlagen", e);
			message = Lang.tr("Das hat nicht geklappt, Details stehen im Log.");
		}
		refresh();
	}

	// ---------------------------------------------------------------- Zeichnen

	@Override
	protected void drawContent(GuiGraphicsExtractor g, int mx, int my) {
		drawTitle(g, Lang.tr("Profile"));
		int top = y1 + HEAD_H;
		int bottom = y2 - FOOT_H - 14;
		if (input != null) {
			top += drawInput(g, top, mx, my);
		}
		if (profiles.isEmpty()) {
			drawEmpty(g, top, bottom, Lang.tr("Noch keine Profile. Ein Profil merkt sich, welche Module an sind, dazu alle Einstellungen und Tasten."));
		} else {
			drawList(g, top, bottom, profiles.size(), (i, y, hitTop, hitBottom) -> drawRow(g, profiles.get(i), y, hitTop, hitBottom, mx, my));
		}
		g.text(font, font.plainSubstrByWidth(message, x2 - x1 - 2 * PAD), x1 + PAD, y2 - 36, Theme.TEXT_DIM, false);
		int x = button(g, x1 + PAD, y2 - 23, "Zurück", false, mx, my, this::onClose);
		x = button(g, x, y2 - 23, "Neu", true, mx, my, () -> startInput(null, ""));
		x = button(g, x, y2 - 23, "Importieren", false, mx, my, this::openImport);
		button(g, x, y2 - 23, "Ordner öffnen", false, mx, my, this::openFolder);
	}

	private int drawInput(GuiGraphicsExtractor g, int y, int mx, int my) {
		int right = x2 - PAD;
		int save = right - font.width(Lang.tr("Speichern")) - 16;
		Draw.roundRect(g, x1 + PAD, y, save - 6, y + 17, 5, Theme.TRACK);
		boolean caret = System.currentTimeMillis() / 500 % 2 == 0;
		String text = input.isEmpty() && !caret ? Lang.tr("Name, z. B. PvP") : input + (caret ? "_" : "");
		g.text(font, text, x1 + PAD + 6, y + 5, input.isEmpty() ? Theme.TEXT_DIM : Theme.TEXT, false);
		button(g, save, y, "Speichern", true, mx, my, this::finishInput);
		return 23;
	}

	private void drawRow(GuiGraphicsExtractor g, String name, int y, int hitTop, int hitBottom, int mx, int my) {
		boolean active = name.equals(Profiles.active());
		int left = x1 + PAD;
		int right = x2 - PAD;
		Draw.roundRect(g, left, y + 1, right, y + ROW_H - 1, 5, active ? Theme.withAlpha(Theme.accent(), 0x24) : 0x0CFFFFFF);
		int x = right - 14;
		boolean sure = name.equals(deleting);
		iconButton(g, Draw.Icon.CLOSE, x, y + 8, hitTop, hitBottom, sure ? "Wirklich löschen? Nochmal klicken." : "Löschen",
			sure ? DANGER : Theme.TEXT_MUTED, mx, my, () -> delete(name));
		x -= 18;
		iconButton(g, Draw.Icon.SHARE, x, y + 8, hitTop, hitBottom, "Als Datei exportieren", Theme.TEXT_MUTED, mx, my, () -> openExport(name));
		x -= 18;
		iconButton(g, Draw.Icon.EDIT, x, y + 8, hitTop, hitBottom, "Umbenennen", Theme.TEXT_MUTED, mx, my, () -> startInput(name, name));
		x -= 18;
		iconButton(g, Draw.Icon.SAVE, x, y + 8, hitTop, hitBottom, "Mit den jetzigen Einstellungen überschreiben", Theme.TEXT_MUTED, mx, my,
			() -> attempt(() -> Profiles.save(name), "\"%s\" gespeichert.", name));
		String load = Lang.tr("Laden");
		int w = font.width(load) + 12;
		x -= w + 8;
		Hit button = hit(x, hitTop, w, hitBottom - hitTop, () -> attempt(() -> Profiles.load(name), "\"%s\" geladen.", name));
		int end = Theme.mix(Theme.accent(), Theme.accentSecondary(0f), button.contains(mx, my) ? 0.2f : 0.6f);
		Draw.gradient(g, x, y + 5, x + w, y + ROW_H - 5, 4, Theme.accent(), end);
		g.text(font, load, x + 6, y + 8, Theme.textOn(Theme.mix(Theme.accent(), end, 0.5f)), false);
		String title = name + (active ? "  \u00a77" + Lang.tr("zuletzt benutzt") : "");
		g.text(font, font.plainSubstrByWidth(title, x - left - 14), left + 8, y + 8, active ? Theme.TEXT : Theme.TEXT_DIM, false);
	}

	// ---------------------------------------------------------------- Aktionen

	private void startInput(String profile, String text) {
		renaming = profile;
		input = text;
		deleting = null;
		message = "";
	}

	private void finishInput() {
		String name = Profiles.cleanName(input);
		if (name.isEmpty()) {
			message = Lang.tr("Dieser Name geht nicht.");
			return;
		}
		boolean sameProfile = renaming != null && renaming.equalsIgnoreCase(name);
		if (Profiles.exists(name) && !sameProfile) {
			message = Lang.tr("\"%s\" gibt es schon.", name);
			return;
		}
		String old = renaming;
		input = null;
		if (old == null) {
			attempt(() -> Profiles.save(name), "\"%s\" gespeichert.", name);
		} else if (!old.equals(name)) {
			attempt(() -> Profiles.rename(old, name), "Umbenannt in \"%s\".", name);
		}
	}

	private void delete(String name) {
		if (name.equals(deleting)) {
			attempt(() -> Profiles.delete(name), "\"%s\" gelöscht.", name);
		} else {
			deleting = name;
		}
	}

	private void openFolder() {
		attempt(() -> {
			Files.createDirectories(Profiles.folder());
			Util.getPlatform().openPath(Profiles.folder());
		}, "");
	}

	private void openImport() {
		dialog(filter -> TinyFileDialogs.tinyfd_openFileDialog(Lang.tr("Profil importieren"), null, filter, "Vanta (*.json)", false),
			path -> importFiles(List.of(path)));
	}

	private void openExport(String name) {
		String start = Path.of(System.getProperty("user.home", ""), name + ".json").toString();
		dialog(filter -> TinyFileDialogs.tinyfd_saveFileDialog(Lang.tr("Profil exportieren"), start, filter, "Vanta (*.json)"), path -> {
			Path target = path.toString().toLowerCase().endsWith(".json") ? path : Path.of(path + ".json");
			attempt(() -> Profiles.export(name, target), "Exportiert nach %s.", target.getFileName());
		});
	}

	private interface Dialog {
		String open(PointerBuffer filter);
	}

	/** Das Dateifenster von Windows wartet auf eine Antwort, deshalb läuft es neben dem Spiel. */
	private void dialog(Dialog dialog, Consumer<Path> done) {
		if (dialogOpen) {
			return;
		}
		dialogOpen = true;
		Thread thread = new Thread(() -> {
			String chosen = null;
			try (MemoryStack stack = MemoryStack.stackPush()) {
				PointerBuffer filter = stack.mallocPointer(1).put(stack.UTF8("*.json")).flip();
				chosen = dialog.open(filter);
			} catch (RuntimeException | LinkageError e) {
				VantaClient.LOGGER.warn("Dateifenster ließ sich nicht öffnen", e);
			} finally {
				dialogOpen = false;
			}
			if (chosen != null) {
				Path path = Path.of(chosen);
				minecraft.execute(() -> done.accept(path));
			}
		}, "Vanta-Dateifenster");
		thread.setDaemon(true);
		thread.start();
	}

	private void importFiles(List<Path> files) {
		for (Path file : files) {
			String[] name = {""};
			attempt(() -> name[0] = Profiles.importFile(file), "");
			if (name[0].isEmpty()) {
				message = Lang.tr("%s ist kein Profil.", file.getFileName());
			} else {
				message = Lang.tr("\"%s\" importiert.", name[0]);
			}
		}
	}

	@Override
	public void onFilesDrop(List<Path> files) {
		importFiles(files);
	}

	// ---------------------------------------------------------------- Eingaben

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		String sure = deleting;
		super.mouseClicked(event, doubleClick);
		if (sure != null && sure.equals(deleting)) {
			deleting = null; // woanders hingeklickt
		}
		return true;
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (input == null) {
			return super.keyPressed(event);
		}
		switch (event.key()) {
			case GLFW.GLFW_KEY_ESCAPE -> input = null;
			case GLFW.GLFW_KEY_ENTER, GLFW.GLFW_KEY_KP_ENTER -> finishInput();
			case GLFW.GLFW_KEY_BACKSPACE -> input = input.isEmpty() ? "" : input.substring(0, input.offsetByCodePoints(input.length(), -1));
			default -> {
			}
		}
		return true;
	}

	@Override
	public boolean charTyped(CharacterEvent event) {
		String s = event.codepointAsString();
		if (input != null && s != null && !s.isEmpty() && s.charAt(0) >= 32 && input.length() < 32) {
			input += s;
		}
		return true;
	}
}
