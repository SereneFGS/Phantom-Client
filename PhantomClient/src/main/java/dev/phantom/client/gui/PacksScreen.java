package dev.phantom.client.gui;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.lwjgl.glfw.GLFW;

import com.mojang.blaze3d.platform.NativeImage;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackCompatibility;
import net.minecraft.server.packs.repository.PackRepository;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Util;
import net.minecraft.world.level.storage.LevelResource;

import dev.phantom.client.PhantomClient;
import dev.phantom.client.packs.AutoDataPacks;
import dev.phantom.client.packs.IrisShaders;
import dev.phantom.client.packs.PackFile;
import dev.phantom.client.packs.PackFile.Kind;

/**
 * Packs im Spiel wechseln, ohne ins Vanilla-Menü zu müssen: ein Tab je Pack-Art, wie im Launcher.
 *
 * Texture und Resource Packs werden gesammelt und erst mit "Anwenden" oder beim Schließen geladen, weil Minecraft dafür
 * jedes Mal alles neu lädt. Data Packs und Shader wirken sofort.
 */
public class PacksScreen extends Screen {
	private static final int ROW_H = 34;
	private static final int HEAD_H = 30;
	private static final int FOOT_H = 28;
	private static final int PAD = 10;
	private static final int WARNING = 0xFFFFC46B;
	private static final String FILE = "file/";

	private enum Tab {
		TEXTURE("Texture Packs", Kind.TEXTURE), RESOURCE("Resource Packs", Kind.RESOURCE), DATA("Data Packs", Kind.DATA),
		SHADER("Shader Packs", Kind.SHADER);

		final String label;
		final Kind kind;

		Tab(String label, Kind kind) {
			this.label = label;
			this.kind = kind;
		}
	}

	/** Eine Zeile. id ist bei Shadern der Dateiname, sonst die Pack-ID von Minecraft. */
	private record Row(String id, Path path, String name, String description, String warning, boolean enabled) {
	}

	private record Hit(int x, int y, int w, int h, Runnable action) {
		boolean contains(double mx, double my) {
			return mx >= x && mx < x + w && my >= y && my < y + h;
		}
	}

	/** Der zuletzt offene Tab, bleibt bis zum Beenden des Spiels gemerkt. */
	private static Tab tab = Tab.TEXTURE;

	private final Screen parent;
	private final List<Hit> hits = new ArrayList<>();
	private final Map<Path, Identifier> icons = new HashMap<>();
	private List<Row> rows = List.of();
	/** Eingeschaltete Packs in der Reihenfolge von Minecraft (das oberste zuletzt), auch noch nicht angewendete. */
	private List<String> selected = new ArrayList<>();
	private List<String> dataSelected = new ArrayList<>();
	private String message = "";
	private boolean busy;
	private float scroll;
	/** Verwirft Antworten des Servers zu einem Tab, den man schon verlassen hat. */
	private int loadRun;

	public PacksScreen(Screen parent) {
		super(Component.literal("Packs"));
		this.parent = parent;
	}

