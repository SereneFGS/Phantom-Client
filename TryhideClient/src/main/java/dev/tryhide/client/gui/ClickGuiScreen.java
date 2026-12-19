package dev.tryhide.client.gui;

import java.awt.Color;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import org.lwjgl.glfw.GLFW;

import com.google.gson.JsonObject;
import com.mojang.blaze3d.platform.InputConstants;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import dev.tryhide.client.TryhideClient;
import dev.tryhide.client.config.Config;
import dev.tryhide.client.module.Category;
import dev.tryhide.client.module.Module;
import dev.tryhide.client.module.Modules;
import dev.tryhide.client.modules.hud.HudModule;
import dev.tryhide.client.setting.BoolSetting;
import dev.tryhide.client.setting.ColorSetting;
import dev.tryhide.client.setting.ModeSetting;
import dev.tryhide.client.setting.NumberSetting;
import dev.tryhide.client.setting.Setting;

/**
 * ClickGUI im Stil von Vape: ein Panel pro Kategorie, Linksklick = an/aus,
 * Rechtsklick = Einstellungen, Mittelklick = Taste belegen.
 */
public class ClickGuiScreen extends Screen {
	private static final int W = 140;
	private static final int HEADER_H = 20;
	private static final int ROW_H = 16;
	private static final int SET_H = 14;
	private static final int NUM_H = 21;
	private static final int BAR_H = 8;
	/** Oberste Panel-Reihe. */
	private static final int TOP_Y = 30;
	/** Platz für Suche und Fußzeile am unteren Rand. */
	private static final int BOTTOM_SPACE = 46;

	// ---------------------------------------------------------------- Panel-Zustand (bleibt zwischen Öffnungen)

	private static final class Panel {
		final Category category;
		int x;
		int y;
		/** Gewünschte (gespeicherte) Position. x/y weichen ab, solange sie nicht auf den Bildschirm passt. */
		int homeX;
		int homeY;
		boolean collapsed;
		float open = 1f;
		float scroll;
		int visibleTop;
		int visibleBottom;

		Panel(Category category) {
			this.category = category;
			setHome(12, TOP_Y);
		}

		void setHome(int x, int y) {
			this.x = homeX = x;
			this.y = homeY = y;
		}
	}

	private static final Map<Category, Panel> PANEL_STATE = new EnumMap<>(Category.class);
	private static final List<Panel> ORDER = new ArrayList<>();
	/** Kategorien ohne gespeicherte Position (z. B. neu dazugekommen), die beim Öffnen eine freie Lücke bekommen. */
	private static final Set<Category> UNPLACED = EnumSet.noneOf(Category.class);

	private static void ensurePanels() {
		if (!ORDER.isEmpty()) {
			return;
		}
		for (Category c : Category.values()) {
			ORDER.add(PANEL_STATE.computeIfAbsent(c, Panel::new));
		}
	}

	/**
	 * Speichert nur Panels, die schon einen echten Platz haben. Wurde das ClickGUI noch nie geöffnet, ist die
	 * Bildschirmgröße unbekannt und es gibt noch keine Positionen.
	 */
	public static JsonObject savePanels() {
		ensurePanels();
		JsonObject obj = new JsonObject();
		if (!arranged) {
			return obj;
		}
		for (Panel p : ORDER) {
			if (UNPLACED.contains(p.category)) {
				continue;
			}
			JsonObject o = new JsonObject();
			o.addProperty("x", p.homeX);
			o.addProperty("y", p.homeY);
			o.addProperty("collapsed", p.collapsed);
			obj.add(p.category.name(), o);
		}
		return obj;
	}

	private static boolean arranged;

	/** Bei jedem Öffnen und jeder Änderung der Fenstergröße: sorgt dafür, dass alle Panels erreichbar sind. */
	private static void layoutPanels(int screenW, int screenH) {
		ensurePanels();
		if (!arranged) {
			arrange(screenW, screenH);
			return;
		}
		Set<Category> missing = EnumSet.noneOf(Category.class);
		missing.addAll(UNPLACED);
		for (Panel p : ORDER) {
			p.x = p.homeX;
			p.y = p.homeY;
			if (!isReachable(p, screenW, screenH)) {
				missing.add(p.category);
			}
		}
		placeInGaps(missing, screenW, screenH);
		for (Category c : UNPLACED) {
			Panel p = PANEL_STATE.get(c);
			p.setHome(p.x, p.y);
		}
		UNPLACED.clear();
	}

	/** Ist mindestens die halbe Kopfzeile zu sehen? So weit lassen sich Panels auch höchstens hinausziehen. */
	private static boolean isReachable(Panel p, int screenW, int screenH) {
		return p.x >= -W / 2 && p.x <= screenW - W / 2 && p.y >= 0 && p.y + HEADER_H <= screenH;
	}

	/**
	 * Ordnet alle Panels in Reihen an. Passen sie aufgeklappt nicht alle auf den Bildschirm, werden sie eingeklappt,
	 * damit jede Kopfzeile sichtbar ist.
	 */
	private static void arrange(int screenW, int screenH) {
		arranged = true;
		UNPLACED.clear();
		ORDER.sort(Comparator.comparing(p -> p.category));

		int columns = Math.max(1, (screenW - 10) / (W + 8));
		int rows = (ORDER.size() + columns - 1) / columns;
		int rowHeight = 0;
		for (Panel p : ORDER) {
			p.collapsed = false;
			p.scroll = 0;
			rowHeight = Math.max(rowHeight, estimatedHeight(p, TOP_Y, screenH) + 8);
		}
		if (rows > 1 && TOP_Y + rows * rowHeight > screenH - BOTTOM_SPACE) {
			rowHeight = HEADER_H + 8;
			for (Panel p : ORDER) {
				p.collapsed = true;
			}
		}
		for (int i = 0; i < ORDER.size(); i++) {
			ORDER.get(i).setHome(12 + i % columns * (W + 8), TOP_Y + i / columns * rowHeight);
		}
	}

