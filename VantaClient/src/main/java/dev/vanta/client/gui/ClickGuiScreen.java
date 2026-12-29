package dev.vanta.client.gui;

import java.awt.Color;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import org.lwjgl.glfw.GLFW;

import com.google.gson.JsonObject;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import dev.vanta.client.VantaClient;
import dev.vanta.client.config.Config;
import dev.vanta.client.module.Category;
import dev.vanta.client.module.Module;
import dev.vanta.client.module.Modules;
import dev.vanta.client.setting.BoolSetting;
import dev.vanta.client.setting.ColorSetting;
import dev.vanta.client.setting.ListSetting;
import dev.vanta.client.setting.ModeSetting;
import dev.vanta.client.setting.NumberSetting;
import dev.vanta.client.setting.Setting;
import dev.vanta.client.modules.client.Performance;
import dev.vanta.client.util.KeyConflicts;
import dev.vanta.client.util.KeyNames;
import dev.vanta.client.util.Lang;

/**
 * ClickGUI: ein Panel pro Kategorie. Linksklick = an/aus, Rechtsklick = Einstellungen, Mittelklick = Taste belegen,
 * Stern = Favorit.
 *
 * Das Menü hat eine eigene Skalierung, unabhängig von der GUI-Größe in den Minecraft-Optionen. Alle Koordinaten in
 * dieser Klasse (viewW, viewH, Panels, Hitboxen, Maus) sind deshalb Menü-Pixel, siehe {@link #updateScale()}.
 */
public class ClickGuiScreen extends Screen {
	private static final int W = 128;
	private static final int GAP = 6;
	private static final int HEADER_H = 22;
	private static final int ROW_H = 16;
	private static final int SET_H = 14;
	private static final int NUM_H = 21;
	private static final int BAR_H = 8;
	private static final int OPTION_H = 13;
	/** Freier Rand unter der letzten Zeile eines Panels. */
	private static final int FOOT_H = 4;
	private static final int RADIUS = 7;
	private static final int FAVORITE = 0xFFFFC83D;
	private static final int LEFT = 8;
	/** Oberste Panel-Reihe, darüber steht das Logo. */
	private static final int TOP_Y = 40;
	private static final int LOGO_SIZE = 30;
	/** Platz für Suche und Fußzeile am unteren Rand. */
	private static final int BOTTOM_SPACE = 46;

	// ---------------------------------------------------------------- Panel-Zustand (bleibt zwischen Öffnungen)

	private static final class Panel {
		final String id;
		/** null beim Panel "Favoriten". */
		final Category category;
		int x;
		int y;
		/** Gewünschte (gespeicherte) Position. x/y weichen ab, solange sie nicht auf den Bildschirm passt. */
		int homeX;
		int homeY;
		boolean collapsed;
		float open = 1f;
		float scroll;
		/** Angezeigter Scrollstand, läuft scroll weich hinterher. */
		float shownScroll;
		final ScrollBar bar = new ScrollBar();
		float hover;
		int visibleTop;
		int visibleBottom;

		Panel(Category category) {
			this.id = category == null ? "FAVORITES" : category.name();
			this.category = category;
			setHome(LEFT, TOP_Y);
		}

		void setHome(int x, int y) {
			this.x = homeX = x;
			this.y = homeY = y;
		}

		String title() {
			return category == null ? Lang.tr("Favoriten") : category.getDisplayName();
		}

		List<Module> modules() {
			return category == null ? Modules.favorites() : Modules.byCategory(category);
		}

		/** Versatz der Akzentfarbe, damit der Regenbogen durch die Panels läuft. */
		float tint() {
			return DEFAULT_ORDER.indexOf(this) * 0.12f;
		}
	}

	private static final Map<String, Panel> PANELS = new LinkedHashMap<>();
	private static final List<Panel> DEFAULT_ORDER = new ArrayList<>();
	/** Zeichenreihenfolge: das letzte Panel liegt oben. */
	private static final List<Panel> ORDER = new ArrayList<>();
	/** Panels ohne gespeicherte Position (z. B. neu dazugekommen), die beim Öffnen eine freie Lücke bekommen. */
	private static final Set<Panel> UNPLACED = new HashSet<>();

	private static void addPanel(Panel panel) {
		PANELS.put(panel.id, panel);
		DEFAULT_ORDER.add(panel);
		ORDER.add(panel);
	}