	@Override
	public void added() {
		PackRepository repository = minecraft.getResourcePackRepository();
		repository.reload();
		selected = new ArrayList<>(repository.getSelectedIds());
		load();
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	@Override
	public void onClose() {
		minecraft.setScreen(parent);
		applyResourcePacks();
	}

	@Override
	public void removed() {
		loadRun++;
		for (Identifier icon : icons.values()) {
			if (icon != null) {
				minecraft.getTextureManager().release(icon);
			}
		}
		icons.clear();
	}

	// ---------------------------------------------------------------- Daten

	private void load() {
		int run = ++loadRun;
		message = "";
		switch (tab) {
			case TEXTURE, RESOURCE -> rows = rowsOf(minecraft.getResourcePackRepository().getAvailablePacks(), selected,
				minecraft.getResourcePackDirectory());
			case SHADER -> {
				if (!IrisShaders.isLoaded()) {
					message = "Shader brauchen Iris. Schalte es im Launcher unter Packs → Shader Packs ein.";
					rows = List.of();
					return;
				}
				String active = IrisShaders.active();
				rows = IrisShaders.available().stream().map(name -> new Row(name, IrisShaders.folder().resolve(name),
					withoutZip(name), "", "", name.equals(active))).toList();
			}
			case DATA -> loadDataPacks(run);
		}
	}

	/** Die Data Packs gehören dem Server, also liest er sie in seinem Thread. */
	private void loadDataPacks(int run) {
		IntegratedServer server = minecraft.getSingleplayerServer();
		if (server == null) {
			rows = List.of();
			message = "Data Packs gehören zur Welt. Auf einem Server bestimmt sie der Server.";
			return;
		}
		Path folder = server.getWorldPath(LevelResource.DATAPACK_DIR);
		server.execute(() -> {
			PackRepository repository = server.getPackRepository();
			repository.reload();
			List<Pack> available = List.copyOf(repository.getAvailablePacks());
			List<String> active = List.copyOf(repository.getSelectedIds());
			minecraft.execute(() -> {
				if (run == loadRun) {
					dataSelected = new ArrayList<>(active);
					rows = rowsOf(available, dataSelected, folder);
				}
			});
		});
	}

	private static String withoutZip(String name) {
		return name.endsWith(".zip") ? name.substring(0, name.length() - 4) : name;
	}

	/** Eingeschaltete zuerst, das oberste ganz oben. Mitgelieferte Packs fehlen, sie bleiben, wie sie sind. */
	private static List<Row> rowsOf(Collection<Pack> available, List<String> active, Path folder) {
		List<Row> list = new ArrayList<>();
		for (Pack pack : available) {
			if (!pack.getId().startsWith(FILE)) {
				continue;
			}
			Path path = folder.resolve(pack.getId().substring(FILE.length()));
			Kind kind = PackFile.read(path).kind();
			boolean here = switch (tab) {
				case TEXTURE -> kind == Kind.TEXTURE;
				case RESOURCE -> kind != Kind.TEXTURE; // auch leere Packs, sonst sähe man sie nirgends
				default -> true;
			};
			if (here) {
				String description = pack.getDescription().getString().replaceAll("§.", "").replace('\n', ' ');
				list.add(new Row(pack.getId(), path, withoutZip(path.getFileName().toString()), description,
					warning(pack.getCompatibility()), active.contains(pack.getId())));
			}
		}
		list.sort((a, b) -> Integer.compare(active.indexOf(b.id()), active.indexOf(a.id())));
		return list;
	}

	private static String warning(PackCompatibility compatibility) {
		return switch (compatibility) {
			case TOO_OLD -> "Für eine ältere Minecraft-Version";
			case TOO_NEW -> "Für eine neuere Minecraft-Version";
			case UNKNOWN -> "Pack-Version nicht lesbar";
			case COMPATIBLE -> "";
		};
	}

	private boolean isDirty() {
		return !selected.equals(List.copyOf(minecraft.getResourcePackRepository().getSelectedIds()));
	}

	private void applyResourcePacks() {
		if (isDirty()) {
			PackRepository repository = minecraft.getResourcePackRepository();
			repository.setSelected(selected);
			selected = new ArrayList<>(repository.getSelectedIds());
			minecraft.options.updateResourcePacks(repository); // speichert options.txt und lädt neu
		}
	}

	private void toggle(Row row) {
		if (tab == Tab.SHADER) {
			if (IrisShaders.activate(row.enabled() ? "" : row.id())) {
				load();
			} else {
				message = "Iris konnte den Shader nicht laden, siehe Log.";
			}
			return;
		}
		List<String> list = tab == Tab.DATA ? dataSelected : selected;
		if (row.enabled()) {
			list.remove(row.id());
		} else {
			list.add(row.id());
		}
		selectionChanged();
	}

	/** Tauscht mit dem nächsten eingeschalteten Pack im selben Tab. */
	private void move(int index, int direction) {
		List<String> list = tab == Tab.DATA ? dataSelected : selected;
		Collections.swap(list, list.indexOf(rows.get(index).id()), list.indexOf(rows.get(index + direction).id()));
		selectionChanged();
	}

	private void selectionChanged() {
		IntegratedServer server = minecraft.getSingleplayerServer();
		if (tab != Tab.DATA || server == null) {
			load();
			return;
		}
		busy = true;
		List<String> wanted = List.copyOf(dataSelected);
		server.execute(() -> server.reloadResources(wanted).whenComplete((done, error) -> minecraft.execute(() -> {
			busy = false;
			load();
			if (error != null) {
				PhantomClient.LOGGER.warn("Data Packs konnten nicht geladen werden", error);
				message = "Ein Data Pack ist fehlerhaft, es bleibt alles wie vorher.";
			}
		})));
	}

	/** Ordner des offenen Tabs oder null, wenn es gerade keinen gibt (Data Packs auf einem Server). */
	private Path folder() {
		return switch (tab) {
			case TEXTURE, RESOURCE -> minecraft.getResourcePackDirectory();
			case SHADER -> IrisShaders.folder();
			case DATA -> minecraft.getSingleplayerServer() == null ? null
				: minecraft.getSingleplayerServer().getWorldPath(LevelResource.DATAPACK_DIR);
		};
	}

	private void openFolder() {
		Path folder = folder();
		if (folder == null) {
			return;
		}
		try {
			Files.createDirectories(folder);
			Util.getPlatform().openPath(folder);
		} catch (IOException e) {
			message = "Der Ordner ließ sich nicht öffnen.";
		}
	}

	/** Dateien, die ins Spielfenster gezogen wurden. */
	@Override
	public void onFilesDrop(List<Path> files) {
		Path folder = folder();
		if (folder == null) {
			return;
		}
		String problem = "";
		for (Path file : files) {
			String error = add(file, folder);
			if (!error.isEmpty()) {
				problem = error;
			}
		}
		minecraft.getResourcePackRepository().reload();
		load();
		message = problem;
	}

	/** @return was schiefging, sonst "" */
	private static String add(Path file, Path folder) {
		String name = file.getFileName().toString();
		Kind kind = PackFile.read(file).kind();
		boolean sameFolder = (kind == Kind.TEXTURE || kind == Kind.RESOURCE) && (tab == Tab.TEXTURE || tab == Tab.RESOURCE);
		if (kind != tab.kind && !sameFolder || !Files.isDirectory(file) && !name.endsWith(".zip")) {
			return name + " passt nicht in diesen Tab.";
		}
		if (Files.exists(folder.resolve(name))) {
			return name + " gibt es schon.";
		}
		try {
			Files.createDirectories(folder);
			AutoDataPacks.copy(file, folder.resolve(name));
			return "";
		} catch (IOException e) {
			PhantomClient.LOGGER.warn("{} ließ sich nicht kopieren", file, e);
			return name + " ließ sich nicht kopieren.";
		}
	}

	// ---------------------------------------------------------------- Zeichnen

	@Override
	public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTicks) {
		g.fill(0, 0, width, height, 0x90000000);
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float partialTicks) {
		hits.clear();
		int w = Math.min(400, width - 16);
		int h = Math.min(300, height - 16);
		int x1 = (width - w) / 2;
		int y1 = (height - h) / 2;
		int x2 = x1 + w;
		int y2 = y1 + h;
		Draw.shadow(g, x1, y1, x2, y2, 8, 1f);
		Draw.roundRect(g, x1, y1, x2, y2, 8, Theme.TOOLTIP);
		drawTabs(g, x1 + PAD, y1 + 10, w - 2 * PAD, mx, my);
		drawRows(g, x1, y1 + HEAD_H, x2, y2 - FOOT_H, mx, my);

		int x = button(g, x1 + PAD, y2 - 23, "Zurück", false, mx, my, this::onClose);
		x = button(g, x, y2 - 23, "Ordner öffnen", false, mx, my, this::openFolder);
		if (isDirty()) {
			x = button(g, x, y2 - 23, "Anwenden", true, mx, my, this::applyResourcePacks);
		}
		String note = busy ? "Wird geladen …" : rows.isEmpty() ? "" : message;
		g.text(font, font.plainSubstrByWidth(note, x2 - PAD - x), x + 2, y2 - 18, Theme.TEXT_DIM, false);
	}