	/**
	 * Setzt Panels in die erste freie Lücke, ohne die übrige Anordnung zu verändern. Sie kommen außerdem nach vorne,
	 * damit sie nie unter einem anderen Panel verschwinden.
	 */
	private static void placeInGaps(Set<Category> missing, int screenW, int screenH) {
		List<Panel> placed = new ArrayList<>();
		for (Panel p : ORDER) {
			if (!missing.contains(p.category)) {
				continue;
			}
			// Keine Lücke frei: versetzt übereinander, damit jede Kopfzeile sichtbar bleibt
			p.x = 12;
			p.y = TOP_Y + placed.size() * (HEADER_H + 2);
			search:
			for (int x = 12; x + W <= screenW - 6; x += W + 8) {
				for (int y = TOP_Y; y + HEADER_H <= screenH - BOTTOM_SPACE; y += 10) {
					if (isFree(p, x, y, screenH, missing)) {
						p.x = x;
						p.y = y;
						break search;
					}
				}
			}
			missing.remove(p.category);
			placed.add(p);
		}
		ORDER.removeAll(placed);
		ORDER.addAll(placed);
	}

	/** Ungefähre Höhe eines Panels (ohne aufgeklappte Einstellungen), so wie es gezeichnet wird. */
	private static int estimatedHeight(Panel p, int y, int screenH) {
		if (p.collapsed) {
			return HEADER_H + 3;
		}
		int content = Modules.byCategory(p.category).size() * ROW_H;
		return HEADER_H + Math.min(content, maxContentHeight(y, screenH)) + 3;
	}

	/**
	 * So hoch darf der Inhalt eines Panels höchstens werden: so viele Zeilen wie unter ClickGUI → Panel-Höhe
	 * eingestellt, aber nie über den unteren Bildschirmrand hinaus. Der Rest wird mit dem Mausrad gescrollt.
	 */
	private static int maxContentHeight(int y, int screenH) {
		int screenLimit = Math.max(ROW_H, screenH - (y + HEADER_H) - 24);
		int rows = Modules.CLICK_GUI != null ? Modules.CLICK_GUI.panelRows.getInt() : 8;
		return Math.min(screenLimit, Math.max(1, rows) * ROW_H);
	}

	private static boolean isFree(Panel self, int x, int y, int screenH, Set<Category> ignored) {
		int selfH = estimatedHeight(self, y, screenH);
		for (Panel q : ORDER) {
			if (q == self || ignored.contains(q.category)) {
				continue;
			}
			int qh = estimatedHeight(q, q.y, screenH);
			if (x < q.x + W + 6 && q.x < x + W + 6 && y < q.y + qh + 6 && q.y < y + selfH + 6) {
				return false;
			}
		}
		return true;
	}

	public static void loadPanels(JsonObject obj) {
		if (obj.isEmpty()) {
			return; // ClickGUI war noch nie offen, siehe savePanels
		}
		arranged = true;
		for (Category c : Category.values()) {
			if (!obj.has(c.name()) || !obj.get(c.name()).isJsonObject()) {
				UNPLACED.add(c);
				continue;
			}
			UNPLACED.remove(c);
			JsonObject o = obj.getAsJsonObject(c.name());
			Panel p = PANEL_STATE.computeIfAbsent(c, Panel::new);
			p.setHome(o.has("x") ? o.get("x").getAsInt() : p.homeX, o.has("y") ? o.get("y").getAsInt() : p.homeY);
			if (o.has("collapsed")) {
				p.collapsed = o.get("collapsed").getAsBoolean();
				p.open = p.collapsed ? 0f : 1f;
			}
		}
	}

	// ---------------------------------------------------------------- Hitboxen des letzten Frames

	private enum HitType {
		BLOCK, HEADER, MODULE, BOOL, NUMBER, MODE, COLOR, COLOR_BAR, KEY, SEARCH, RESET_PANELS, HUD
	}

	private record Hit(HitType type, int x1, int y1, int x2, int y2, Panel panel, Module module, Setting<?> setting,
		int channel) {
		boolean contains(double mx, double my) {
			return mx >= x1 && mx < x2 && my >= y1 && my < y2;
		}
	}

	private final List<Hit> hits = new ArrayList<>();

	// ---------------------------------------------------------------- Interaktionszustand

	private static final Set<Module> EXPANDED = new HashSet<>();
	private static final Set<ColorSetting> EXPANDED_COLORS = new HashSet<>();

	private final Map<Module, Float> expandAnim = new HashMap<>();
	private final Map<Object, Float> hoverAnim = new HashMap<>();
	private final Map<BoolSetting, Float> switchAnim = new HashMap<>();

	private Panel dragging;
	private int dragOffX;
	private int dragOffY;

	private HudModule draggingHud;
	private int hudOffX;
	private int hudOffY;

	private NumberSetting activeSlider;
	private ColorSetting activeColor;
	private int activeChannel;
	private int sliderX1;
	private int sliderX2;

	private Module binding;

	private String search = "";
	private boolean searchFocused;

	private final long openedAt = System.currentTimeMillis();
	private long lastFrame = System.nanoTime();
	private float openAnim;
	private String tooltip;

	public ClickGuiScreen() {
		super(Component.literal("Tryhide ClickGUI"));
		ensurePanels();
	}

