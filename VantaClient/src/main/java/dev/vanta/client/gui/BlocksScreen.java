package dev.vanta.client.gui;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.lwjgl.glfw.GLFW;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;

import dev.vanta.client.blocksearch.BlockCategory;
import dev.vanta.client.module.Modules;
import dev.vanta.client.modules.render.BlockSearch;
import dev.vanta.client.util.Lang;

/** Alle Blöcke des Spiels für die Block-Suche: links die Menüs (Erze, Lager usw.), rechts die Blöcke zum Anklicken. */
public class BlocksScreen extends MenuScreen {
	private static final int ROW_H = 20;
	private static final int SIDE_W = 122;
	private static final int FAVORITE = 0xFFFFC83D;

	/** Eine Zeile. Varianten mit demselben Item (Fackel und Wandfackel) gehören zusammen. */
	private record Row(String id, String title, BlockCategory category, List<Block> blocks, ItemStack icon) {
	}

	/** @param category null bei den Menüs über alle Blöcke */
	private record Menu(String label, BlockCategory category, boolean selectedOnly) {
	}

	private static final Menu ALL = new Menu("Alle Blöcke", null, false);
	private static final List<Menu> MENUS = new ArrayList<>();
	/** Bleibt bis zum Beenden des Spiels gemerkt. */
	private static Menu menu;

	static {
		for (BlockCategory category : BlockCategory.values()) {
			MENUS.add(new Menu(category.label, category, false));
		}
		menu = MENUS.getFirst();
		MENUS.add(0, new Menu("Ausgewählt", null, true));
		MENUS.add(1, ALL);
	}

	private final BlockSearch module = Modules.BLOCK_SEARCH;
	private List<Row> all = List.of();
	private List<Row> rows = List.of();
	/** Gewählte Zeilen pro Menü. */
	private final Map<Menu, Integer> counts = new LinkedHashMap<>();
	private String search = "";

	public BlocksScreen(Screen parent) {
		super("Block-Suche", parent, 460, 320, ROW_H);
	}

	@Override
	public void added() {
		all = createRows();
		refresh();
	}

	private List<Row> createRows() {
		Map<Object, List<Block>> groups = new LinkedHashMap<>();
		for (Block block : BuiltInRegistries.BLOCK) {
			if (block.defaultBlockState().isAir()) {
				continue;
			}
			Item item = block.asItem();
			groups.computeIfAbsent(item == Items.AIR ? block : item, k -> new ArrayList<>()).add(block);
		}
		List<Row> list = new ArrayList<>();
		groups.forEach((key, blocks) -> {
			Block main = blocks.getFirst();
			if (key instanceof Item item) {
				for (Block block : blocks) {
					if (BuiltInRegistries.BLOCK.getKey(block).equals(BuiltInRegistries.ITEM.getKey(item))) {
						main = block;
					}
				}
			}
			var id = BuiltInRegistries.BLOCK.getKey(main);
			// Ohne Welt sind Items noch nicht vollständig geladen
			ItemStack icon = key instanceof Item item && minecraft.level != null ? new ItemStack(item) : ItemStack.EMPTY;
			list.add(new Row(BlockSearch.customName(id.toString()), main.getName().getString(), BlockCategory.of(id.getPath()),
				List.copyOf(blocks), icon));
		});
		list.sort(Comparator.comparing(Row::title, String.CASE_INSENSITIVE_ORDER));
		return list;
	}

	private boolean isOn(Row row) {
		return row.blocks().stream().anyMatch(module::isSearched);
	}

	private static boolean isIn(Row row, Menu menu, boolean on) {
		return menu.selectedOnly() ? on : menu.category() == null || menu.category() == row.category();
	}

	private void refresh() {
		counts.clear();
		String query = search.trim().toLowerCase(Locale.ROOT);
		List<Row> favorites = new ArrayList<>();
		List<Row> rest = new ArrayList<>();
		for (Row row : all) {
			boolean on = isOn(row);
			for (Menu m : MENUS) {
				if (on && isIn(row, m, true)) {
					counts.merge(m, 1, Integer::sum);
				}
			}
			if (isIn(row, menu, on) && (query.isEmpty() || row.title().toLowerCase(Locale.ROOT).contains(query)
				|| row.id().replace('_', ' ').contains(query.replace('_', ' ')))) {
				(module.blocks.isFavorite(row.id()) ? favorites : rest).add(row);
			}
		}
		favorites.addAll(rest);
		rows = favorites;
	}

