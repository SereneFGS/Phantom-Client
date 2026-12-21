package dev.vanta.client.gui;

import java.util.ArrayList;
import java.util.List;

import org.lwjgl.glfw.GLFW;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

import dev.vanta.client.module.Modules;
import dev.vanta.client.modules.client.Performance;
import dev.vanta.client.util.Lang;

/** Gemeinsame Basis der Fenster neben dem ClickGUI: Rahmen in der Mitte, Knöpfe, scrollbare Liste und Tooltip. */
abstract class MenuScreen extends Screen {
	static final int PAD = 10;
	static final int HEAD_H = 30;
	static final int FOOT_H = 28;
	static final int WARNING = 0xFFFFC46B;

	/** Anklickbare Fläche des letzten Bildes. Liegen mehrere übereinander, gilt die zuerst eingetragene. */
	protected record Hit(int x, int y, int w, int h, Runnable action) {
		boolean contains(double mx, double my) {
			return mx >= x && mx < x + w && my >= y && my < y + h;
		}
	}

	/** Zeichnet eine Zeile. hitTop und hitBottom begrenzen den sichtbaren, anklickbaren Teil. */
	@FunctionalInterface
	protected interface RowDrawer {
		void draw(int index, int y, int hitTop, int hitBottom);
	}

	protected final Font font = ClientFont.get();
	protected final Screen parent;
	private final List<Hit> hits = new ArrayList<>();
	private final int maxWidth;
	private final int maxHeight;
	private final int rowHeight;
	private float scroll;
	private final ScrollBar bar = new ScrollBar();
	private int mouseX;
	private int mouseY;
	protected String tooltip = "";
	/** Rahmen des Fensters. */
	protected int x1, y1, x2, y2;

	protected MenuScreen(String title, Screen parent, int maxWidth, int maxHeight, int rowHeight) {
		super(Component.literal(title));
		this.parent = parent;
		this.maxWidth = maxWidth;
		this.maxHeight = maxHeight;
		this.rowHeight = rowHeight;
	}

	protected abstract void drawContent(GuiGraphicsExtractor g, int mx, int my);

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	@Override
	public void onClose() {
		minecraft.setScreen(parent);
	}

	/** Unscharfer, abgedunkelter Hintergrund (ClickGUI → Unschärfe und Abdunkeln). */
	static void drawBackdrop(GuiGraphicsExtractor g, int width, int height, float fade) {
		boolean dim = Modules.CLICK_GUI == null || Modules.CLICK_GUI.dim.isOn();
		if (Modules.CLICK_GUI != null && Modules.CLICK_GUI.blur.isOn() && !Performance.reduced()
			&& net.minecraft.client.Minecraft.getInstance().options.getMenuBackgroundBlurriness() >= 1) {
			g.blurBeforeThisStratum();
		}
		if (dim) {
			g.fillGradient(0, 0, width, height, Theme.fade(0x70000000, fade), Theme.fade(0xB4050505, fade));
		}
		Draw.smoke(g, width, height, fade * 0.35f);
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTicks) {
		drawBackdrop(g, width, height, 1f);
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float partialTicks) {
		hits.clear();
		mouseX = mx;
		mouseY = my;
		tooltip = "";
		int w = Math.min(maxWidth, width - 16);
		int h = Math.min(maxHeight, height - 16);
		x1 = (width - w) / 2;
		y1 = (height - h) / 2;
		x2 = x1 + w;
		y2 = y1 + h;
		Draw.card(g, x1, y1, x2, y2, 8, Theme.TOOLTIP, 1f);
		bar.layout(0, 0, 0, 0, 0); // nicht jeder Inhalt hat eine Liste
		drawContent(g, mx, my);
		if (!tooltip.isEmpty()) {
			g.guiRenderState.up();
			drawTooltip(g, font, tooltip, mx, my, width, height);
		}
	}

	/** Kasten neben der Maus, der immer ganz auf dem Bildschirm bleibt. */
	static void drawTooltip(GuiGraphicsExtractor g, Font font, String text, int mx, int my, int width, int height) {
		List<FormattedCharSequence> lines = font.split(Component.literal(text), 220);
		int w = 0;
		for (FormattedCharSequence line : lines) {
			w = Math.max(w, font.width(line));
		}
		w += 12;
		int h = lines.size() * 10 + 7;
		int x = Math.max(2, Math.min(mx + 10, width - w - 2));
		int y = my + 12 + h > height ? Math.max(2, my - h - 4) : my + 12;
		Draw.card(g, x, y, x + w, y + h, 5, Theme.TOOLTIP, 1f);
		Draw.roundRect(g, x + 2, y + 4, x + 3, y + h - 4, 0, Theme.accent());
		for (int i = 0; i < lines.size(); i++) {
			g.text(font, lines.get(i), x + 7, y + 4 + i * 10, Theme.TEXT, false);
		}
	}