	@Override
	protected void init() {
		super.init();
		layoutPanels(width, height);
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	@Override
	public void onClose() {
		Config.save();
		super.onClose();
	}

	// ---------------------------------------------------------------- Rendern

	@Override
	public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTicks) {
		if (Modules.CLICK_GUI == null || Modules.CLICK_GUI.dim.isOn()) {
			int a = Math.round(openAnim * 255);
			g.fillGradient(0, 0, width, height, Theme.withAlpha(0x000000, a * 0x70 / 255),
				Theme.withAlpha(0x05050A, a * 0xA8 / 255));
		}
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTicks) {
		long now = System.nanoTime();
		float dt = Math.min(0.1f, (now - lastFrame) / 1_000_000_000f);
		lastFrame = now;
		float speed = Math.min(1f, dt * 14f);
		openAnim = Math.min(1f, (System.currentTimeMillis() - openedAt) / 180f);
		float ease = 1f - (1f - openAnim) * (1f - openAnim);

		hits.clear();
		tooltip = null;
		updateDrags(mouseX, mouseY);

		drawHudOutlines(g, mouseX, mouseY);
		g.guiRenderState.up();

		int slide = Math.round((1f - ease) * -14f);
		for (Panel p : ORDER) {
			p.open += ((p.collapsed ? 0f : 1f) - p.open) * speed;
			if (Math.abs((p.collapsed ? 0f : 1f) - p.open) < 0.002f) {
				p.open = p.collapsed ? 0f : 1f;
			}
			drawPanel(g, p, mouseX, mouseY, slide, speed);
			g.guiRenderState.up();
		}

		drawSearch(g, mouseX, mouseY);
		drawFooter(g);
		g.guiRenderState.up();
		drawTooltip(g, mouseX, mouseY);
	}

	private static String categoryIcon(Category c) {
		return switch (c) {
			case COMBAT -> "\u2694";
			case RENDER -> "\u25C9";
			case MOVEMENT -> "\u27A4";
			case PLAYER -> "\u263A";
			case UTILITY -> "\u2699";
			case HUD -> "\u25A4";
			case CLIENT -> "\u2726";
		};
	}

	/** Waagerechter Farbverlauf aus schmalen Streifen. */
	private static void hGradient(GuiGraphicsExtractor g, int x1, int y1, int x2, int y2, int left, int right) {
		int w = x2 - x1;
		if (w <= 0) {
			return;
		}
		int step = 4;
		for (int i = 0; i < w; i += step) {
			float t = i / (float) Math.max(1, w - 1);
			g.fill(x1 + i, y1, Math.min(x2, x1 + i + step), y2, Theme.mix(left, right, t));
		}
	}

	/** Rechteck mit 2 px runden Ecken. */
	private static void roundRect(GuiGraphicsExtractor g, int x1, int y1, int x2, int y2, int color) {
		if (y2 - y1 < 4 || x2 - x1 < 4) {
			g.fill(x1, y1, x2, y2, color);
			return;
		}
		g.fill(x1 + 2, y1, x2 - 2, y1 + 1, color);
		g.fill(x1 + 1, y1 + 1, x2 - 1, y1 + 2, color);
		g.fill(x1, y1 + 2, x2, y2 - 2, color);
		g.fill(x1 + 1, y2 - 2, x2 - 1, y2 - 1, color);
		g.fill(x1 + 2, y2 - 1, x2 - 2, y2, color);
	}

	/** Unterer Abschluss eines Panels mit runden Ecken. */
	private static void bottomCap(GuiGraphicsExtractor g, int x, int y, int color) {
		g.fill(x, y, x + W, y + 1, color);
		g.fill(x + 1, y + 1, x + W - 1, y + 2, color);
		g.fill(x + 2, y + 2, x + W - 2, y + 3, color);
	}

	private List<Module> visibleModules(Category c) {
		List<Module> list = new ArrayList<>();
		String q = search.toLowerCase(Locale.ROOT).trim();
		for (Module m : Modules.byCategory(c)) {
			if (q.isEmpty() || m.getName().toLowerCase(Locale.ROOT).contains(q)) {
				list.add(m);
			}
		}
		return list;
	}

	private int settingHeight(Setting<?> s) {
		if (s instanceof NumberSetting) {
			return NUM_H;
		}
		if (s instanceof ColorSetting c && EXPANDED_COLORS.contains(c)) {
			return SET_H + 4 * (BAR_H + 3) + 3;
		}
		return SET_H;
	}

	private int settingsBlockHeight(Module m) {
		int h = 0;
		for (Setting<?> s : m.getSettings()) {
			if (s.isVisible()) {
				h += settingHeight(s);
			}
		}
		return h + SET_H + 3;
	}

