package dev.vanta.client.modules.hud;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Set;

import com.google.gson.JsonObject;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.Identifier;

import dev.vanta.client.gui.Draw;
import dev.vanta.client.gui.Theme;
import dev.vanta.client.hud.HudRenderer;
import dev.vanta.client.module.Category;
import dev.vanta.client.module.Module;
import dev.vanta.client.module.Modules;
import dev.vanta.client.setting.ColorSetting;
import dev.vanta.client.setting.ListSetting;
import dev.vanta.client.setting.ModeSetting;
import dev.vanta.client.setting.NumberSetting;
import dev.vanta.client.gui.QuadBatch;
import dev.vanta.client.module.ModuleRunner;
import dev.vanta.client.setting.Setting;

/** Liste der aktiven Module, nur mit Namen, das längste oben. Links am Bildschirm ist sie linksbündig. */
public class ArrayListHud extends HudModule {
	private static final Style MODERN = Style.EMPTY.withFont(
		new FontDescription.Resource(Identifier.fromNamespaceAndPath("vantaclient", "modern")));
	private static final int ROW_H = 12;
	private static final int MARGIN = 4;
	private static final int BAR_W = 2;

	public final ModeSetting position = add(new ModeSetting("Position",
		"Ecke für die Liste. Frei: dorthin, wohin du sie in „HUD bearbeiten“ ziehst.", "Oben rechts", "Oben rechts",
		"Oben links", "Unten rechts", "Unten links", "Frei"));
	public final NumberSetting background = add(
		new NumberSetting("Hintergrund-Deckkraft", "Wie dunkel der Hintergrund ist.", 65, 0, 100, 5).suffix("%"));
	public final ModeSetting accentSource = add(new ModeSetting("Akzent",
		"Farbe des Streifens: die Farbe des Clients oder eine eigene.", "Client-Farbe", "Client-Farbe", "Eigene Farbe"));
	public final ColorSetting accentColor = add(new ColorSetting("Akzentfarbe", "Eigene Farbe des Streifens.", 0xFF000000 | Theme.GRADIENT_FROM))
		.visibleWhen(() -> accentSource.is("Eigene Farbe"));
	public final ModeSetting textColor = add(
		new ModeSetting("Textfarbe", "Farbe der Modulnamen. Verlauf: von der Hauptfarbe des Farbschemas zur zweiten.", "Verlauf",
			"Verlauf", "Weiß", "Akzent", "Welle"));
	public final ModeSetting font = add(new ModeSetting("Schrift", "Schrift der Liste.", "Modern", "Modern", "Minecraft"));
	public final ListSetting hiddenCategories = add(new ListSetting("Kategorien ausblenden",
		"Module aus diesen Kategorien nicht anzeigen.", true, Set.of(), ArrayListHud::categoryOptions));
	public final ListSetting hiddenModules = add(new ListSetting("Module ausblenden",
		"Diese Module nicht anzeigen.", true, Set.of(), ArrayListHud::moduleOptions));

	/** Ein Modul, das gerade zu sehen ist oder noch ausgeblendet wird, samt Breite seiner Zeile. */
	private static final class Row {
		final Module module;
		Component name;
		int width;
		boolean listed;
		float shown;

		Row(Module module) {
			this.module = module;
		}
	}

	/** Längste Zeile zuerst. Neu gebaut wird nur, wenn ein Modul an- oder ausgeht oder sich eine Einstellung ändert. */
	private final List<Row> rows = new ArrayList<>();
	private int builtModules = -1;
	private int builtSettings = -1;

	public ArrayListHud() {
		super("ArrayList", "Zeigt die Namen aller aktiven Module, standardmäßig oben rechts.", 1.0, 0.0);
		setEnabledSilently(true);
		width = 70;
		height = 40;
	}

	private static List<ListSetting.Option> categoryOptions() {
		List<ListSetting.Option> options = new ArrayList<>();
		for (Category category : Category.values()) {
			if (category != Category.HUD && category != Category.CLIENT) {
				options.add(new ListSetting.Option(category.getDisplayName(), Theme.accent() & 0xFFFFFF));
			}
		}
		return options;
	}

	private static List<ListSetting.Option> moduleOptions() {
		return Modules.all().stream().filter(Module::showsInArrayList).map(Module::getName)
			.sorted(String.CASE_INSENSITIVE_ORDER)
			.map(name -> new ListSetting.Option(name, Theme.accent() & 0xFFFFFF)).toList();
	}

	/** Früher gab es nur die freie Position, Standard war oben links. Selbst verschobene Listen bleiben, wo sie sind. */
	@Override
	public void migrate(JsonObject settings) {
		if (!settings.has(position.getName()) && settings.has(posX.getName())) {
			boolean corner = posY.get() < 0.01 && (posX.get() < 0.01 || posX.get() > 0.99);
			position.set(corner ? "Oben rechts" : "Frei");
		}
	}

	private boolean rightSide() {
		return position.is("Frei") ? posX.get() > 0.5 : position.get().endsWith("rechts");
	}

	// Die Liste ändert ständig ihre Höhe. Damit sie dabei nicht wandert, beziehen sich X und Y auf die obere Ecke und
	// nicht wie bei den anderen Elementen auf den freien Platz.

	@Override
	public int getX(int screenW) {
		if (!position.is("Frei")) {
			return rightSide() ? screenW - width : 0;
		}
		int anchor = (int) Math.round(posX.get() * screenW);
		return Math.clamp(rightSide() ? anchor - width : anchor, 0, Math.max(0, screenW - width));
	}

