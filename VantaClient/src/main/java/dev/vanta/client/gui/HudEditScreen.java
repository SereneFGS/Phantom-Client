package dev.vanta.client.gui;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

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
 * Modus "HUD bearbeiten": Nur hier lassen sich die HUD-Elemente verschieben. Sie rasten an den Bildschirmrändern und
 * an der Mitte ein. Die Elemente selbst zeichnet weiter der HudRenderer, hier kommen nur die Rahmen dazu.
 *
 * Auch ausgeschaltete Elemente sind zu sehen (abgedunkelt) und lassen sich mit Rechtsklick einschalten. Die Panels der
 * ClickGUI (Combat, Utility usw.) lassen sich hier genauso ziehen, von ihnen ist nur die Kopfzeile zu sehen.
 */
public class HudEditScreen extends Screen {
	private final Font font = ClientFont.get();
	/** So nah (in GUI-Pixeln) muss ein Element an einer Kante sein, damit es einrastet. */
	private static final int SNAP = 6;
	private static final int BUTTON_W = 92;
	private static final int BUTTON_H = 18;

	/** Platz eines Elements auf dem Bildschirm. Leere Elemente (z. B. ohne Effekte) bekommen eine Mindestgröße. */
	private record Box(HudModule hud, int x, int y, int w, int h) {
		boolean contains(double mx, double my) {
			return mx >= x && mx < x + w && my >= y && my < y + h;
		}
	}

	private final Screen parent;
	/** Zeichnet und verschiebt die Panels, wird selbst nie geöffnet. */
	private final ClickGuiScreen panels = new ClickGuiScreen();
	private HudModule dragging;
	private int dragOffX;
	private int dragOffY;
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
		Config.save();
		minecraft.setScreen(parent);
	}

	private List<Box> boxes() {
		List<Box> list = new ArrayList<>();
		for (Module m : Modules.all()) {
			if (m instanceof HudModule hud) {
				int w = Math.max(hud.getWidth(), 40);
				int h = Math.max(hud.getHeight(), 14);
				int x = Math.clamp(hud.getX(width), 0, Math.max(0, width - w));
				int y = Math.clamp(hud.getY(height), 0, Math.max(0, height - h));
				list.add(new Box(hud, x, y, w, h));
			}
		}
		// Eingeschaltete liegen oben, sonst verdecken die ausgeschalteten sie
		list.sort(Comparator.comparing(box -> box.hud().isEnabled()));
		return list;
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

	@Override
	public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTicks) {
		g.fill(0, 0, width, height, 0x70000000);
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTicks) {
		if (dragging != null) {
			drag(mouseX, mouseY);
		}
		int accent = Theme.accent();
		if (guideX >= 0) {
			g.fill(Math.min(guideX, width - 1), 0, Math.min(guideX, width - 1) + 1, height, accent);
		}
		if (guideY >= 0) {
			g.fill(0, Math.min(guideY, height - 1), width, Math.min(guideY, height - 1) + 1, accent);
		}

		List<Box> boxes = boxes();
		Box hovered = dragging == null && !overButton(0, mouseX, mouseY) && !overButton(1, mouseX, mouseY)
			&& !panels.isMovingPanel() && !panels.isOverPanel(mouseX, mouseY) ? topBox(boxes, mouseX, mouseY) : null;
		for (Box box : boxes) {
			boolean active = box == hovered || box.hud() == dragging;
			boolean on = box.hud().isEnabled();
			g.fill(box.x(), box.y(), box.x() + box.w(), box.y() + box.h(),
				active ? Theme.withAlpha(accent, 0x38) : on ? Theme.withAlpha(accent, 0x14) : 0x900E0E0E);
			g.outline(box.x(), box.y(), box.w(), box.h(), active ? accent : on ? 0xC0FFFFFF : 0x38FFFFFF);
		}
		g.guiRenderState.up();
		for (Box box : boxes) {
			if (box == hovered || box.hud() == dragging) {
				String name = box.hud().getTitle() + (box.hud().isEnabled() ? "" : Lang.tr(" (aus)"));
				int w = font.width(name) + 8;
				int x = Math.clamp(box.x() + (box.w() - w) / 2, 2, Math.max(2, width - w - 2));
				int y = box.y() >= 16 ? box.y() - 15 : Math.min(box.y() + box.h() + 2, height - 14);
				Draw.roundRect(g, x, y, x + w, y + 13, 3, Theme.TOOLTIP);
				g.text(font, name, x + 4, y + 3, Theme.TEXT, true);
			}
		}

		panels.drawMovable(g, mouseX, mouseY);

		if (dragging == null && !panels.isMovingPanel()) {
			int y = buttonsY();
			Draw.centered(g, font, Lang.tr("HUD bearbeiten"), width / 2, y - 30, Theme.TEXT);
			Draw.centered(g, font, Lang.tr("Ziehen: verschieben  •  Rechtsklick: ein/aus  •  Esc: fertig"), width / 2, y - 17, Theme.TEXT_DIM);
			button(g, 0, Draw.Icon.CHECK, Lang.tr("Fertig"), mouseX, mouseY);
			button(g, 1, Draw.Icon.RESET, Lang.tr("Zurücksetzen"), mouseX, mouseY);
		}
	}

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
		dragging.setPixelPos(x, y, width, height);
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		if (event.button() != GLFW.GLFW_MOUSE_BUTTON_LEFT) {
			Box box = topBox(boxes(), event.x(), event.y());
			if (event.button() == GLFW.GLFW_MOUSE_BUTTON_RIGHT && box != null && dragging == null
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
				}
			}
			panels.resetPanels();
			return true;
		}
		if (panels.grabPanel(event.x(), event.y())) {
			return true;
		}
		Box box = topBox(boxes(), event.x(), event.y());
		if (box != null) {
			dragging = box.hud();
			dragOffX = (int) event.x() - box.x();
			dragOffY = (int) event.y() - box.y();
		}
		return true;
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent event) {
		dragging = null;
		panels.releasePanel();
		guideX = -1;
		guideY = -1;
		return true;
	}
}