	private void drawPanel(GuiGraphicsExtractor g, Panel p, int mx, int my, int slide, float speed) {
		List<Module> modules = visibleModules(p.category);
		if (modules.isEmpty() && !search.isBlank()) {
			return;
		}
		Font font = this.font;
		float fade = openAnim;
		int x = p.x;
		int y = p.y + slide;
		int accent = Theme.accent(p.category.ordinal() * 0.12f);

		// Inhaltshöhe berechnen
		int content = 0;
		for (Module m : modules) {
			float e = expandAnim.getOrDefault(m, 0f);
			float target = EXPANDED.contains(m) ? 1f : 0f;
			e += (target - e) * speed;
			if (Math.abs(target - e) < 0.002f) {
				e = target;
			}
			expandAnim.put(m, e);
			content += ROW_H + Math.round(settingsBlockHeight(m) * e);
		}

		int maxVisible = maxContentHeight(y, height);
		int visible = Math.min(content, maxVisible);
		visible = Math.round(visible * p.open);
		float maxScroll = Math.max(0, content - maxVisible);
		p.scroll = Math.clamp(p.scroll, 0, maxScroll);

		// Weicher Schatten (mehrere Lagen) + Klick-Blocker für die ganze Fläche
		int panelBottom = y + HEADER_H + visible + 3;
		for (int i = 4; i >= 1; i--) {
			roundRect(g, x - i, y - i + 2, x + W + i, panelBottom + i, Theme.fade(0x14000000, fade));
		}
		hits.add(new Hit(HitType.BLOCK, x, y, x + W, y + HEADER_H + visible + 2, p, null, null, 0));

		// Kopfzeile mit abgerundeten Ecken oben
		g.fill(x + 2, y, x + W - 2, y + 1, Theme.fade(0xFF1C1C23, fade));
		g.fill(x + 1, y + 1, x + W - 1, y + 2, Theme.fade(0xFF1C1C23, fade));
		g.fillGradient(x, y + 2, x + W, y + HEADER_H, Theme.fade(0xFF1C1C23, fade), Theme.fade(Theme.HEADER, fade));
		hGradient(g, x, y + HEADER_H - 1, x + W, y + HEADER_H, Theme.fade(accent, fade),
			Theme.fade(Theme.accentSecondary(p.category.ordinal() * 0.12f), fade));
		String icon = categoryIcon(p.category);
		g.text(font, icon, x + 7, y + 6, Theme.fade(accent, fade), true);
		g.text(font, p.category.getDisplayName(), x + 9 + font.width(icon), y + 6, Theme.fade(Theme.TEXT, fade), true);
		String count = Integer.toString(modules.size());
		g.text(font, count, x + W - 8 - font.width(count), y + 6, Theme.fade(Theme.TEXT_MUTED, fade), false);
		hits.add(new Hit(HitType.HEADER, x, y, x + W, y + HEADER_H, p, null, null, 0));

		int top = y + HEADER_H;
		int bottom = top + visible;
		p.visibleTop = top;
		p.visibleBottom = bottom;
		if (visible <= 0) {
			bottomCap(g, x, top, Theme.fade(Theme.PANEL, fade));
			return;
		}

		g.fill(x, top, x + W, bottom, Theme.fade(Theme.PANEL, fade));
		g.enableScissor(x, top, x + W, bottom);

		int cy = top - Math.round(p.scroll);
		for (Module m : modules) {
			cy = drawModule(g, p, m, x, cy, top, bottom, mx, my, speed, fade);
		}

		g.disableScissor();

		// Abschluss unten mit runden Ecken
		bottomCap(g, x, bottom, Theme.fade(Theme.PANEL, fade));

		// Scrollbalken
		if (maxScroll > 0) {
			float frac = visible / (float) content;
			int barH = Math.max(10, Math.round(visible * frac));
			int barY = top + Math.round((visible - barH) * (p.scroll / maxScroll));
			g.fill(x + W - 3, top, x + W - 1, bottom, Theme.fade(0x30FFFFFF, fade));
			g.fill(x + W - 3, barY, x + W - 1, barY + barH, Theme.fade(Theme.withAlpha(accent, 0xC0), fade));
		}
	}

	private boolean inView(int y1, int y2, int top, int bottom) {
		return y2 > top && y1 < bottom;
	}

	private void addHit(Hit hit, int top, int bottom) {
		int y1 = Math.max(hit.y1(), top);
		int y2 = Math.min(hit.y2(), bottom);
		if (y2 > y1) {
			hits.add(new Hit(hit.type(), hit.x1(), y1, hit.x2(), y2, hit.panel(), hit.module(), hit.setting(),
				hit.channel()));
		}
	}

	private float hover(Object key, boolean hovered, float speed) {
		float h = hoverAnim.getOrDefault(key, 0f);
		h += ((hovered ? 1f : 0f) - h) * speed;
		hoverAnim.put(key, h);
		return h;
	}