	private static void ensurePanels() {
		if (!ORDER.isEmpty()) {
			return;
		}
		addPanel(new Panel(null));
		for (Category c : Category.values()) {
			addPanel(new Panel(c));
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
			if (UNPLACED.contains(p)) {
				continue;
			}
			JsonObject o = new JsonObject();
			o.addProperty("x", p.homeX);
			o.addProperty("y", p.homeY);
			o.addProperty("collapsed", p.collapsed);
			obj.add(p.id, o);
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
		Set<Panel> missing = new HashSet<>(UNPLACED);
		for (Panel p : ORDER) {
			p.x = p.homeX;
			p.y = p.homeY;
			if (!isReachable(p, screenW, screenH)) {
				missing.add(p);
			}
		}
		placeInGaps(missing, screenW, screenH);
		for (Panel p : UNPLACED) {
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
		ORDER.clear();
		ORDER.addAll(DEFAULT_ORDER);

		int columns = Math.max(1, (screenW - 2 * LEFT + GAP) / (W + GAP));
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
			ORDER.get(i).setHome(LEFT + i % columns * (W + GAP), TOP_Y + i / columns * rowHeight);
		}
	}

	/**
	 * Setzt Panels in die erste freie Lücke, ohne die übrige Anordnung zu verändern. Sie kommen außerdem nach vorne,
	 * damit sie nie unter einem anderen Panel verschwinden.
	 */
	private static void placeInGaps(Set<Panel> missing, int screenW, int screenH) {
		List<Panel> placed = new ArrayList<>();
		for (Panel p : ORDER) {
			if (!missing.contains(p)) {
				continue;
			}
			// Keine Lücke frei: versetzt übereinander, damit jede Kopfzeile sichtbar bleibt
			p.x = LEFT;
			p.y = TOP_Y + placed.size() * (HEADER_H + 2);
			search:
			for (int x = LEFT; x + W <= screenW - LEFT; x += W + GAP) {
				for (int y = TOP_Y; y + HEADER_H <= screenH - BOTTOM_SPACE; y += 10) {
					if (isFree(p, x, y, screenH, missing)) {
						p.x = x;
						p.y = y;
						break search;
					}
				}
			}
			missing.remove(p);
			placed.add(p);
		}
		ORDER.removeAll(placed);
		ORDER.addAll(placed);
	}

	/** Ungefähre Höhe eines Panels (ohne aufgeklappte Einstellungen), so wie es gezeichnet wird. */
	private static int estimatedHeight(Panel p, int y, int screenH) {
		if (p.collapsed) {
			return HEADER_H;
		}
		int content = Math.max(1, p.modules().size()) * ROW_H;
		return HEADER_H + Math.min(content, maxContentHeight(y, screenH)) + FOOT_H;
	}

	/**
	 * So hoch darf der Inhalt eines Panels höchstens werden: so viele Zeilen wie unter ClickGUI → Panel-Höhe
	 * eingestellt, aber nie über den unteren Bildschirmrand hinaus. Der Rest wird mit dem Mausrad oder am Balken gescrollt.
	 */
	private static int maxContentHeight(int y, int screenH) {
		int screenLimit = Math.max(ROW_H, screenH - (y + HEADER_H) - 24);
		int rows = Modules.CLICK_GUI != null ? Modules.CLICK_GUI.panelRows.getInt() : 8;
		return Math.min(screenLimit, Math.max(1, rows) * ROW_H);
	}

	private static boolean isFree(Panel self, int x, int y, int screenH, Set<Panel> ignored) {
		int selfH = estimatedHeight(self, y, screenH);
		for (Panel q : ORDER) {
			if (q == self || ignored.contains(q)) {
				continue;
			}
			int qh = estimatedHeight(q, q.y, screenH);
			if (x < q.x + W + GAP && q.x < x + W + GAP && y < q.y + qh + GAP && q.y < y + selfH + GAP) {
				return false;
			}
		}
		return true;
	}

	/** @param moveDown rückt die Panels nach unten: Früher stand oben noch kein Logo */
	public static void loadPanels(JsonObject obj, boolean moveDown) {
		if (obj.isEmpty()) {
			return; // ClickGUI war noch nie offen, siehe savePanels
		}
		ensurePanels();
		arranged = true;
		for (Panel p : DEFAULT_ORDER) {
			if (!obj.has(p.id) || !obj.get(p.id).isJsonObject()) {
				UNPLACED.add(p);
				continue;
			}
			JsonObject o = obj.getAsJsonObject(p.id);
			int y = o.has("y") ? o.get("y").getAsInt() : p.homeY;
			p.setHome(o.has("x") ? o.get("x").getAsInt() : p.homeX, moveDown ? y + TOP_Y - 14 : y);
			if (o.has("collapsed")) {
				p.collapsed = o.get("collapsed").getAsBoolean();
				p.open = p.collapsed ? 0f : 1f;
			}
		}
	}

	// ---------------------------------------------------------------- Hitboxen des letzten Frames

	private enum HitType {
		BLOCK, HEADER, SCROLL, MODULE, FAVORITE, BOOL, NUMBER, MODE, MODE_OPTION, LIST, LIST_OPTION, LIST_STAR, COLOR, COLOR_BAR, KEY, RESET, SEARCH,
		EDIT_HUD, PACKS, MODS, PROFILES, KEYBINDS, INTRO
	}

	private record Hit(HitType type, int x1, int y1, int x2, int y2, Panel panel, Module module, Setting<?> setting,
		int channel) {
		boolean contains(double mx, double my) {
			return mx >= x1 && mx < x2 && my >= y1 && my < y2;
		}
	}

	private Font font = ClientFont.get();
	private final List<Hit> hits = new ArrayList<>();

	// ---------------------------------------------------------------- Interaktionszustand

	/** Ein Modul in einem bestimmten Panel. Favoriten stehen in zwei Panels und klappen dort getrennt auf. */
	private record Slot(Panel panel, Module module) {
	}

	private static final Set<Slot> EXPANDED = new HashSet<>();
	private static final Set<ColorSetting> EXPANDED_COLORS = new HashSet<>();

	private static final Set<ListSetting> EXPANDED_LISTS = new HashSet<>();
	private static final Set<ModeSetting> EXPANDED_MODES = new HashSet<>();

	private final Map<Slot, Float> expandAnim = new HashMap<>();
	private final Map<Object, Float> hoverAnim = new HashMap<>();
	private final Map<BoolSetting, Float> switchAnim = new HashMap<>();

	private Panel dragging;
	private int dragOffX;
	private int dragOffY;

	/** Panel, dessen Scrollbalken gerade gezogen wird. */
	private Panel scrolling;
	private NumberSetting activeSlider;
	private ColorSetting activeColor;
	private int activeChannel;
	private int sliderX1;
	private int sliderX2;

	private Module binding;
	/** Tasten, auf denen mehr als eine Sache liegt. */
	private Set<Integer> duplicateKeys = Set.of();
	/** Hinweis über der Suche, z. B. nach dem Belegen einer Taste. */
	private String notice = "";
	private long noticeUntil;

	private String search = "";
	private boolean searchFocused;

	private final long openedAt = System.currentTimeMillis();
	private long lastFrame = System.nanoTime();
	private float openAnim;
	/** Größe des Menüs in eigenen Pixeln und Umrechnung von Minecrafts GUI-Pixeln. */
	private int viewW = 1;
	private int viewH = 1;
	private float viewScale = 1f;
	private String tooltip;

	public ClickGuiScreen() {
		super(Component.literal(VantaClient.NAME));
		ensurePanels();
		ORDER.forEach(p -> p.bar.release()); // falls das Menü mitten im Ziehen zuging
	}

	@Override
	protected void init() {
		super.init();
		updateScale();
		layoutPanels(viewW, viewH);
		duplicateKeys = KeyConflicts.duplicates();
	}

	/**
	 * Wählt eine ganzzahlige Skalierung, bei der alle Panels Platz haben. Ganzzahlig, damit die Minecraft-Schrift
	 * scharf bleibt.
	 */
	private void updateScale() {
		var window = minecraft.getWindow();
		int current = Math.max(1, window.getGuiScale());
		int wanted = Modules.CLICK_GUI == null ? 0 : Modules.CLICK_GUI.fixedScale();
		if (wanted == 0) {
			wanted = current;
			while (wanted > 2 && (window.getWidth() / wanted < 900 || window.getHeight() / wanted < 480)) {
				wanted--;
			}
		}
		viewScale = wanted / (float) current;
		font = ClientFont.get(viewScale);
		viewW = Math.round(width / viewScale);
		viewH = Math.round(height / viewScale);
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
		MenuScreen.drawBackdrop(g, width, height, openAnim);
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTicks) {
		long now = System.nanoTime();
		float dt = Math.min(0.1f, (now - lastFrame) / 1_000_000_000f);
		lastFrame = now;
		// Im FPS-Modus springt alles sofort ans Ziel
		boolean instant = Performance.reduced();
		float speed = instant ? 1f : 1f - (float) Math.exp(-14f * dt);
		openAnim = instant ? 1f : Math.min(1f, (System.currentTimeMillis() - openedAt) / 180f);
		float ease = 1f - (1f - openAnim) * (1f - openAnim);
		int mx = (int) (mouseX / viewScale);
		int my = (int) (mouseY / viewScale);

		hits.clear();
		tooltip = null;
		updateDrags(mx, my);

		g.pose().pushMatrix();
		g.pose().scale(viewScale);
		int slide = Math.round((1f - ease) * -10f);
		drawLogo(g, slide);
		g.guiRenderState.up();
		for (Panel p : List.copyOf(ORDER)) {
			p.open = Draw.approach(p.open, p.collapsed ? 0f : 1f, dt, 14f);
			p.shownScroll = Draw.approach(p.shownScroll, p.scroll, dt, 20f);
			drawPanel(g, p, mx, my, slide, speed);
			g.guiRenderState.up();
		}

		drawToolbar(g, mx, my);
		drawFooter(g);
		g.guiRenderState.up();
		drawTooltip(g, mx, my);
		g.pose().popMatrix();
	}

	/** Oben in der Mitte. Panels dürfen darüber liegen. */
	private void drawLogo(GuiGraphicsExtractor g, int slide) {
		String name = VantaClient.NAME.toUpperCase(Locale.ROOT);
		int w = LOGO_SIZE + font.width(name);
		int x = (viewW - w) / 2;
		Draw.logo(g, x - 4, 5 + slide, LOGO_SIZE, Theme.fade(0xFFFFFFFF, openAnim));
		g.text(font, name, x + LOGO_SIZE, 16 + slide, Theme.fade(Theme.TEXT, openAnim), false);
	}

	private static Draw.Icon icon(Panel p) {
		return switch (p.category) {
			case null -> Draw.Icon.STAR;
			case COMBAT -> Draw.Icon.COMBAT;
			case GHOST -> Draw.Icon.VANTA;
			case RENDER -> Draw.Icon.RENDER;
			case MOVEMENT -> Draw.Icon.MOVEMENT;
			case PLAYER -> Draw.Icon.PLAYER;
			case UTILITY -> Draw.Icon.UTILITY;
			case HUD -> Draw.Icon.HUD;
			case CLIENT -> Draw.Icon.CLIENT;
		};
	}

	private List<Module> visibleModules(Panel p) {
		String q = search.toLowerCase(Locale.ROOT).trim();
		if (q.isEmpty()) {
			return p.modules();
		}
		List<Module> list = new ArrayList<>();
		for (Module m : p.modules()) {
			if (m.getName().toLowerCase(Locale.ROOT).contains(q) || m.getTitle().toLowerCase(Locale.ROOT).contains(q)) {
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
		if (s instanceof ModeSetting mode && EXPANDED_MODES.contains(mode)) {
			return SET_H + mode.getModes().size() * OPTION_H + 3;
		}
		if (s instanceof ListSetting list && EXPANDED_LISTS.contains(list)) {
			return SET_H + list.sorted().size() * OPTION_H + 3;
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
		return h + SET_H + 4;
	}

	private void drawPanel(GuiGraphicsExtractor g, Panel p, int mx, int my, int slide, float speed) {
		List<Module> modules = visibleModules(p);
		if (modules.isEmpty() && !search.isBlank()) {
			p.visibleTop = p.visibleBottom = 0;
			return;
		}
		float fade = openAnim;
		int x = p.x;
		int y = p.y + slide;
		int accent = Theme.accent(p.tint());

		// Inhaltshöhe berechnen
		int content = 0;
		for (Module m : modules) {
			Slot slot = new Slot(p, m);
			float e = expandAnim.getOrDefault(slot, 0f);
			float target = EXPANDED.contains(slot) ? 1f : 0f;
			e += (target - e) * speed;
			if (Math.abs(target - e) < 0.002f) {
				e = target;
			}
			expandAnim.put(slot, e);
			content += ROW_H + Math.round(settingsBlockHeight(m) * e);
		}
		content = Math.max(content, ROW_H);

		int maxVisible = maxContentHeight(p.y, viewH);
		int full = Math.min(content, maxVisible);
		int visible = Math.round(full * p.open);
		float maxScroll = Math.max(0, content - maxVisible);
		p.scroll = Math.clamp(p.scroll, 0, maxScroll);
		p.shownScroll = Math.clamp(p.shownScroll, 0, maxScroll);

		int top = y + HEADER_H;
		int bottom = top + visible;
		int panelBottom = bottom + Math.round(FOOT_H * p.open);
		p.visibleTop = top;
		p.visibleBottom = bottom;

		Draw.card(g, x, y, x + W, panelBottom, RADIUS, Theme.PANEL, fade);
		// Blocker: Klicks auf freie Stellen gehen nicht an das Panel dahinter
		hits.add(new Hit(HitType.BLOCK, x, y, x + W, panelBottom, p, null, null, 0));
		drawHeader(g, p, x, y, mx, my, fade, accent, speed);
		if (visible <= 0) {
			return;
		}

		p.bar.layout(x + W, top, visible, visible + maxScroll, p.shownScroll);
		// Am Balken soll die Zeile daneben nicht aufleuchten und keinen Hinweis zeigen
		int rowMx = scrolling != null || p.bar.contains(mx, my) ? -1 : mx;
		g.enableScissor(x, top, x + W, bottom);
		int cy = top - Math.round(p.shownScroll);
		for (Module m : modules) {
			cy = drawModule(g, p, m, x, cy, top, bottom, rowMx, my, speed, fade);
		}
		if (modules.isEmpty()) {
			g.text(font, Lang.tr("Stern anklicken"), x + 9, top + 5, Theme.fade(Theme.TEXT_MUTED, fade), false);
		}
		g.disableScissor();

		if (maxScroll > 0) {
			p.bar.draw(g, scrolling == null || scrolling == p ? mx : -1, my, fade);
			hits.add(new Hit(HitType.SCROLL, x + W - ScrollBar.GRAB_W, top, x + W, bottom, p, null, null, 0));
		}
	}

	private void drawHeader(GuiGraphicsExtractor g, Panel p, int x, int y, int mx, int my, float fade, int accent,
		float speed) {
		boolean hovered = mx >= x && mx < x + W && my >= y && my < y + HEADER_H;
		p.hover += ((hovered ? 1f : 0f) - p.hover) * speed;
		Draw.icon(g, icon(p), x + 8, y + 6, 10, Theme.fade(accent, fade));
		g.text(font, p.title(), x + 23, y + 7, Theme.fade(Theme.TEXT, fade), true);
		Draw.chevron(g, x + W - 16, y + 7, 8, 1f - p.open,
			Theme.fade(Theme.mix(Theme.TEXT_MUTED, Theme.TEXT, p.hover), fade));
		if (p.open > 0.02f) {
			// Trennlinie mit einem farbigen Stück unter dem Symbol
			g.fill(x + 1, y + HEADER_H - 1, x + W - 1, y + HEADER_H, Theme.fade(Theme.LINE, fade * p.open));
			g.fill(x + 8, y + HEADER_H - 1, x + 8 + Math.round(10 + 8 * p.hover), y + HEADER_H,
				Theme.fade(accent, fade * p.open));
		}
		hits.add(new Hit(HitType.HEADER, x, y, x + W, y + HEADER_H, p, null, null, 0));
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
		int accent = Theme.accent((cy - top) * 0.004f + p.tint());
		float expanded = expandAnim.getOrDefault(new Slot(p, m), 0f);

		if (inView(cy, cy + ROW_H, top, bottom)) {
			float h = hover(new Slot(p, m), hovered, speed);
			if (m.isEnabled()) {
				int strength = 0x2A + Math.round(h * 0x1C);
				Draw.glow(g, x + 5, cy + 2, x + W - 5, cy + ROW_H - 1, 5, Theme.fade(Theme.withAlpha(accent, strength), fade));
				Draw.gradient(g, x + 4, cy + 1, x + W - 4, cy + ROW_H, 4, Theme.fade(Theme.withAlpha(accent, strength), fade),
					Theme.fade(Theme.withAlpha(Theme.accentSecondary(p.tint()), strength / 2), fade));
				Draw.roundRect(g, x + 4, cy + 4, x + 6, cy + ROW_H - 3, 1, Theme.fade(accent, fade));
			} else if (h > 0.01f) {
				Draw.roundRect(g, x + 4, cy + 1, x + W - 4, cy + ROW_H, 4,
					Theme.fade(Theme.withAlpha(0xFFFFFF, Math.round(h * 0x12)), fade));
			}

			int right = x + W - 8;
			if (hasVisibleSettings(m)) {
				Draw.chevron(g, right - 7, cy + 5, 7, 1f - expanded,
					Theme.fade(Theme.mix(Theme.TEXT_MUTED, Theme.TEXT_DIM, h), fade));
				right -= 11;
			}
			// Stern: bei Favoriten immer, sonst nur beim Drüberfahren
			int starX = right - 8;
			boolean overStar = hovered && mx >= starX - 2 && mx < right + 2;
			if (m.isFavorite() ? p.category != null || h > 0.01f : h > 0.01f) {
				int starColor = m.isFavorite() ? FAVORITE : Theme.mix(Theme.TEXT_MUTED, Theme.TEXT, overStar ? 1f : 0f);
				Draw.icon(g, m.isFavorite() ? Draw.Icon.STAR : Draw.Icon.STAR_OUTLINE, starX, cy + 4, 8,
					Theme.fade(starColor, fade * (m.isFavorite() && p.category != null ? 1f : h)));
				right -= 11;
			}
			String key = binding == m ? "..." : m.getKey() >= 0 ? KeyNames.display(m.getKey()) : "";
			if (!key.isEmpty()) {
				right -= font.width(key);
				g.text(font, key, right, cy + 5, Theme.fade(binding == m ? accent : duplicateKeys.contains(m.getKey()) ? MenuScreen.WARNING : Theme.TEXT_MUTED, fade), false);
				right -= 4;
			}
			int nameColor = m.isEnabled() ? Theme.mix(accent, 0xFFFFFFFF, 0.3f + h * 0.2f)
				: Theme.mix(Theme.TEXT_DIM, Theme.TEXT, h);
			int nameX = x + 10 + Math.round(h * 2);
			g.text(font, fit(m.getTitle(), right - nameX), nameX, cy + 5, Theme.fade(nameColor, fade), true);
			addHit(new Hit(HitType.MODULE, x, cy, x + W, cy + ROW_H, p, m, null, 0), top, bottom);
			addHit(new Hit(HitType.FAVORITE, starX - 2, cy, starX + 10, cy + ROW_H, p, m, null, 0), top, bottom);
			if (overStar) {
				tooltip = Lang.tr(m.isFavorite() ? "Aus den Favoriten entfernen" : "Zu den Favoriten hinzufügen");
			} else if (hovered) {
				tooltip = m.getDescription();
			}
		}
		cy += ROW_H;

		float e = expanded;
		if (e <= 0.001f) {
			return cy;
		}
		int shown = Math.round(settingsBlockHeight(m) * e);
		int sTop = Math.max(cy, top);
		int sBottom = Math.min(cy + shown, bottom);
		if (sBottom > sTop) {
			g.fill(x, sTop, x + W, sBottom, Theme.fade(Theme.SETTINGS_BG, fade));
			g.fill(x + 3, sTop, x + 4, sBottom, Theme.fade(Theme.withAlpha(accent, 0x90), fade));
			g.enableScissor(x, sTop, x + W, sBottom);
			int sy = cy + 2;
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
		int labelColor = Theme.fade(hovered ? Theme.TEXT : Theme.TEXT_DIM, fade);
		int labelSpace = rx - lx;

		if (s instanceof BoolSetting b) {
			float a = switchAnim.getOrDefault(b, b.isOn() ? 1f : 0f);
			a += ((b.isOn() ? 1f : 0f) - a) * speed;
			switchAnim.put(b, a);
			int tw = 15;
			int tx = rx - tw;
			int ty = sy + 3;
			labelSpace = tx - lx - 4;
			Draw.gradient(g, tx, ty, tx + tw, ty + 8, 4, Theme.fade(Theme.mix(Theme.TRACK, Theme.accentSecondary(p.tint()), a), fade),
				Theme.fade(Theme.mix(Theme.TRACK, accent, a), fade));
			int kx = tx + 1 + Math.round(a * (tw - 8));
			Draw.roundRect(g, kx, ty + 1, kx + 6, ty + 7, 3, Theme.fade(Theme.mix(Theme.TEXT_DIM, Theme.textOn(accent), a), fade));
			addHit(new Hit(HitType.BOOL, x, sy, x + W, sy + SET_H, p, m, s, 0), top, bottom);
		} else if (s instanceof NumberSetting n) {
			String value = n.getDisplay();
			int vw = font.width(value);
			labelSpace = rx - lx - vw - 5;
			g.text(font, value, rx - vw, sy + 3, Theme.fade(Theme.TEXT, fade), false);
			int by = sy + 15;
			Draw.roundRect(g, lx, by, rx, by + 2, 1, Theme.fade(Theme.TRACK, fade));
			int fx = lx + Math.round((float) n.getPercent() * (rx - lx));
			Draw.gradient(g, lx, by, fx, by + 2, 1, Theme.fade(Theme.accentSecondary(p.tint()), fade), Theme.fade(accent, fade));
			int r = hovered || activeSlider == n ? 3 : 2;
			Draw.roundRect(g, fx - r, by + 1 - r, fx + r, by + 1 + r, r, Theme.fade(0xFFFFFFFF, fade));
			addHit(new Hit(HitType.NUMBER, lx - 3, sy, rx + 3, sy + NUM_H, p, m, s, 0), top, bottom);
			if (activeSlider == n) {
				sliderX1 = lx;
				sliderX2 = rx;
			}
		} else if (s instanceof ModeSetting mode) {
			boolean open = EXPANDED_MODES.contains(mode);
			String value = fit(Lang.tr(mode.get()), (rx - lx) * 2 / 3 - 10);
			int vw = font.width(value) + 10;
			labelSpace = rx - lx - vw - 5;
			g.text(font, value, rx - vw, sy + 3, Theme.fade(Theme.mix(accent, 0xFFFFFFFF, hovered ? 0.5f : 0.25f), fade),
				false);
			Draw.chevron(g, rx - 7, sy + 3, 7, open ? 0f : 1f, Theme.fade(Theme.TEXT_MUTED, fade));
			addHit(new Hit(HitType.MODE, x, sy, x + W, sy + SET_H, p, m, s, 0), top, bottom);
			if (open) {
				drawModes(g, p, m, mode, x, sy + SET_H, top, bottom, mx, my, fade, accent);
			}
		} else if (s instanceof ListSetting list) {
			boolean open = EXPANDED_LISTS.contains(list);
			String value = fit(list.getDisplay(), (rx - lx) * 2 / 3 - 10);
			int vw = font.width(value) + 10;
			labelSpace = rx - lx - vw - 5;
			g.text(font, value, rx - vw, sy + 3, Theme.fade(Theme.mix(accent, 0xFFFFFFFF, 0.25f), fade), false);
			Draw.chevron(g, rx - 7, sy + 3, 7, open ? 0f : 1f, Theme.fade(Theme.TEXT_MUTED, fade));
			addHit(new Hit(HitType.LIST, x, sy, x + W, sy + SET_H, p, m, s, 0), top, bottom);
			if (open) {
				drawOptions(g, p, m, list, x, sy + SET_H, top, bottom, mx, my, fade, accent);
			}
		} else if (s instanceof ColorSetting c) {
			int pw = 15;
			int px = rx - pw;
			labelSpace = px - lx - 4;
			Draw.roundRect(g, px, sy + 3, rx, sy + 11, 3, Theme.fade(0xFF000000 | c.getRgb(), fade));
			addHit(new Hit(HitType.COLOR, x, sy, x + W, sy + SET_H, p, m, s, 0), top, bottom);
			if (EXPANDED_COLORS.contains(c)) {
				int by = sy + SET_H;
				for (int ch = 0; ch < 4; ch++) {
					drawColorBar(g, c, ch, lx, by, rx, by + BAR_H, fade);
					addHit(new Hit(HitType.COLOR_BAR, lx - 2, by - 1, rx + 2, by + BAR_H + 1, p, m, s, ch), top, bottom);
					if (activeColor == c && activeChannel == ch) {
						sliderX1 = lx;
						sliderX2 = rx;
					}
					by += BAR_H + 3;
				}
			}
		}

		boolean changed = !s.isDefault();
		String label = fit(s.getTitle(), labelSpace - (changed ? 11 : 0));
		g.text(font, label, lx, sy + 3, labelColor, false);
		boolean overReset = false;
		if (changed) {
			// Geänderte Werte haben einen Pfeil hinter dem Namen, der sie zurücksetzt
			int resetX = lx + font.width(label) + 3;
			overReset = hovered && my < sy + SET_H && mx >= resetX - 2 && mx < resetX + 9;
			Draw.icon(g, Draw.Icon.RESET, resetX, sy + 3, 7, Theme.fade(overReset ? Theme.TEXT : Theme.TEXT_MUTED, fade));
			addHit(new Hit(HitType.RESET, resetX - 2, sy, resetX + 9, sy + SET_H, p, m, s, 0), top, bottom);
		}
		// Über aufgeklappten Optionen kein Tooltip, er würde sie verdecken
		boolean optionsOpen = s instanceof ModeSetting mode && EXPANDED_MODES.contains(mode);
		if (overReset) {
			tooltip = Lang.tr("Auf den Standard zurücksetzen");
		} else if (hovered && !optionsOpen && my < sy + (s instanceof ListSetting ? SET_H : settingHeight(s))) {
			String description = s.getDescription();
			// Abgekürzte Namen stehen ausgeschrieben im Tooltip
			tooltip = label.equals(s.getTitle()) ? description
				: s.getTitle() + (description.isEmpty() ? "" : ": " + description);
		}
	}

	/** Aufgeklapptes Auswahlfeld: alle Modi untereinander, der gewählte mit Haken. */
	private void drawModes(GuiGraphicsExtractor g, Panel p, Module m, ModeSetting mode, int x, int oy, int top,
		int bottom, int mx, int my, float fade, int accent) {
		for (int i = 0; i < mode.getModes().size(); i++, oy += OPTION_H) {
			if (!inView(oy, oy + OPTION_H, top, bottom)) {
				continue;
			}
			String name = mode.getModes().get(i);
			boolean selected = mode.is(name);
			boolean over = mx >= x && mx < x + W && my >= Math.max(oy, top) && my < Math.min(oy + OPTION_H, bottom);
			if (selected || over) {
				Draw.roundRect(g, x + 7, oy, x + W - 5, oy + OPTION_H - 1, 3,
					Theme.fade(selected ? Theme.withAlpha(accent, over ? 0x50 : 0x38) : 0x12FFFFFF, fade));
			}
			g.text(font, fit(Lang.tr(name), W - 34), x + 14, oy + 2, Theme.fade(selected || over ? Theme.TEXT : Theme.TEXT_DIM, fade),
				false);
			if (selected) {
				Draw.icon(g, Draw.Icon.CHECK, x + W - 15, oy + 2, 7, Theme.fade(Theme.mix(accent, 0xFFFFFFFF, 0.3f), fade));
			}
			addHit(new Hit(HitType.MODE_OPTION, x, oy, x + W, oy + OPTION_H, p, m, mode, i), top, bottom);
		}
	}

	/** Aufgeklappte Liste: Stern, Farbpunkt, Name und Haken. Favoriten stehen oben. */
	private void drawOptions(GuiGraphicsExtractor g, Panel p, Module m, ListSetting list, int x, int oy, int top,
		int bottom, int mx, int my, float fade, int accent) {
		List<ListSetting.Option> options = list.sorted();
		for (int i = 0; i < options.size(); i++, oy += OPTION_H) {
			if (!inView(oy, oy + OPTION_H, top, bottom)) {
				continue;
			}
			ListSetting.Option option = options.get(i);
			boolean selected = list.isSelected(option.name());
			boolean favorite = list.isFavorite(option.name());
			boolean over = mx >= x && mx < x + W && my >= Math.max(oy, top) && my < Math.min(oy + OPTION_H, bottom);
			boolean overStar = over && mx < x + 22;
			if (selected || over) {
				Draw.roundRect(g, x + 7, oy, x + W - 5, oy + OPTION_H - 1, 3,
					Theme.fade(selected ? Theme.withAlpha(accent, over ? 0x50 : 0x38) : 0x12FFFFFF, fade));
			}
			if (favorite || over) {
				Draw.icon(g, favorite ? Draw.Icon.STAR : Draw.Icon.STAR_OUTLINE, x + 11, oy + 2, 8,
					Theme.fade(favorite ? FAVORITE : overStar ? Theme.TEXT : Theme.TEXT_MUTED, fade));
			}
			Draw.roundRect(g, x + 23, oy + 4, x + 27, oy + 8, 2, Theme.fade(0xFF000000 | option.rgb(), fade));
			String name = fit(Lang.tr(option.name()), W - 48);
			g.text(font, name, x + 31, oy + 2, Theme.fade(selected || over ? Theme.TEXT : Theme.TEXT_DIM, fade), false);
			if (selected) {
				Draw.icon(g, Draw.Icon.CHECK, x + W - 15, oy + 2, 7, Theme.fade(Theme.mix(accent, 0xFFFFFFFF, 0.3f), fade));
			}
			addHit(new Hit(HitType.LIST_OPTION, x, oy, x + W, oy + OPTION_H, p, m, list, i), top, bottom);
			addHit(new Hit(HitType.LIST_STAR, x + 8, oy, x + 22, oy + OPTION_H, p, m, list, i), top, bottom);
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
				default -> Theme.mix(Theme.TRACK, 0xFF000000 | c.getRgb(), t);
			};
			g.fill(x1 + i, y1 + 1, Math.min(x2, x1 + i + step), y2 - 1, Theme.fade(0xFF000000 | color, fade));
		}
		float value = switch (channel) {
			case 0 -> c.getHue();
			case 1 -> c.getSaturation();
			case 2 -> c.getBrightness();
			default -> c.getAlpha() / 255f;
		};
		int ix = x1 + Math.round(value * (w - 1));
		Draw.roundRect(g, ix - 2, y1 - 1, ix + 3, y2 + 1, 2, Theme.fade(0xFF000000, fade));
		Draw.roundRect(g, ix - 1, y1, ix + 2, y2, 1, Theme.fade(0xFFFFFFFF, fade));
	}

	private void drawKeyRow(GuiGraphicsExtractor g, Panel p, Module m, int x, int sy, int top, int bottom, int mx,
		int my, float fade) {
		Font font = this.font;
		int lx = x + 10;
		int rx = x + W - 8;
		boolean hovered = mx >= x && mx < x + W && my >= Math.max(sy, top) && my < Math.min(sy + SET_H, bottom);
		String value = binding == m ? Lang.tr("Drücken...") : m.getKey() >= 0 ? KeyNames.display(m.getKey()) : Lang.tr("Keine");
		boolean duplicate = duplicateKeys.contains(m.getKey());
		int vw = font.width(value);
		String label = Lang.tr(m.isHoldKey() ? "Taste (halten)" : "Taste");
		g.text(font, label, lx, sy + 3, Theme.fade(hovered ? Theme.TEXT : Theme.TEXT_DIM, fade), false);
		g.text(font, value, rx - vw, sy + 3, Theme.fade(binding == m ? Theme.accent() : duplicate ? MenuScreen.WARNING : Theme.TEXT_MUTED, fade), false);
		addHit(new Hit(HitType.KEY, x, sy, x + W, sy + SET_H, p, m, null, 0), top, bottom);
		if (hovered) {
			tooltip = duplicate ? Lang.tr("Diese Taste löst mehrere Dinge aus: %s", String.join(", ", KeyConflicts.of(m.getKey(), m)))
				: Lang.tr("Klicken, dann Taste drücken. Entf = keine Taste, Esc = abbrechen.");
		}
	}

	private record ToolButton(HitType type, Draw.Icon icon, String label, String description) {
	}

	private static final List<ToolButton> TOOLS = List.of(
		new ToolButton(HitType.EDIT_HUD, Draw.Icon.EDIT, "HUD bearbeiten", "HUD-Elemente und Menü-Panels verschieben."),
		new ToolButton(HitType.PACKS, Draw.Icon.RENDER, "Packs", "Texture, Resource, Data und Shader Packs wechseln."),
		new ToolButton(HitType.MODS, Draw.Icon.UTILITY, "Mods", "Installierte Mods, Shader und Minimap ein- und ausschalten."),
		new ToolButton(HitType.PROFILES, Draw.Icon.SAVE, "Profile", "Einstellungen unter einem Namen speichern, laden und austauschen."),
		new ToolButton(HitType.KEYBINDS, Draw.Icon.KEYS, "Tasten", "Alle Tasten auf einen Blick, mit Warnung bei doppelten."),
		new ToolButton(HitType.INTRO, Draw.Icon.VANTA, "Hilfe", "Kurze Einführung in den Client."));
	private static final int TOOL_H = 18;
	private static final int SEARCH_W = 150;

	/** Breite der Leiste mit oder ohne Text auf den Knöpfen. */
	private int toolbarWidth(boolean labels) {
		int w = SEARCH_W;
		for (ToolButton tool : TOOLS) {
			w += GAP + (labels ? font.width(Lang.tr(tool.label())) + 24 : TOOL_H);
		}
		return w;
	}

	/** Unten in der Mitte: Suche und die Knöpfe, darüber ein Hinweis. */
	private void drawToolbar(GuiGraphicsExtractor g, int mx, int my) {
		boolean labels = toolbarWidth(true) <= viewW - 20;
		int w = SEARCH_W;
		int h = TOOL_H;
		int x = (viewW - toolbarWidth(labels)) / 2;
		int y = viewH - 38;
		float fade = openAnim;
		boolean hovered = mx >= x && mx < x + w && my >= y && my < y + h;
		Draw.card(g, x, y, x + w, y + h, 6, Theme.PANEL, fade);
		Draw.icon(g, Draw.Icon.SEARCH, x + 7, y + 5, 8,
			Theme.fade(searchFocused ? Theme.accent() : hovered ? Theme.TEXT_DIM : Theme.TEXT_MUTED, fade));
		if (search.isEmpty() && !searchFocused) {
			g.text(font, Lang.tr("Modul suchen"), x + 20, y + 5, Theme.fade(Theme.TEXT_MUTED, fade), false);
		} else {
			boolean caret = searchFocused && (System.currentTimeMillis() / 500) % 2 == 0;
			g.text(font, search + (caret ? "_" : ""), x + 20, y + 5, Theme.fade(Theme.TEXT, fade), false);
		}
		hits.add(new Hit(HitType.SEARCH, x, y, x + w, y + h, null, null, null, 0));
		int next = x + w + GAP;
		for (ToolButton tool : TOOLS) {
			next = drawButton(g, next, y, labels, tool, mx, my);
		}
		if (System.currentTimeMillis() < noticeUntil) {
			int nw = font.width(notice) + 14;
			int nx = (viewW - nw) / 2;
			Draw.card(g, nx, y - 21, nx + nw, y - 5, 5, Theme.TOOLTIP, 1f);
			g.text(font, notice, nx + 7, y - 17, MenuScreen.WARNING, false);
		}
	}

	/**
	 * Knopf mit Symbol und Text, auf schmalen Bildschirmen nur mit Symbol.
	 * @return x-Position rechts neben dem Knopf
	 */
	private int drawButton(GuiGraphicsExtractor g, int x, int y, boolean wide, ToolButton tool, int mx, int my) {
		int h = TOOL_H;
		String label = Lang.tr(tool.label());
		int w = wide ? font.width(label) + 24 : h;
		boolean hovered = mx >= x && mx < x + w && my >= y && my < y + h;
		float a = hover(tool, hovered, Performance.reduced() ? 1f : 0.25f);
		Draw.card(g, x, y, x + w, y + h, 6, Theme.PANEL, openAnim);
		Draw.roundRect(g, x, y, x + w, y + h, 6, Theme.fade(Theme.withAlpha(Theme.accent(), 0x30), openAnim * a));
		Draw.icon(g, tool.icon(), x + (wide ? 7 : (w - 8) / 2), y + 5, 8, Theme.fade(Theme.mix(Theme.TEXT_DIM, Theme.TEXT, a), openAnim));
		if (wide) {
			g.text(font, label, x + 18, y + 5, Theme.fade(Theme.mix(Theme.TEXT_DIM, Theme.TEXT, a), openAnim), false);
		}
		hits.add(new Hit(tool.type(), x, y, x + w, y + h, null, null, null, 0));
		if (hovered) {
			tooltip = Lang.tr(tool.description());
		}
		return x + w + GAP;
	}

	private void drawFooter(GuiGraphicsExtractor g) {
		int y = viewH - 12;
		String version = VantaClient.VERSION;
		int x = viewW - font.width(VantaClient.NAME + " " + version) - 18;
		Draw.icon(g, Draw.Icon.VANTA, x, y - 1, 10, Theme.fade(Theme.accent(), openAnim));
		g.text(font, VantaClient.NAME, x + 13, y, Theme.fade(Theme.TEXT, openAnim), true);
		g.text(font, version, viewW - font.width(version) - 5, y, Theme.fade(Theme.TEXT_MUTED, openAnim), true);
		g.text(font, Lang.tr("Links: an/aus  •  Rechts: Optionen  •  Mitte: Taste"), 6, y, Theme.fade(Theme.TEXT_MUTED, openAnim),
			true);
	}

	private void drawTooltip(GuiGraphicsExtractor g, int mx, int my) {
		if (tooltip == null || tooltip.isEmpty() || Modules.CLICK_GUI == null || !Modules.CLICK_GUI.descriptions.isOn()) {
			return;
		}
		if (dragging != null || scrolling != null || activeSlider != null || activeColor != null) {
			return;
		}
		MenuScreen.drawTooltip(g, font, tooltip, mx, my, viewW, viewH);
	}

	// ---------------------------------------------------------------- Panels im Modus "HUD bearbeiten"

	/** Zeichnet nur die Kopfzeilen mit Rahmen, damit die HUD-Elemente darunter sichtbar bleiben. */
	void drawMovable(GuiGraphicsExtractor g, int mouseX, int mouseY) {
		int mx = (int) (mouseX / viewScale);
		int my = (int) (mouseY / viewScale);
		hits.clear();
		updateDrags(mx, my);
		g.pose().pushMatrix();
		g.pose().scale(viewScale);
		for (Panel p : ORDER) {
			boolean active = p == dragging || dragging == null && p == panelAt(mouseX, mouseY);
			Draw.roundRect(g, p.x, p.y, p.x + W, p.y + HEADER_H, 5, Theme.PANEL);
			drawHeader(g, p, p.x, p.y, mx, my, 1f, Theme.accent(p.tint()), 1f);
			g.outline(p.x, p.y, W, HEADER_H, active ? Theme.accent() : 0xC0FFFFFF);
			g.guiRenderState.up();
		}
		g.pose().popMatrix();
	}

	private Panel panelAt(double mouseX, double mouseY) {
		double mx = mouseX / viewScale;
		double my = mouseY / viewScale;
		for (int i = ORDER.size() - 1; i >= 0; i--) {
			Panel p = ORDER.get(i);
			if (mx >= p.x && mx < p.x + W && my >= p.y && my < p.y + HEADER_H) {
				return p;
			}
		}
		return null;
	}

	boolean isOverPanel(double mouseX, double mouseY) {
		return panelAt(mouseX, mouseY) != null;
	}

	boolean isMovingPanel() {
		return dragging != null;
	}

	/** @return false, wenn dort kein Panel ist */
	boolean grabPanel(double mouseX, double mouseY) {
		dragging = panelAt(mouseX, mouseY);
		if (dragging == null) {
			return false;
		}
		dragOffX = (int) (mouseX / viewScale) - dragging.x;
		dragOffY = (int) (mouseY / viewScale) - dragging.y;
		bringToFront(dragging);
		return true;
	}

	void releasePanel() {
		dragging = null;
	}

	void resetPanels() {
		arrange(viewW, viewH);
	}

	// ---------------------------------------------------------------- Ziehen

	private void updateDrags(int mx, int my) {
		if (dragging != null) {
			dragging.setHome(Math.clamp(mx - dragOffX, -W / 2, viewW - W / 2),
				Math.clamp(my - dragOffY, 0, viewH - HEADER_H));
		}
		if (scrolling != null) {
			// Ohne Nachlauf, sonst hinkt der Balken der Maus hinterher
			scrolling.scroll = scrolling.shownScroll = scrolling.bar.scrollAt(my);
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
		double mx = event.x() / viewScale;
		double my = event.y() / viewScale;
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
				if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT || button == GLFW.GLFW_MOUSE_BUTTON_RIGHT) {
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
			case SCROLL -> {
				if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
					scrolling = hit.panel();
					scrolling.bar.press(my);
					updateDrags((int) mx, (int) my);
				}
			}
			case MODULE -> {
				Module m = hit.module();
				if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
					m.toggle();
				} else if (button == GLFW.GLFW_MOUSE_BUTTON_RIGHT) {
					Slot slot = new Slot(hit.panel(), m);
					if (!EXPANDED.remove(slot)) {
						EXPANDED.add(slot);
					}
				} else if (button == GLFW.GLFW_MOUSE_BUTTON_MIDDLE) {
					binding = m;
				}
			}
			case FAVORITE -> {
				// Andere Maustasten wirken auf dem Stern wie auf der Modul-Zeile
				if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
					hit.module().setFavorite(!hit.module().isFavorite());
				} else {
					handleClick(new Hit(HitType.MODULE, hit.x1(), hit.y1(), hit.x2(), hit.y2(), hit.panel(), hit.module(), null, 0),
						mx, my, button);
				}
			}
			case RESET -> hit.setting().reset();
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
			case MODE -> {
				// Links klappt die Auswahl auf, rechts wechselt direkt zum nächsten Modus
				ModeSetting mode = (ModeSetting) hit.setting();
				if (button == GLFW.GLFW_MOUSE_BUTTON_RIGHT) {
					mode.cycle(true);
				} else if (!EXPANDED_MODES.remove(mode)) {
					EXPANDED_MODES.add(mode);
				}
			}
			case MODE_OPTION -> {
				ModeSetting mode = (ModeSetting) hit.setting();
				mode.set(mode.getModes().get(hit.channel()));
				EXPANDED_MODES.remove(mode);
			}
			case LIST -> {
				ListSetting list = (ListSetting) hit.setting();
				if (list.getWindow() != null) {
					minecraft.setScreen(list.getWindow().apply(this));
				} else if (!EXPANDED_LISTS.remove(list)) {
					EXPANDED_LISTS.add(list);
				}
			}
			case LIST_OPTION, LIST_STAR -> {
				ListSetting list = (ListSetting) hit.setting();
				List<ListSetting.Option> options = list.sorted();
				if (hit.channel() < options.size()) {
					String name = options.get(hit.channel()).name();
					if (hit.type() == HitType.LIST_STAR) {
						list.toggleFavorite(name);
					} else {
						list.click(name);
					}
				}
			}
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
			case EDIT_HUD -> minecraft.setScreen(new HudEditScreen(this));
			case PACKS -> minecraft.setScreen(new PacksScreen(this));
			case MODS -> minecraft.setScreen(new ModsScreen(this));
			case PROFILES -> minecraft.setScreen(new ProfilesScreen(this));
			case KEYBINDS -> minecraft.setScreen(new KeybindsScreen(this));
			case INTRO -> minecraft.setScreen(new WelcomeScreen(this));
		}
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent event) {
		dragging = null;
		if (scrolling != null) {
			scrolling.bar.release();
			scrolling = null;
		}
		activeSlider = null;
		activeColor = null;
		return super.mouseReleased(event);
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
		double mx = mouseX / viewScale;
		double my = mouseY / viewScale;
		for (int i = ORDER.size() - 1; i >= 0; i--) {
			Panel p = ORDER.get(i);
			if (mx >= p.x && mx < p.x + W && my >= p.visibleTop && my < p.visibleBottom) {
				p.scroll -= (float) verticalAmount * ROW_H; // eine Modul-Zeile pro Raste
				return true;
			}
		}
		return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
	}

	private void bind(Module m, int key) {
		m.setKey(key);
		duplicateKeys = KeyConflicts.duplicates();
		List<String> others = KeyConflicts.of(key, m);
		if (!others.isEmpty()) {
			notice = Lang.tr("Taste %s ist doppelt belegt: %s", KeyNames.display(key), m.getTitle() + ", " + String.join(", ", others));
			noticeUntil = System.currentTimeMillis() + 6000;
		}
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		int key = event.key();

		if (binding != null) {
			if (key == GLFW.GLFW_KEY_ESCAPE) {
				binding = null;
			} else {
				bind(binding, key == GLFW.GLFW_KEY_DELETE || key == GLFW.GLFW_KEY_BACKSPACE ? -1 : key);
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