	private void drawTabs(GuiGraphicsExtractor g, int x, int y, int space, int mx, int my) {
		int total = 0;
		for (Tab t : Tab.values()) {
			total += font.width(t.label);
		}
		int gap = Math.clamp((space - total) / (Tab.values().length - 1), 4, 16);
		for (Tab t : Tab.values()) {
			int w = font.width(t.label);
			Hit hit = new Hit(x, y - 4, w, 18, () -> {
				tab = t;
				scroll = 0;
				load();
			});
			hits.add(hit);
			g.text(font, t.label, x, y, t == tab ? Theme.TEXT : hit.contains(mx, my) ? Theme.TEXT_DIM : Theme.TEXT_MUTED, false);
			if (t == tab) {
				g.fill(x, y + 11, x + w, y + 12, Theme.accent());
			}
			x += w + gap;
		}
	}

	private void drawRows(GuiGraphicsExtractor g, int x1, int top, int x2, int bottom, int mx, int my) {
		if (rows.isEmpty()) {
			String text = message.isEmpty() ? "Keine Packs. Zieh eine ZIP-Datei hierher." : message;
			int y = (top + bottom) / 2 - 10;
			for (FormattedCharSequence line : font.split(Component.literal(text), x2 - x1 - 40)) {
				g.text(font, line, (x1 + x2 - font.width(line)) / 2, y, Theme.TEXT_DIM, false);
				y += 11;
			}
			return;
		}
		int h = bottom - top;
		int hidden = Math.max(0, rows.size() * ROW_H - h);
		scroll = Math.clamp(scroll, 0, hidden);
		int enabled = (int) rows.stream().filter(Row::enabled).count();
		g.enableScissor(x1, top, x2, bottom);
		for (int i = 0; i < rows.size(); i++) {
			int y = top + i * ROW_H - Math.round(scroll);
			if (y + ROW_H > top && y < bottom) {
				// Ränder der sichtbaren Fläche, damit man verdeckte Teile nicht anklickt
				drawRow(g, i, enabled, x1 + PAD, y, x2 - PAD, Math.max(y, top), Math.min(y + ROW_H, bottom), mx, my);
			}
		}
		g.disableScissor();
		if (hidden > 0) {
			int bar = Math.max(12, h * h / (h + hidden));
			int y = top + Math.round((h - bar) * scroll / hidden);
			g.fill(x2 - 4, y, x2 - 2, y + bar, Theme.withAlpha(Theme.accent(), 0xA0));
		}
	}