	private int drawModule(GuiGraphicsExtractor g, Panel p, Module m, int x, int cy, int top, int bottom, int mx, int my,
		float speed, float fade) {
		Font font = this.font;
		boolean hovered = mx >= x && mx < x + W && my >= Math.max(cy, top) && my < Math.min(cy + ROW_H, bottom);
		float h = hover(m, hovered, speed);
		int accent = Theme.accent((cy - top) * 0.004f + p.category.ordinal() * 0.12f);

		if (inView(cy, cy + ROW_H, top, bottom)) {
			if (m.isEnabled()) {
				int strong = Theme.fade(Theme.withAlpha(accent, 0x58 + Math.round(h * 0x20)), fade);
				int weak = Theme.fade(Theme.withAlpha(accent, 0x10 + Math.round(h * 0x10)), fade);
				hGradient(g, x, cy, x + W, cy + ROW_H, strong, weak);
				g.fill(x, cy, x + 2, cy + ROW_H, Theme.fade(accent, fade));
			} else if (h > 0.01f) {
				g.fill(x, cy, x + W, cy + ROW_H, Theme.fade(Theme.withAlpha(0xFFFFFF, Math.round(h * 0x14)), fade));
			}

			int nameColor = m.isEnabled() ? Theme.TEXT : Theme.mix(Theme.TEXT_DIM, Theme.TEXT, h);
			g.text(font, m.getName(), x + 8 + Math.round(h * 2), cy + 4, Theme.fade(nameColor, fade), m.isEnabled());

			String right;
			if (binding == m) {
				right = "...";
			} else if (m.getKey() >= 0) {
				right = keyName(m.getKey());
			} else {
				right = hasVisibleSettings(m) ? (EXPANDED.contains(m) ? "-" : "+") : "";
			}
			if (!right.isEmpty()) {
				g.text(font, right, x + W - 7 - font.width(right), cy + 4, Theme.fade(Theme.TEXT_MUTED, fade), false);
			}
			addHit(new Hit(HitType.MODULE, x, cy, x + W, cy + ROW_H, p, m, null, 0), top, bottom);
			if (hovered) {
				tooltip = m.getDescription();
			}
		}
		cy += ROW_H;

		float e = expandAnim.getOrDefault(m, 0f);
		if (e <= 0.001f) {
			return cy;
		}
		int full = settingsBlockHeight(m);
		int shown = Math.round(full * e);
		int sTop = Math.max(cy, top);
		int sBottom = Math.min(cy + shown, bottom);
		if (sBottom > sTop) {
			g.fill(x, sTop, x + W, sBottom, Theme.fade(Theme.SETTINGS_BG, fade));
			g.fill(x + 3, sTop, x + 4, sBottom, Theme.fade(Theme.withAlpha(accent, 0x70), fade));
			g.enableScissor(x, sTop, x + W, sBottom);
			int sy = cy + 1;
			for (Setting<?> s : m.getSettings()) {
				if (!s.isVisible()) {
					continue;
				}
				int sh = settingHeight(s);
				if (inView(sy, sy + sh, sTop, sBottom)) {
					drawSetting(g, p, m, s, x, sy, sTop, sBottom, mx, my, speed, fade, accent);
				}
				sy += sh;
			}
			drawKeyRow(g, p, m, x, sy, sTop, sBottom, mx, my, fade);
			g.disableScissor();
		}
		return cy + shown;
	}

	private boolean hasVisibleSettings(Module m) {
		for (Setting<?> s : m.getSettings()) {
			if (s.isVisible()) {
				return true;
			}
		}
		return false;
	}

	private String fit(String text, int maxWidth) {
		if (font.width(text) <= maxWidth) {
			return text;
		}
		String ell = "..";
		int end = text.length();
		while (end > 0 && font.width(text.substring(0, end) + ell) > maxWidth) {
			end--;
		}
		return text.substring(0, end) + ell;
	}

	private void drawSetting(GuiGraphicsExtractor g, Panel p, Module m, Setting<?> s, int x, int sy, int top,
		int bottom, int mx, int my, float speed, float fade, int accent) {
		Font font = this.font;
		int lx = x + 10;
		int rx = x + W - 8;
		boolean hovered = mx >= x && mx < x + W && my >= Math.max(sy, top) && my < Math.min(sy + settingHeight(s), bottom);
		if (hovered && s.getDescription() != null && !s.getDescription().isEmpty()) {
			tooltip = s.getDescription();
		}
		int labelColor = Theme.fade(hovered ? Theme.TEXT : Theme.TEXT_DIM, fade);

		if (s instanceof BoolSetting b) {
			float a = switchAnim.getOrDefault(b, b.isOn() ? 1f : 0f);
			a += ((b.isOn() ? 1f : 0f) - a) * speed;
			switchAnim.put(b, a);
			int tw = 16;
			int th = 8;
			int tx = rx - tw;
			int ty = sy + (SET_H - th) / 2;
			g.text(font, fit(b.getName(), tx - lx - 4), lx, sy + 3, labelColor, false);
			g.fill(tx, ty, tx + tw, ty + th, Theme.fade(Theme.mix(Theme.TRACK, accent, a), fade));
			int kx = tx + 1 + Math.round(a * (tw - 8));
			g.fill(kx, ty + 1, kx + 6, ty + th - 1, Theme.fade(0xFFF5F5F8, fade));
			addHit(new Hit(HitType.BOOL, x, sy, x + W, sy + SET_H, p, m, s, 0), top, bottom);
			return;
		}

		if (s instanceof NumberSetting n) {
			String value = n.getDisplay();
			int vw = font.width(value);
			g.text(font, fit(n.getName(), rx - lx - vw - 6), lx, sy + 3, labelColor, false);
			g.text(font, value, rx - vw, sy + 3, Theme.fade(Theme.TEXT, fade), false);
			int bx1 = lx;
			int bx2 = rx;
			int by = sy + 14;
			g.fill(bx1, by, bx2, by + 3, Theme.fade(Theme.TRACK, fade));
			int fx = bx1 + Math.round((float) n.getPercent() * (bx2 - bx1));
			g.fillGradient(bx1, by, fx, by + 3, Theme.fade(accent, fade), Theme.fade(Theme.mix(accent, 0xFF000000, 0.25f), fade));
			g.fill(fx - 1, by - 1, fx + 2, by + 4, Theme.fade(0xFFF5F5F8, fade));
			addHit(new Hit(HitType.NUMBER, bx1 - 3, sy, bx2 + 3, sy + NUM_H, p, m, s, 0), top, bottom);
			if (activeSlider == n) {
				sliderX1 = bx1;
				sliderX2 = bx2;
			}
			return;
		}

		if (s instanceof ModeSetting mode) {
			String value = mode.get();
			int vw = font.width(value);
			g.text(font, fit(mode.getName(), rx - lx - vw - 6), lx, sy + 3, labelColor, false);
			g.text(font, value, rx - vw, sy + 3, Theme.fade(accent, fade), false);
			addHit(new Hit(HitType.MODE, x, sy, x + W, sy + SET_H, p, m, s, 0), top, bottom);
			return;
		}

		if (s instanceof ColorSetting c) {
			int pw = 14;
			int px = rx - pw;
			g.text(font, fit(c.getName(), px - lx - 4), lx, sy + 3, labelColor, false);
			g.fill(px - 1, sy + 2, px + pw + 1, sy + SET_H - 2, Theme.fade(Theme.OUTLINE, fade));
			g.fill(px, sy + 3, px + pw, sy + SET_H - 3, Theme.fade(0xFF000000 | c.getRgb(), fade));
			addHit(new Hit(HitType.COLOR, x, sy, x + W, sy + SET_H, p, m, s, 0), top, bottom);
			if (!EXPANDED_COLORS.contains(c)) {
				return;
			}
			int by = sy + SET_H;
			int bx1 = lx;
			int bx2 = rx;
			for (int ch = 0; ch < 4; ch++) {
				drawColorBar(g, c, ch, bx1, by, bx2, by + BAR_H, fade);
				addHit(new Hit(HitType.COLOR_BAR, bx1 - 2, by - 1, bx2 + 2, by + BAR_H + 1, p, m, s, ch), top, bottom);
				if (activeColor == c && activeChannel == ch) {
					sliderX1 = bx1;
					sliderX2 = bx2;
				}
				by += BAR_H + 3;
			}
		}
	}