	private void show(Menu next) {
		menu = next;
		search = "";
		scrollToTop();
		refresh();
	}

	private void setAll(boolean on) {
		List<Block> blocks = new ArrayList<>();
		rows.forEach(row -> blocks.addAll(row.blocks()));
		module.setSearched(blocks, on);
		refresh();
	}

	// ---------------------------------------------------------------- Zeichnen

	@Override
	protected void drawContent(GuiGraphicsExtractor g, int mx, int my) {
		drawTitle(g, Lang.tr("Block-Suche"));
		String count = Lang.tr("%s Blöcke gewählt", counts.getOrDefault(MENUS.getFirst(), 0));
		g.text(font, count, x2 - PAD - font.width(count), y1 + 11, Theme.TEXT_MUTED, false);

		int top = y1 + HEAD_H;
		int bottom = y2 - FOOT_H - 2;
		int menuH = Math.min(17, (bottom - top) / MENUS.size());
		for (int i = 0; i < MENUS.size(); i++) {
			drawMenu(g, MENUS.get(i), top + i * menuH, menuH, mx, my);
		}

		int left = x1 + SIDE_W;
		g.fill(left - 5, top, left - 4, bottom, Theme.LINE);
		Draw.roundRect(g, left, top, x2 - PAD, top + 17, 5, Theme.TRACK);
		Draw.icon(g, Draw.Icon.SEARCH, left + 5, top + 5, 8, Theme.TEXT_MUTED);
		boolean caret = System.currentTimeMillis() / 500 % 2 == 0;
		g.text(font, search.isEmpty() && !caret ? Lang.tr("Tippen zum Suchen") : search + (caret ? "_" : ""), left + 18, top + 5,
			search.isEmpty() ? Theme.TEXT_MUTED : Theme.TEXT, false);
		if (rows.isEmpty()) {
			String text = Lang.tr(menu.selectedOnly() && search.isEmpty() ? "Noch kein Block gewählt. Such dir links ein Menü aus."
				: "Nichts gefunden.");
			int y = (top + bottom) / 2;
			for (var line : font.split(Component.literal(text), x2 - PAD - left)) {
				g.text(font, line, left + 4, y, Theme.TEXT_DIM, false);
				y += 11;
			}
		} else {
			drawList(g, top + 21, bottom, rows.size(), (i, y, hitTop, hitBottom) -> drawRow(g, rows.get(i), left, y, hitTop, hitBottom, mx, my));
		}

		int x = button(g, x1 + PAD, y2 - 23, "Zurück", false, mx, my, this::onClose);
		// "Alle an" nur in einem Menü oder nach einer Suche, nicht für wirklich jeden Block des Spiels
		if (!rows.isEmpty() && !menu.selectedOnly() && (menu.category() != null || !search.isBlank())) {
			x = button(g, x, y2 - 23, "Alle an", false, mx, my, () -> setAll(true));
		}
		if (!rows.isEmpty()) {
			x = button(g, x, y2 - 23, "Alle aus", false, mx, my, () -> setAll(false));
		}
		if (!module.isEnabled()) {
			button(g, x, y2 - 23, "Suche einschalten", true, mx, my, module::toggle);
		}
	}

	private void drawMenu(GuiGraphicsExtractor g, Menu m, int y, int h, int mx, int my) {
		int left = x1 + PAD - 4;
		int right = x1 + SIDE_W - 9;
		Hit hit = hit(left, y, right - left, h, () -> show(m));
		boolean active = m == menu;
		boolean over = hit.contains(mx, my);
		if (active || over) {
			Draw.roundRect(g, left, y, right, y + h - 1, 4, active ? Theme.withAlpha(Theme.accent(), 0x38) : 0x12FFFFFF);
		}
		int textY = y + (h - 8) / 2;
		String count = counts.containsKey(m) ? counts.get(m).toString() : "";
		int countW = font.width(count);
		if (m != ALL) {
			g.text(font, count, right - 5 - countW, textY, Theme.accent(), false);
		}
		g.text(font, font.plainSubstrByWidth(Lang.tr(m.label()), right - left - 14 - countW), left + 5, textY,
			active || over ? Theme.TEXT : Theme.TEXT_DIM, false);
	}

