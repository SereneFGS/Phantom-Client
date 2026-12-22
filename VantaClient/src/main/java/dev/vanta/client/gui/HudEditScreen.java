package dev.vanta.client.gui;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

import org.lwjgl.glfw.GLFW;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import dev.vanta.client.config.Config;
import dev.vanta.client.module.Module;
import dev.vanta.client.module.Modules;
import dev.vanta.client.modules.hud.HudModule;
import dev.vanta.client.util.Lang;

/**
 * Modus "HUD bearbeiten": Nur hier lassen sich die HUD-Elemente verschieben. Sie rasten an den Bildschirmrändern, an
 * der Mitte und an den Kanten anderer Elemente ein. Die Elemente selbst zeichnet weiter der HudRenderer, hier kommen
 * nur die Rahmen dazu.
 *
 * Auch ausgeschaltete Elemente sind zu sehen (abgedunkelt) und lassen sich mit Rechtsklick einschalten. Größe: Mausrad
 * über dem Element oder die Ecke unten rechts ziehen. Ein angeklicktes Element bekommt eine Leiste für Hintergrund,
 * Textfarbe und Schatten. Die Panels der ClickGUI (Combat, Utility usw.) lassen sich hier genauso ziehen, von ihnen ist
 * nur die Kopfzeile zu sehen.
 */
public class HudEditScreen extends Screen {
	private final Font font = ClientFont.get();
	/** So nah (in GUI-Pixeln) muss ein Element an einer Kante sein, damit es einrastet. */
	private static final int SNAP = 6;
	private static final int BUTTON_W = 92;
	private static final int BUTTON_H = 18;
	/** Griff zum Vergrößern in der Ecke unten rechts. */
	private static final int HANDLE = 6;
	private static final int TOOL_H = 14;
	private static final double SCALE_STEP = 0.05;
	/** Textfarben zum Durchschalten. */
	private static final int[] COLORS = {Theme.TEXT, 0xFFFFFFFF, 0xFF4FC3F7, 0xFF69F0AE, 0xFFFFD740, 0xFFFF9100,
		0xFFFF5252, 0xFFE040FB};

	/** Platz eines Elements auf dem Bildschirm. Leere Elemente (z. B. ohne Effekte) bekommen eine Mindestgröße. */
	private record Box(HudModule hud, int x, int y, int w, int h) {
		boolean contains(double mx, double my) {
			return mx >= x && mx < x + w && my >= y && my < y + h;
		}

		boolean overHandle(double mx, double my) {
			return mx >= x + w - HANDLE && mx < x + w + 2 && my >= y + h - HANDLE && my < y + h + 2;
		}
	}

	private enum Tool {
		SMALLER, BIGGER, BACKGROUND, COLOR, SHADOW, RESET
	}

	private record ToolHit(Tool tool, int x, int y, int w) {
	}

	private final Screen parent;
	/** Zeichnet und verschiebt die Panels, wird selbst nie geöffnet. */
	private final ClickGuiScreen panels = new ClickGuiScreen();
	private HudModule dragging;
	private int dragOffX;
	private int dragOffY;
	/** Element, dessen Größe gerade mit der Ecke gezogen wird. */
	private HudModule resizing;
	private double resizeStartScale;
	private int resizeStartW;
	private double resizeStartX;
	/** Zuletzt angeklicktes Element, für die Stil-Leiste. */
	private HudModule selected;
	private final List<ToolHit> tools = new ArrayList<>();
	/** Eingerastete Linien des gezogenen Elements oder -1. */
	private int guideX = -1;
	private int guideY = -1;

	public HudEditScreen(Screen parent) {
		super(Component.literal("HUD bearbeiten"));
		this.parent = parent;
	}