	private void drawColorBar(GuiGraphicsExtractor g, ColorSetting c, int channel, int x1, int y1, int x2, int y2,
		float fade) {
		int w = x2 - x1;
		int step = 2;
		for (int i = 0; i < w; i += step) {
			float t = i / (float) w;
			int color = switch (channel) {
				case 0 -> Color.HSBtoRGB(t, 1f, 1f);
				case 1 -> Color.HSBtoRGB(c.getHue(), t, c.getBrightness());
				case 2 -> Color.HSBtoRGB(c.getHue(), c.getSaturation(), t);
				default -> Theme.mix(0xFF202024, 0xFF000000 | c.getRgb(), t);
			};
			g.fill(x1 + i, y1, Math.min(x2, x1 + i + step), y2, Theme.fade(0xFF000000 | color, fade));
		}
		float value = switch (channel) {
			case 0 -> c.getHue();
			case 1 -> c.getSaturation();
			case 2 -> c.getBrightness();
			default -> c.getAlpha() / 255f;
		};
		int ix = x1 + Math.round(value * (w - 1));
		g.fill(ix - 1, y1 - 1, ix + 2, y2 + 1, Theme.fade(0xFF000000, fade));
		g.fill(ix, y1 - 1, ix + 1, y2 + 1, Theme.fade(0xFFFFFFFF, fade));
	}

	private void drawKeyRow(GuiGraphicsExtractor g, Panel p, Module m, int x, int sy, int top, int bottom, int mx,
		int my, float fade) {
		Font font = this.font;
		int lx = x + 10;
		int rx = x + W - 8;
		boolean hovered = mx >= x && mx < x + W && my >= Math.max(sy, top) && my < Math.min(sy + SET_H, bottom);
		String value = binding == m ? "Drücke Taste..." : (m.getKey() >= 0 ? keyName(m.getKey()) : "Keine");
		int vw = font.width(value);
		String label = m.isHoldKey() ? "Taste (halten)" : "Taste";
		g.text(font, label, lx, sy + 3, Theme.fade(hovered ? Theme.TEXT : Theme.TEXT_DIM, fade), false);
		g.text(font, value, rx - vw, sy + 3,
			Theme.fade(binding == m ? Theme.accent() : Theme.TEXT_MUTED, fade), false);
		addHit(new Hit(HitType.KEY, x, sy, x + W, sy + SET_H, p, m, null, 0), top, bottom);
		if (hovered) {
			tooltip = "Klicken, dann Taste drücken. Entf = keine Taste, Esc = abbrechen.";
		}
	}

	private void drawHudOutlines(GuiGraphicsExtractor g, int mx, int my) {
		for (Module m : Modules.byCategory(Category.HUD)) {
			if (!(m instanceof HudModule hud) || !hud.isEnabled()) {
				continue;
			}
			int hx = hud.getX(width);
			int hy = hud.getY(height);
			int hw = hud.getWidth();
			int hh = hud.getHeight();
			boolean hovered = mx >= hx && mx < hx + hw && my >= hy && my < hy + hh;
			int c = (hovered || draggingHud == hud) ? Theme.accent() : 0x50FFFFFF;
			g.fill(hx, hy, hx + hw, hy + 1, c);
			g.fill(hx, hy + hh - 1, hx + hw, hy + hh, c);
			g.fill(hx, hy, hx + 1, hy + hh, c);
			g.fill(hx + hw - 1, hy, hx + hw, hy + hh, c);
			if (hovered && draggingHud == null) {
				tooltip = hud.getName() + " – ziehen zum Verschieben";
			}
			hits.add(new Hit(HitType.HUD, hx, hy, hx + hw, hy + hh, null, hud, null, 0));
		}
	}

	private void drawSearch(GuiGraphicsExtractor g, int mx, int my) {
		Font font = this.font;
		int w = 170;
		int h = 16;
		int x = (width - w) / 2;
		int y = height - 40;
		float fade = openAnim;
		int accent = Theme.accent();
		g.fill(x, y, x + w, y + h, Theme.fade(0xE0101014, fade));
		g.fill(x, y + h - 1, x + w, y + h, Theme.fade(searchFocused ? accent : Theme.TRACK, fade));
		String text;
		int color;
		if (search.isEmpty() && !searchFocused) {
			text = "Suchen...";
			color = Theme.TEXT_MUTED;
		} else {
			boolean caret = searchFocused && (System.currentTimeMillis() / 500) % 2 == 0;
			text = search + (caret ? "_" : "");
			color = Theme.TEXT;
		}
		g.text(font, text, x + 6, y + 4, Theme.fade(color, fade), false);
		hits.add(new Hit(HitType.SEARCH, x, y, x + w, y + h, null, null, null, 0));
		drawResetButton(g, x + w + 6, y, h, mx, my);
	}