	private void drawRow(GuiGraphicsExtractor g, Row row, int left, int y, int hitTop, int hitBottom, int mx, int my) {
		int right = x2 - PAD;
		boolean on = isOn(row);
		boolean favorite = module.blocks.isFavorite(row.id());
		int starX = right - 40;
		boolean over = mx >= left && mx < right && my >= hitTop && my < hitBottom;
		Draw.roundRect(g, left, y + 1, right, y + ROW_H - 1, 5,
			on ? Theme.withAlpha(Theme.accent(), over ? 0x34 : 0x24) : over ? 0x18FFFFFF : 0x0CFFFFFF);
		// Der Stern liegt auf der Zeile, der zuerst eingetragene Treffer gilt
		if (favorite || over) {
			iconButton(g, favorite ? Draw.Icon.STAR : Draw.Icon.STAR_OUTLINE, starX, y + 6, hitTop, hitBottom,
				favorite ? "Aus den Favoriten entfernen" : "Zu den Favoriten hinzufügen", favorite ? FAVORITE : Theme.TEXT_MUTED, mx, my, () -> {
					module.blocks.toggleFavorite(row.id());
					refresh();
				});
		}
		hit(left, hitTop, right - left, hitBottom - hitTop, () -> {
			module.setSearched(row.blocks(), !on);
			// Unter "Ausgewählt" verschwindet die Zeile erst beim nächsten Öffnen, falls man sich verklickt hat
			List<Row> before = rows;
			refresh();
			if (menu.selectedOnly()) {
				rows = before;
			}
		});
		int color = 0xFF000000 | module.colorOf(row.blocks().getFirst());
		if (row.icon().isEmpty()) {
			Draw.roundRect(g, left + 7, y + 5, left + 17, y + 15, 3, color);
		} else {
			g.item(row.icon(), left + 4, y + 2);
		}
		if (on) {
			Draw.roundRect(g, left, y + 4, left + 2, y + ROW_H - 4, 1, color);
			Draw.gradient(g, right - 26, y + 5, right - 6, y + 15, 5, Theme.accentSecondary(0f), Theme.accent());
		} else {
			Draw.roundRect(g, right - 26, y + 5, right - 6, y + 15, 5, Theme.TRACK);
		}
		int knob = on ? right - 15 : right - 25;
		Draw.roundRect(g, knob, y + 6, knob + 8, y + 14, 4, on ? Theme.textOn(Theme.accent()) : Theme.TEXT_DIM);
		String title = font.plainSubstrByWidth(row.title(), starX - left - 30);
		g.text(font, title, left + 25, y + 6, on ? Theme.TEXT : Theme.TEXT_DIM, false);
		if (title.length() < row.title().length() && over && mx < starX - 4) {
			tooltip = row.title();
		}
	}

	// ---------------------------------------------------------------- Tastatur

	private void searchFor(String text) {
		if (search.isEmpty() && !menu.selectedOnly()) {
			menu = ALL; // wer tippt, sucht unter allen Blöcken
		}
		search = text;
		scrollToTop();
		refresh();
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (event.key() == GLFW.GLFW_KEY_BACKSPACE && !search.isEmpty()) {
			searchFor(search.substring(0, search.offsetByCodePoints(search.length(), -1)));
			return true;
		}
		return super.keyPressed(event);
	}

	@Override
	public boolean charTyped(CharacterEvent event) {
		String s = event.codepointAsString();
		if (s != null && !s.isEmpty() && s.charAt(0) >= 32 && search.length() < 40) {
			searchFor(search + s);
		}
		return true;
	}
}