	private void drawRow(GuiGraphicsExtractor g, int index, int enabled, int x1, int y, int x2, int hitTop, int hitBottom,
		int mx, int my) {
		Row row = rows.get(index);
		boolean on = row.enabled();
		Draw.roundRect(g, x1, y + 1, x2, y + ROW_H - 1, 5, on ? Theme.withAlpha(Theme.accent(), 0x24) : 0x0CFFFFFF);
		Identifier icon = iconOf(row.path());
		if (icon != null) {
			g.blit(RenderPipelines.GUI_TEXTURED, icon, x1 + 5, y + 5, 0, 0, 24, 24, 24, 24, on ? -1 : 0x90FFFFFF);
		} else {
			Draw.roundRect(g, x1 + 5, y + 5, x1 + 29, y + 29, 4, Theme.TRACK);
		}

		int right = x2 - 6;
		Draw.roundRect(g, right - 20, y + 12, right, y + 22, 5, on ? Theme.accent() : Theme.TRACK);
		int knob = on ? right - 9 : right - 19;
		Draw.roundRect(g, knob, y + 13, knob + 8, y + 21, 4, Theme.TEXT);
		right -= 26;
		if (on && enabled > 1 && tab != Tab.SHADER) {
			arrow(g, right - 14, y, 0f, index < enabled - 1, () -> move(index, 1), hitTop, hitBottom, mx, my);
			arrow(g, right - 30, y, 2f, index > 0, () -> move(index, -1), hitTop, hitBottom, mx, my);
			right -= 32;
		}
		// Nach den Pfeilen eintragen, denn es gilt der erste Treffer
		hits.add(new Hit(x1, hitTop, x2 - x1, hitBottom - hitTop, () -> toggle(row)));

		int textX = x1 + 35;
		int textW = right - textX - 4;
		int lines = 1 + (row.description().isEmpty() ? 0 : 1) + (row.warning().isEmpty() ? 0 : 1);
		int textY = y + (ROW_H - lines * 10) / 2 + 1;
		g.text(font, font.plainSubstrByWidth(row.name(), textW), textX, textY, on ? Theme.TEXT : Theme.TEXT_DIM, false);
		if (!row.description().isEmpty()) {
			textY += 10;
			g.text(font, font.plainSubstrByWidth(row.description(), textW), textX, textY, Theme.TEXT_MUTED, false);
		}
		if (!row.warning().isEmpty()) {
			g.text(font, font.plainSubstrByWidth("⚠ " + row.warning(), textW), textX, textY + 10, WARNING, false);
		}
	}