	@Override
	protected void init() {
		panels.init(width, height);
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	@Override
	public void onClose() {
		dragging = null;
		resizing = null;
		Config.save();
		minecraft.setScreen(parent);
	}

	private List<Box> boxes() {
		List<Box> list = new ArrayList<>();
		for (Module m : Modules.all()) {
			if (m instanceof HudModule hud) {
				list.add(box(hud));
			}
		}
		// Eingeschaltete liegen oben, sonst verdecken die ausgeschalteten sie
		list.sort(Comparator.comparing(box -> box.hud().isEnabled()));
		return list;
	}

	private Box box(HudModule hud) {
		int w = Math.max(hud.getWidth(), 40);
		int h = Math.max(hud.getHeight(), 14);
		int x = Math.clamp(hud.getX(width), 0, Math.max(0, width - w));
		int y = Math.clamp(hud.getY(height), 0, Math.max(0, height - h));
		return new Box(hud, x, y, w, h);
	}

	private int buttonsX() {
		return (width - BUTTON_W * 2 - 6) / 2;
	}

	private int buttonsY() {
		return height / 2 + 10;
	}

	private boolean overButton(int index, double mx, double my) {
		int x = buttonsX() + index * (BUTTON_W + 6);
		return mx >= x && mx < x + BUTTON_W && my >= buttonsY() && my < buttonsY() + BUTTON_H;
	}

	private boolean busy() {
		return dragging != null || resizing != null || panels.isMovingPanel();
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTicks) {
		g.fill(0, 0, width, height, 0x70000000);
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTicks) {
		if (dragging != null) {
			drag(mouseX, mouseY);
		}
		if (resizing != null) {
			resize(mouseX);
		}
		int accent = Theme.accent();
		if (guideX >= 0) {
			g.fill(Math.min(guideX, width - 1), 0, Math.min(guideX, width - 1) + 1, height, accent);
		}
		if (guideY >= 0) {
			g.fill(0, Math.min(guideY, height - 1), width, Math.min(guideY, height - 1) + 1, accent);
		}

		layoutTools();
		List<Box> boxes = boxes();
		Box hovered = !busy() && !overButton(0, mouseX, mouseY) && !overButton(1, mouseX, mouseY)
			&& !panels.isOverPanel(mouseX, mouseY) && toolAt(mouseX, mouseY) == null ? topBox(boxes, mouseX, mouseY) : null;
		for (Box box : boxes) {
			boolean active = box == hovered || box.hud() == dragging || box.hud() == resizing || box.hud() == selected;
			boolean on = box.hud().isEnabled();
			g.fill(box.x(), box.y(), box.x() + box.w(), box.y() + box.h(),
				active ? Theme.withAlpha(accent, 0x38) : on ? Theme.withAlpha(accent, 0x14) : 0x900E0E0E);
			g.outline(box.x(), box.y(), box.w(), box.h(), active ? accent : on ? 0xC0FFFFFF : 0x38FFFFFF);
			if (active) {
				g.fill(box.x() + box.w() - HANDLE + 1, box.y() + box.h() - HANDLE + 1, box.x() + box.w(), box.y() + box.h(),
					accent);
			}
		}
		g.guiRenderState.up();
		for (Box box : boxes) {
			if (box == hovered || box.hud() == dragging || box.hud() == resizing) {
				String name = box.hud().getTitle() + (box.hud().isEnabled() ? "" : Lang.tr(" (aus)"));
				if (box.hud() == resizing || Math.abs(box.hud().scale.get() - 1) > 1e-3) {
					name += String.format(Locale.ROOT, "  %.0f%%", box.hud().scale.get() * 100);
				}
				int w = font.width(name) + 8;
				int x = Math.clamp(box.x() + (box.w() - w) / 2, 2, Math.max(2, width - w - 2));
				int y = box.y() >= 16 ? box.y() - 15 : Math.min(box.y() + box.h() + 2, height - 14);
				Draw.roundRect(g, x, y, x + w, y + 13, 3, Theme.TOOLTIP);
				g.text(font, name, x + 4, y + 3, Theme.TEXT, true);
			}
		}

		drawTools(g, mouseX, mouseY);
		panels.drawMovable(g, mouseX, mouseY);

		if (!busy()) {
			int y = buttonsY();
			Draw.centered(g, font, Lang.tr("HUD bearbeiten"), width / 2, y - 43, Theme.TEXT);
			Draw.centered(g, font, Lang.tr("Ziehen: verschieben  •  Rechtsklick: ein/aus  •  Esc: fertig"), width / 2, y - 30, Theme.TEXT_DIM);
			Draw.centered(g, font, Lang.tr("Mausrad oder Ecke ziehen: Größe  •  Anklicken: Hintergrund, Farbe, Schatten"), width / 2, y - 17, Theme.TEXT_DIM);
			button(g, 0, Draw.Icon.CHECK, Lang.tr("Fertig"), mouseX, mouseY);
			button(g, 1, Draw.Icon.RESET, Lang.tr("Zurücksetzen"), mouseX, mouseY);
		}
	}

	// ------------------------------------------------------------------ Stil-Leiste

	private String toolLabel(Tool tool, HudModule hud) {
		return switch (tool) {
			case SMALLER -> "-";
			case BIGGER -> "+";
			case BACKGROUND -> Lang.tr("Hintergrund") + " " + hud.background.getInt() + "%";
			case COLOR -> Lang.tr("Farbe");
			case SHADOW -> Lang.tr("Schatten") + " " + (hud.shadow.isOn() ? Lang.tr("an") : Lang.tr("aus"));
			case RESET -> Lang.tr("Standard");
		};
	}

	/** Legt die Knöpfe unter (oder über) dem gewählten Element fest. */
	private void layoutTools() {
		tools.clear();
		if (selected == null || busy()) {
			return;
		}
		Box box = box(selected);
		int total = 0;
		for (Tool tool : Tool.values()) {
			total += toolWidth(tool, selected) + 2;
		}
		int x = Math.clamp(box.x(), 2, Math.max(2, width - total - 2));
		int y = box.y() + box.h() + 3;
		if (y + TOOL_H > height - 2) {
			y = box.y() - TOOL_H - 3;
		}
		for (Tool tool : Tool.values()) {
			int w = toolWidth(tool, selected);
			tools.add(new ToolHit(tool, x, y, w));
			x += w + 2;
		}
	}

	private int toolWidth(Tool tool, HudModule hud) {
		int w = font.width(toolLabel(tool, hud)) + 10;
		return tool == Tool.COLOR ? w + 10 : Math.max(w, 14);
	}

	private ToolHit toolAt(double mx, double my) {
		for (ToolHit t : tools) {
			if (mx >= t.x() && mx < t.x() + t.w() && my >= t.y() && my < t.y() + TOOL_H) {
				return t;
			}
		}
		return null;
	}

	private void drawTools(GuiGraphicsExtractor g, int mx, int my) {
		for (ToolHit t : tools) {
			boolean over = mx >= t.x() && mx < t.x() + t.w() && my >= t.y() && my < t.y() + TOOL_H;
			Draw.roundRect(g, t.x(), t.y(), t.x() + t.w(), t.y() + TOOL_H, 3, Theme.TOOLTIP);
			if (over) {
				Draw.roundRect(g, t.x(), t.y(), t.x() + t.w(), t.y() + TOOL_H, 3, Theme.withAlpha(Theme.accent(), 0x30));
			}
			int tx = t.x() + 5;
			if (t.tool() == Tool.COLOR) {
				Draw.roundRect(g, tx, t.y() + 3, tx + 8, t.y() + TOOL_H - 3, 2, selected.textColor.getArgb() | 0xFF000000);
				tx += 10;
			}
			g.text(font, toolLabel(t.tool(), selected), tx, t.y() + 3, Theme.TEXT, true);
		}
	}

	/** @param forward Linksklick vorwärts, Rechtsklick zurück */
	private void useTool(Tool tool, boolean forward) {
		HudModule hud = selected;
		int x = hud.getX(width);
		int y = hud.getY(height);
		switch (tool) {
			case SMALLER -> hud.scale.set(hud.scale.get() - SCALE_STEP * 2);
			case BIGGER -> hud.scale.set(hud.scale.get() + SCALE_STEP * 2);
			case BACKGROUND -> {
				double next = hud.background.get() + (forward ? -25 : 25);
				hud.background.set(next < 0 ? 100 : next > 100 ? 0 : next);
			}
			case COLOR -> {
				int current = 0;
				for (int i = 0; i < COLORS.length; i++) {
					if ((COLORS[i] & 0xFFFFFF) == (hud.textColor.getArgb() & 0xFFFFFF)) {
						current = i;
					}
				}
				hud.textColor.set(COLORS[Math.floorMod(current + (forward ? 1 : -1), COLORS.length)]);
			}
			case SHADOW -> hud.shadow.toggle();
			case RESET -> hud.resetStyle();
		}
		hud.setPixelPos(x, y, width, height); // obere linke Ecke bleibt stehen
	}

	// ------------------------------------------------------------------ Knöpfe unten

	private void button(GuiGraphicsExtractor g, int index, Draw.Icon icon, String label, int mx, int my) {
		int x = buttonsX() + index * (BUTTON_W + 6);
		int y = buttonsY();
		boolean hovered = overButton(index, mx, my);
		Draw.card(g, x, y, x + BUTTON_W, y + BUTTON_H, 5, Theme.TOOLTIP, 1f);
		if (hovered) {
			Draw.roundRect(g, x, y, x + BUTTON_W, y + BUTTON_H, 5, Theme.withAlpha(Theme.accent(), 0x30));
		}
		int textX = x + (BUTTON_W - font.width(label) - 13) / 2;
		Draw.icon(g, icon, textX, y + 5, 8, hovered ? Theme.TEXT : Theme.accent());
		g.text(font, label, textX + 13, y + 5, Theme.TEXT, true);
	}

	private static Box topBox(List<Box> boxes, double mx, double my) {
		for (int i = boxes.size() - 1; i >= 0; i--) {
			if (boxes.get(i).contains(mx, my)) {
				return boxes.get(i);
			}
		}
		return null;
	}

	// ------------------------------------------------------------------ Ziehen und Größe

	private void drag(int mx, int my) {
		int w = dragging.getWidth();
		int h = dragging.getHeight();
		int x = Math.clamp(mx - dragOffX, 0, Math.max(0, width - w));
		int y = Math.clamp(my - dragOffY, 0, Math.max(0, height - h));
		guideX = -1;
		guideY = -1;
		if (x <= SNAP) {
			x = guideX = 0;
		} else if (width - w - x <= SNAP) {
			x = width - w;
			guideX = width;
		} else if (Math.abs(x + w / 2 - width / 2) <= SNAP / 2) {
			x = (width - w) / 2;
			guideX = width / 2;
		}
		if (y <= SNAP) {
			y = guideY = 0;
		} else if (height - h - y <= SNAP) {
			y = height - h;
			guideY = height;
		} else if (Math.abs(y + h / 2 - height / 2) <= SNAP / 2) {
			y = (height - h) / 2;
			guideY = height / 2;
		}
		// An den Kanten der anderen eingeschalteten Elemente einrasten: bündig oder direkt daneben
		for (Module m : Modules.all()) {
			if (!(m instanceof HudModule other) || other == dragging || !other.isEnabled()) {
				continue;
			}
			int ox = other.getX(width);
			int oy = other.getY(height);
			int ow = other.getWidth();
			int oh = other.getHeight();
			if (guideX < 0) {
				int[] targets = {ox, ox + ow, ox - w, ox + ow - w};
				int[] lines = {ox, ox + ow, ox, ox + ow};
				for (int i = 0; i < targets.length; i++) {
					if (Math.abs(x - targets[i]) <= SNAP / 2 && targets[i] >= 0 && targets[i] <= width - w) {
						x = targets[i];
						guideX = lines[i];
						break;
					}
				}
			}
			if (guideY < 0) {
				int[] targets = {oy, oy + oh, oy - h, oy + oh - h};
				int[] lines = {oy, oy + oh, oy, oy + oh};
				for (int i = 0; i < targets.length; i++) {
					if (Math.abs(y - targets[i]) <= SNAP / 2 && targets[i] >= 0 && targets[i] <= height - h) {
						y = targets[i];
						guideY = lines[i];
						break;
					}
				}
			}
		}
		dragging.setPixelPos(x, y, width, height);
	}

	private void resize(int mx) {
		int x = resizing.getX(width);
		int y = resizing.getY(height);
		double factor = Math.max(10, resizeStartW + (mx - resizeStartX)) / Math.max(1, resizeStartW);
		resizing.scale.set(resizeStartScale * factor);
		resizing.setPixelPos(x, y, width, height); // obere linke Ecke bleibt stehen
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
		if (busy() || verticalAmount == 0 || panels.isOverPanel(mouseX, mouseY)) {
			return true;
		}
		Box box = topBox(boxes(), mouseX, mouseY);
		if (box != null) {
			HudModule hud = box.hud();
			int x = hud.getX(width);
			int y = hud.getY(height);
			hud.scale.set(hud.scale.get() + (verticalAmount > 0 ? SCALE_STEP : -SCALE_STEP));
			hud.setPixelPos(x, y, width, height);
		}
		return true;
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		ToolHit tool = busy() ? null : toolAt(event.x(), event.y());
		if (tool != null) {
			if (event.button() == GLFW.GLFW_MOUSE_BUTTON_LEFT || event.button() == GLFW.GLFW_MOUSE_BUTTON_RIGHT) {
				useTool(tool.tool(), event.button() == GLFW.GLFW_MOUSE_BUTTON_LEFT);
			}
			return true;
		}
		if (event.button() != GLFW.GLFW_MOUSE_BUTTON_LEFT) {
			Box box = topBox(boxes(), event.x(), event.y());
			if (event.button() == GLFW.GLFW_MOUSE_BUTTON_RIGHT && box != null && !busy()
				&& !panels.isOverPanel(event.x(), event.y())) {
				box.hud().toggle();
			}
			return true;
		}
		if (overButton(0, event.x(), event.y())) {
			onClose();
			return true;
		}
		if (overButton(1, event.x(), event.y())) {
			for (Module m : Modules.all()) {
				if (m instanceof HudModule hud) {
					hud.resetPosition();
					hud.resetStyle();
				}
			}
			panels.resetPanels();
			selected = null;
			return true;
		}
		if (panels.grabPanel(event.x(), event.y())) {
			return true;
		}
		List<Box> boxes = boxes();
		Box box = null;
		// Der Griff des gewählten Elements ragt etwas hinaus und geht vor
		for (Box b : boxes) {
			if (b.hud() == selected && b.overHandle(event.x(), event.y())) {
				box = b;
			}
		}
		if (box == null) {
			box = topBox(boxes, event.x(), event.y());
		}
		if (box == null) {
			selected = null;
			return true;
		}
		selected = box.hud();
		if (box.overHandle(event.x(), event.y())) {
			resizing = box.hud();
			resizeStartScale = box.hud().scale.get();
			resizeStartW = box.hud().getWidth();
			resizeStartX = event.x();
			return true;
		}
		dragging = box.hud();
		dragOffX = (int) event.x() - box.x();
		dragOffY = (int) event.y() - box.y();
		return true;
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent event) {
		dragging = null;
		resizing = null;
		panels.releasePanel();
		guideX = -1;
		guideY = -1;
		return true;
	}
}