	/** Knopf rechts neben der Suche: alle Panels neu anordnen. Auf schmalen Bildschirmen nur ein Symbol. */
	private void drawResetButton(GuiGraphicsExtractor g, int x, int y, int h, int mx, int my) {
		String label = "Panels zurücksetzen";
		if (x + font.width(label) + 12 > width - 4) {
			label = "\u21BA";
		}
		int w = font.width(label) + 12;
		boolean hovered = mx >= x && mx < x + w && my >= y && my < y + h;
		g.fill(x, y, x + w, y + h, Theme.fade(0xE0101014, openAnim));
		g.fill(x, y + h - 1, x + w, y + h, Theme.fade(hovered ? Theme.accent() : Theme.TRACK, openAnim));
		g.text(font, label, x + 6, y + 4, Theme.fade(hovered ? Theme.TEXT : Theme.TEXT_MUTED, openAnim), false);
		hits.add(new Hit(HitType.RESET_PANELS, x, y, x + w, y + h, null, null, null, 0));
		if (hovered) {
			tooltip = "Ordnet alle Panels neu an, sodass jedes sichtbar ist.";
		}
	}

	private void drawFooter(GuiGraphicsExtractor g) {
		Font font = this.font;
		float fade = openAnim;
		String brand = TryhideClient.NAME + " " + TryhideClient.VERSION;
		int bx = width - font.width(brand) - 6;
		int cx = bx;
		for (int i = 0; i < brand.length(); i++) {
			String ch = String.valueOf(brand.charAt(i));
			g.text(font, ch, cx, height - 12, Theme.fade(Theme.wave(i * 0.06f), fade), true);
			cx += font.width(ch);
		}
		String hint = "Links: an/aus  •  Rechts: Optionen  •  Mitte: Taste";
		g.text(font, hint, 6, height - 12, Theme.fade(Theme.TEXT_MUTED, fade), false);
	}

	private void drawTooltip(GuiGraphicsExtractor g, int mx, int my) {
		if (tooltip == null || tooltip.isEmpty() || Modules.CLICK_GUI == null || !Modules.CLICK_GUI.descriptions.isOn()) {
			return;
		}
		if (dragging != null || draggingHud != null || activeSlider != null || activeColor != null) {
			return;
		}
		Font font = this.font;
		int w = font.width(tooltip) + 10;
		int x = Math.min(mx + 10, width - w - 2);
		int y = my + 12;
		if (y + 14 > height) {
			y = my - 16;
		}
		g.fill(x, y, x + w, y + 14, 0xF0101014);
		g.fill(x, y, x + 1, y + 14, Theme.accent());
		g.text(font, tooltip, x + 5, y + 3, Theme.TEXT, false);
	}

	private static String keyName(int key) {
		String special = switch (key) {
			case GLFW.GLFW_KEY_RIGHT_SHIFT -> "RSHIFT";
			case GLFW.GLFW_KEY_LEFT_SHIFT -> "LSHIFT";
			case GLFW.GLFW_KEY_RIGHT_CONTROL -> "RCTRL";
			case GLFW.GLFW_KEY_LEFT_CONTROL -> "LCTRL";
			case GLFW.GLFW_KEY_RIGHT_ALT -> "RALT";
			case GLFW.GLFW_KEY_LEFT_ALT -> "LALT";
			case GLFW.GLFW_KEY_TAB -> "TAB";
			case GLFW.GLFW_KEY_CAPS_LOCK -> "CAPS";
			case GLFW.GLFW_KEY_SPACE -> "SPACE";
			case GLFW.GLFW_KEY_INSERT -> "INS";
			case GLFW.GLFW_KEY_HOME -> "HOME";
			case GLFW.GLFW_KEY_END -> "END";
			case GLFW.GLFW_KEY_PAGE_UP -> "PGUP";
			case GLFW.GLFW_KEY_PAGE_DOWN -> "PGDN";
			default -> null;
		};
		if (special != null) {
			return special;
		}
		String name = InputConstants.Type.KEYSYM.getOrCreate(key).getDisplayName().getString().toUpperCase(Locale.ROOT);
		return name.length() > 8 ? name.substring(0, 8) : name;
	}

	// ---------------------------------------------------------------- Ziehen

	private void updateDrags(int mx, int my) {
		if (dragging != null) {
			dragging.setHome(Math.clamp(mx - dragOffX, -W / 2, width - W / 2),
				Math.clamp(my - dragOffY, 0, height - HEADER_H));
		}
		if (draggingHud != null) {
			draggingHud.setPixelPos(mx - hudOffX, my - hudOffY, width, height);
		}
		if (activeSlider != null && sliderX2 > sliderX1) {
			activeSlider.setPercent((mx - sliderX1) / (double) (sliderX2 - sliderX1));
		}
		if (activeColor != null && sliderX2 > sliderX1) {
			float t = (float) Math.clamp((mx - sliderX1) / (double) (sliderX2 - sliderX1), 0, 1);
			switch (activeChannel) {
				case 0 -> activeColor.setHue(t);
				case 1 -> activeColor.setSaturation(t);
				case 2 -> activeColor.setBrightness(t);
				default -> activeColor.setAlpha(Math.round(t * 255));
			}
		}
	}