	@Override
	public int getY(int screenH) {
		if (!position.is("Frei")) {
			return position.get().startsWith("Oben") ? 0 : Math.max(0, screenH - height);
		}
		return Math.clamp((int) Math.round(posY.get() * screenH), 0, Math.max(0, screenH - 20));
	}

	@Override
	public void setPixelPos(int x, int y, int screenW, int screenH) {
		x = Math.clamp(x, 0, Math.max(0, screenW - width));
		boolean right = x + width / 2 > screenW / 2;
		position.set("Frei");
		posX.set((right ? x + width : x) / (double) Math.max(1, screenW));
		posY.set(y / (double) Math.max(1, screenH));
	}

	@Override
	public void resetPosition() {
		super.resetPosition();
		position.reset();
	}

	private boolean isListed(Module m) {
		return m.isEnabled() && !hiddenModules.isSelected(m.getName())
			&& !hiddenCategories.isSelected(m.getCategory().getDisplayName());
	}

	private int accent(int row) {
		return accentSource.is("Eigene Farbe") ? 0xFF000000 | accentColor.getRgb() : Theme.accent(row * 0.03f);
	}

	/** Jeder Buchstabe bekommt seine eigene Farbe zwischen Haupt- und Zweitfarbe. */
	private static Component gradient(String text, Style style) {
		MutableComponent result = Component.empty();
		int[] letters = text.codePoints().toArray();
		for (int i = 0; i < letters.length; i++) {
			float t = letters.length < 2 ? 0f : i / (float) (letters.length - 1);
			int color = Theme.mix(Theme.accent(), Theme.accentSecondary(0f), t) & 0xFFFFFF;
			result.append(Component.literal(Character.toString(letters[i])).withStyle(style.withColor(color)));
		}
		return result;
	}

	private void rebuildRows() {
		for (Module m : Modules.all()) {
			if (m.showsInArrayList() && isListed(m) && rows.stream().noneMatch(row -> row.module == m)) {
				rows.add(new Row(m));
			}
		}
		Style style = font.is("Modern") ? MODERN : Style.EMPTY;
		for (Row row : rows) {
			row.listed = isListed(row.module);
			row.name = textColor.is("Verlauf") && !Modules.CLICK_GUI.rainbow.isOn() ? gradient(row.module.getTitle(), style)
				: Component.literal(row.module.getTitle()).withStyle(style);
			row.width = mc.font.width(row.name) + 10 + BAR_W;
		}
		rows.sort(Comparator.comparingInt((Row row) -> row.width).reversed().thenComparing(row -> row.module.getName()));
	}

	@Override
	protected boolean hiddenByCleanHud() {
		return true;
	}

	@Override
	protected void draw(GuiGraphicsExtractor g, int x, int y, float partialTicks) {
		Font mcFont = mc.font;
		if (builtModules != ModuleRunner.version() || builtSettings != Setting.version()) {
			builtModules = ModuleRunner.version();
			builtSettings = Setting.version();
			rebuildRows();
		}
		float seconds = HudRenderer.frameSeconds();
		for (int i = rows.size() - 1; i >= 0; i--) {
			Row row = rows.get(i);
			row.shown = Draw.approach(row.shown, row.listed ? 1f : 0f, seconds, 10f);
			if (!row.listed && row.shown <= 0.01f) {
				rows.remove(i);
			}
		}

		boolean right = rightSide();
		float rowY = y + MARGIN;
		// Liegt das Logo an derselben Stelle, beginnt die Liste darunter
		Watermark logo = Modules.WATERMARK;
		if (logo != null && logo.isEnabled()) {
			int logoX = logo.getX(g.guiWidth());
			int logoY = logo.getY(g.guiHeight());
			int logoBottom = logoY + logo.getHeight();
			if (x < logoX + logo.getWidth() && x + width > logoX && rowY >= logoY && rowY < logoBottom) {
				rowY = logoBottom;
			}
		}

		int edge = right ? x + width - MARGIN : x + MARGIN;
		int widest = 40;
		float firstY = rowY;
		QuadBatch batch = QuadBatch.begin();
		for (int i = 0; i < rows.size(); i++) {
			Row row = rows.get(i);
			float shown = row.shown;
			widest = Math.max(widest, row.width);
			int top = Math.round(rowY);
			rowY += ROW_H * shown;
			int bottom = Math.max(top, Math.round(rowY));
			int slide = Math.round((1f - shown) * 14);
			int x1 = right ? edge - row.width + slide : edge - slide;
			int x2 = x1 + row.width;
			int accent = accent(i);
			int bar = right ? x2 - BAR_W : x1;
			batch.fill(x1, top, x2, bottom, Theme.fade(Theme.withAlpha(Theme.PANEL, background.getInt() * 255 / 100), shown));
			batch.fill(bar, top, bar + BAR_W, bottom, Theme.fade(accent, shown));
		}
		batch.end(g);

		rowY = firstY;
		for (int i = 0; i < rows.size(); i++) {
			Row row = rows.get(i);
			float shown = row.shown;
			int top = Math.round(rowY);
			rowY += ROW_H * shown;
			int slide = Math.round((1f - shown) * 14);
			int x1 = right ? edge - row.width + slide : edge - slide;
			int accent = accent(i);
			int color = switch (textColor.get()) {
				case "Akzent", "Verlauf" -> accent;
				case "Welle" -> Theme.wave(i * 0.07f);
				default -> Theme.TEXT;
			};
			g.text(mcFont, row.name, right ? x1 + 5 : x1 + BAR_W + 5, top + 2, Theme.fade(color, shown),
				font.is("Minecraft"));
		}
		width = widest + MARGIN;
		height = Math.max(20, Math.round(rowY) + MARGIN - y);
	}
}