	protected Hit hit(int x, int y, int w, int h, Runnable action) {
		Hit hit = new Hit(x, y, w, h, action);
		hits.add(hit);
		return hit;
	}

	protected void drawTitle(GuiGraphicsExtractor g, String title) {
		g.text(font, title, x1 + PAD, y1 + 11, Theme.TEXT, true);
		g.fill(x1 + PAD, y1 + HEAD_H - 5, x1 + PAD + font.width(title), y1 + HEAD_H - 4, Theme.accent());
	}

	/**
	 * Knopf mit Text, label ist der deutsche Text.
	 * @return x-Position für den nächsten Knopf
	 */
	protected int button(GuiGraphicsExtractor g, int x, int y, String label, boolean strong, int mx, int my, Runnable action) {
		String text = Lang.tr(label);
		int w = font.width(text) + 16;
		Hit hit = hit(x, y, w, 17, action);
		boolean over = hit.contains(mx, my);
		int textColor = Theme.TEXT;
		if (strong) {
			if (over) {
				Draw.glow(g, x, y, x + w, y + 17, 7, Theme.withAlpha(Theme.accent(), 0x60));
			}
			int right = Theme.mix(Theme.accent(), Theme.accentSecondary(0f), over ? 0.25f : 0.5f);
			Draw.gradient(g, x, y, x + w, y + 17, 5, Theme.accent(), right);
			textColor = Theme.textOn(Theme.mix(Theme.accent(), right, 0.5f));
		} else {
			Draw.roundRect(g, x, y, x + w, y + 17, 5, over ? 0x30FFFFFF : 0x14FFFFFF);
			Draw.border(g, x, y, x + w, y + 17, 5, over ? 0x60FFFFFF : Theme.BORDER);
		}
		g.text(font, text, x + 8, y + 5, textColor, false);
		return x + w + 6;
	}

	/** Kleiner Knopf mit Symbol innerhalb einer Zeile. */
	protected void iconButton(GuiGraphicsExtractor g, Draw.Icon icon, int x, int y, int hitTop, int hitBottom, String label,
		int color, int mx, int my, Runnable action) {
		Hit hit = hit(x - 3, hitTop, 14, hitBottom - hitTop, action);
		boolean over = hit.contains(mx, my);
		Draw.icon(g, icon, x, y, 8, over ? Theme.TEXT : color);
		if (over) {
			tooltip = Lang.tr(label);
		}
	}

	/** Text in der Mitte einer leeren Liste, mit Umbruch. */
	protected void drawEmpty(GuiGraphicsExtractor g, int top, int bottom, String text) {
		List<FormattedCharSequence> lines = font.split(Component.literal(text), x2 - x1 - 40);
		int y = (top + bottom) / 2 - lines.size() * 11 / 2;
		for (FormattedCharSequence line : lines) {
			g.text(font, line, (x1 + x2 - font.width(line)) / 2, y, Theme.TEXT_DIM, false);
			y += 11;
		}
	}

	protected void drawList(GuiGraphicsExtractor g, int top, int bottom, int count, RowDrawer drawer) {
		int h = bottom - top;
		int hidden = Math.max(0, count * rowHeight - h);
		scroll = Math.clamp(scroll, 0, hidden);
		bar.layout(x2, top, h, h + hidden, scroll);
		if (bar.isHeld()) {
			scroll = bar.scrollAt(mouseY);
		}
		bar.layout(x2, top, h, h + hidden, scroll);
		g.enableScissor(x1, top, x2, bottom);
		for (int i = 0; i < count; i++) {
			int y = top + i * rowHeight - Math.round(scroll);
			if (y + rowHeight > top && y < bottom) {
				// Ränder der sichtbaren Fläche, damit man verdeckte Teile nicht anklickt
				drawer.draw(i, y, Math.max(y, top), Math.min(y + rowHeight, bottom));
			}
		}
		g.disableScissor();
		bar.draw(g, mouseX, mouseY, 1f);
	}

	protected void scrollToTop() {
		scroll = 0;
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		if (event.button() == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
			if (bar.contains(event.x(), event.y())) {
				bar.press(event.y());
				scroll = bar.scrollAt(event.y());
				return true;
			}
			for (Hit hit : List.copyOf(hits)) {
				if (hit.contains(event.x(), event.y())) {
					hit.action().run();
					break;
				}
			}
		}
		return true;
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent event) {
		bar.release();
		return super.mouseReleased(event);
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
		scroll -= (float) verticalAmount * rowHeight;
		return true;
	}
}