	/** @param turn 0 = Pfeil nach unten, 2 = nach oben */
	private void arrow(GuiGraphicsExtractor g, int x, int y, float turn, boolean usable, Runnable action, int hitTop,
		int hitBottom, int mx, int my) {
		Hit hit = new Hit(x, hitTop, 14, hitBottom - hitTop, usable ? action : () -> { });
		hits.add(hit);
		Draw.chevron(g, x + 2, y + 12, 10, turn,
			!usable ? Theme.TRACK : hit.contains(mx, my) ? Theme.TEXT : Theme.TEXT_DIM);
	}

	/** @return x-Position für den nächsten Knopf */
	private int button(GuiGraphicsExtractor g, int x, int y, String label, boolean strong, int mx, int my, Runnable action) {
		int w = font.width(label) + 16;
		Hit hit = new Hit(x, y, w, 17, action);
		hits.add(hit);
		int color = strong ? Theme.withAlpha(Theme.accent(), 0xC0) : 0x18FFFFFF;
		Draw.roundRect(g, x, y, x + w, y + 17, 5, hit.contains(mx, my) ? Theme.mix(color, 0xFFFFFFFF, 0.15f) : color);
		g.text(font, label, x + 8, y + 5, Theme.TEXT, false);
		return x + w + 6;
	}

	/** Vorschaubild als Textur, null wenn das Pack keins hat. */
	private Identifier iconOf(Path path) {
		if (icons.containsKey(path)) {
			return icons.get(path);
		}
		Identifier id = null;
		byte[] png = PackFile.read(path).icon();
		if (png != null) {
			try {
				NativeImage image = NativeImage.read(new ByteArrayInputStream(png));
				id = Identifier.fromNamespaceAndPath(PhantomClient.MOD_ID, "pack_icon/" + icons.size());
				minecraft.getTextureManager().register(id, new DynamicTexture(path::toString, image));
			} catch (IOException e) {
				id = null; // kaputtes Bild, dann eben ohne
			}
		}
		icons.put(path, id);
		return id;
	}

	// ---------------------------------------------------------------- Maus

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		if (event.button() == GLFW.GLFW_MOUSE_BUTTON_LEFT && !busy) {
			for (Hit hit : hits) {
				if (hit.contains(event.x(), event.y())) {
					hit.action().run();
					break;
				}
			}
		}
		return true;
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
		scroll -= (float) verticalAmount * ROW_H;
		return true;
	}
}