	// ---------------------------------------------------------------- Eingaben

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		double mx = event.x();
		double my = event.y();
		int button = event.button();

		if (binding != null) {
			binding = null;
		}
		searchFocused = false;

		for (int i = hits.size() - 1; i >= 0; i--) {
			Hit hit = hits.get(i);
			if (!hit.contains(mx, my)) {
				continue;
			}
			handleClick(hit, mx, my, button);
			return true;
		}
		return super.mouseClicked(event, doubleClick);
	}

	private void bringToFront(Panel p) {
		if (p != null && ORDER.remove(p)) {
			ORDER.add(p);
		}
	}

	private void handleClick(Hit hit, double mx, double my, int button) {
		bringToFront(hit.panel());
		switch (hit.type()) {
			case BLOCK -> {
			}
			case HEADER -> {
				if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
					dragging = hit.panel();
					dragOffX = (int) mx - hit.panel().x;
					dragOffY = (int) my - hit.panel().y;
				} else if (button == GLFW.GLFW_MOUSE_BUTTON_RIGHT) {
					Panel panel = hit.panel();
					panel.collapsed = !panel.collapsed;
					// "Nur ein Panel offen": beim Aufklappen alle anderen zuklappen.
					if (!panel.collapsed && Modules.CLICK_GUI != null && Modules.CLICK_GUI.singlePanel.isOn()) {
						for (Panel other : ORDER) {
							if (other != panel) {
								other.collapsed = true;
							}
						}
					}
				}
			}
			case MODULE -> {
				Module m = hit.module();
				if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
					m.toggle();
				} else if (button == GLFW.GLFW_MOUSE_BUTTON_RIGHT) {
					if (!EXPANDED.remove(m)) {
						EXPANDED.add(m);
					}
				} else if (button == GLFW.GLFW_MOUSE_BUTTON_MIDDLE) {
					binding = m;
				}
			}
			case BOOL -> ((BoolSetting) hit.setting()).toggle();
			case NUMBER -> {
				NumberSetting n = (NumberSetting) hit.setting();
				if (button == GLFW.GLFW_MOUSE_BUTTON_RIGHT) {
					n.reset();
				} else {
					activeSlider = n;
					int bx1 = hit.x1() + 3;
					int bx2 = hit.x2() - 3;
					sliderX1 = bx1;
					sliderX2 = bx2;
					n.setPercent((mx - bx1) / (double) (bx2 - bx1));
				}
			}
			case MODE -> ((ModeSetting) hit.setting()).cycle(button != GLFW.GLFW_MOUSE_BUTTON_RIGHT);
			case COLOR -> {
				ColorSetting c = (ColorSetting) hit.setting();
				if (button == GLFW.GLFW_MOUSE_BUTTON_RIGHT) {
					c.reset();
				} else if (!EXPANDED_COLORS.remove(c)) {
					EXPANDED_COLORS.add(c);
				}
			}
			case COLOR_BAR -> {
				activeColor = (ColorSetting) hit.setting();
				activeChannel = hit.channel();
				sliderX1 = hit.x1() + 2;
				sliderX2 = hit.x2() - 2;
				updateDrags((int) mx, (int) my);
			}
			case KEY -> binding = hit.module();
			case SEARCH -> searchFocused = true;
			case RESET_PANELS -> arrange(width, height);
			case HUD -> {
				if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT && hit.module() instanceof HudModule hud) {
					draggingHud = hud;
					hudOffX = (int) mx - hud.getX(width);
					hudOffY = (int) my - hud.getY(height);
				}
			}
		}
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent event) {
		dragging = null;
		draggingHud = null;
		activeSlider = null;
		activeColor = null;
		return super.mouseReleased(event);
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
		for (int i = ORDER.size() - 1; i >= 0; i--) {
			Panel p = ORDER.get(i);
			if (mouseX >= p.x && mouseX < p.x + W && mouseY >= p.visibleTop && mouseY < p.visibleBottom) {
				p.scroll -= (float) verticalAmount * ROW_H; // eine Modul-Zeile pro Raste
				return true;
			}
		}
		return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		int key = event.key();

		if (binding != null) {
			if (key == GLFW.GLFW_KEY_ESCAPE) {
				binding = null;
			} else if (key == GLFW.GLFW_KEY_DELETE || key == GLFW.GLFW_KEY_BACKSPACE) {
				binding.setKey(-1);
				binding = null;
			} else {
				binding.setKey(key);
				binding = null;
			}
			return true;
		}

		if (searchFocused || !search.isEmpty()) {
			if (key == GLFW.GLFW_KEY_BACKSPACE) {
				if (!search.isEmpty()) {
					search = search.substring(0, search.length() - 1);
				}
				return true;
			}
			if (key == GLFW.GLFW_KEY_ESCAPE && !search.isEmpty()) {
				search = "";
				searchFocused = false;
				return true;
			}
			if (key == GLFW.GLFW_KEY_ENTER) {
				searchFocused = false;
				return true;
			}
		}

		if (!searchFocused && Modules.CLICK_GUI != null && key == Modules.CLICK_GUI.getKey()) {
			onClose();
			return true;
		}
		return super.keyPressed(event);
	}

	@Override
	public boolean charTyped(CharacterEvent event) {
		if (binding != null) {
			return true;
		}
		String s = event.codepointAsString();
		if (s == null || s.isEmpty() || s.charAt(0) < 32) {
			return false;
		}
		if (search.length() < 24) {
			search += s;
		}
		searchFocused = true;
		return true;
	}
}
