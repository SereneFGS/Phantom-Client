package dev.phantom.client.modules.hud;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import dev.phantom.client.gui.Draw;
import dev.phantom.client.gui.Theme;
import dev.phantom.client.hud.HudRenderer;
import dev.phantom.client.module.Module;
import dev.phantom.client.module.Modules;
import dev.phantom.client.setting.BoolSetting;
import dev.phantom.client.setting.ModeSetting;
import dev.phantom.client.setting.NumberSetting;

/**
 * Liste der aktiven Module, sortiert nach Breite. Standard ist oben links unter dem Logo. In der rechten
 * Bildschirmhälfte wird sie rechtsbündig.
 */
public class ArrayListHud extends HudModule {
	public final ModeSetting textColor = add(
		new ModeSetting("Textfarbe", "Farbe der Modulnamen. Modus und Werte sind immer grau.", "Weiß", "Weiß", "Akzent",
			"Welle"));
	public final BoolSetting suffix = add(new BoolSetting("Zusatzinfo", "Zeigt z. B. den Modus hinter dem Namen.", true));
	public final BoolSetting accentBar = add(
		new BoolSetting("Akzentstreifen", "Schmaler farbiger Streifen am Rand der Liste.", false));
	public final NumberSetting background = add(
		new NumberSetting("Hintergrund", "Deckkraft des Hintergrunds.", 140, 0, 255, 5));

	private static final int ROW_H = 11;
	private static final int MARGIN = 4;

	/** Ein eingeblendetes Modul samt Breite seiner Zeile. */
	private record Row(Module module, String name, String extra, int width, float shown) {
	}

	private final Map<Module, Float> anim = new HashMap<>();

	public ArrayListHud() {
		super("ArrayList", "Zeigt alle aktiven Module, standardmäßig oben links.", 0.0, 0.0);
		setEnabledSilently(true);
		width = 70;
		height = 40;
	}

	private boolean rightSide() {
		return posX.get() > 0.5;
	}

	// Die Liste ändert ständig ihre Höhe. Damit sie dabei nicht wandert, beziehen sich X und Y auf die obere Ecke und
	// nicht wie bei den anderen Elementen auf den freien Platz.

	@Override
	public int getX(int screenW) {
		int anchor = (int) Math.round(posX.get() * screenW);
		return Math.clamp(rightSide() ? anchor - width : anchor, 0, Math.max(0, screenW - width));
	}

	@Override
	public int getY(int screenH) {
		return Math.clamp((int) Math.round(posY.get() * screenH), 0, Math.max(0, screenH - 20));
	}

	@Override
	public void setPixelPos(int x, int y, int screenW, int screenH) {
		x = Math.clamp(x, 0, Math.max(0, screenW - width));
		boolean right = x + width / 2 > screenW / 2;
		posX.set((right ? x + width : x) / (double) Math.max(1, screenW));
		posY.set(y / (double) Math.max(1, screenH));
	}

	@Override
	protected void draw(GuiGraphicsExtractor g, int x, int y, float partialTicks) {
		Font font = mc.font;
		int space = font.width(" ");
		List<Row> rows = new ArrayList<>();
		for (Module m : Modules.all()) {
			if (!m.showsInArrayList()) {
				continue;
			}
			float shown = Draw.approach(anim.getOrDefault(m, 0f), m.isEnabled() ? 1f : 0f, HudRenderer.frameSeconds(), 14f);
			anim.put(m, shown);
			if (shown <= 0.01f) {
				continue;
			}
			String extra = suffix.isOn() ? m.getSuffix() : null;
			if (extra == null) {
				extra = "";
			}
			int w = font.width(m.getName()) + (extra.isEmpty() ? 0 : space + font.width(extra));
			rows.add(new Row(m, m.getName(), extra, w + 7 + (accentBar.isOn() ? 2 : 0), shown));
		}
		rows.sort(Comparator.comparingInt(Row::width).reversed().thenComparing(Row::name));

		boolean right = rightSide();
		y += MARGIN;
		// Liegt das Logo an derselben Stelle, beginnt die Liste darunter
		Watermark logo = Modules.WATERMARK;
		if (logo != null && logo.isEnabled()) {
			int logoX = logo.getX(g.guiWidth());
			int logoY = logo.getY(g.guiHeight());
			int logoBottom = logoY + logo.getHeight();
			if (x < logoX + logo.getWidth() && x + width > logoX && y >= logoY && y < logoBottom) {
				y = logoBottom;
			}
		}

		int leftEdge = x + MARGIN;
		int rightEdge = x + width - MARGIN;
		int background = this.background.getInt() << 24 | 0x0C0C10;
		int widest = 40;
		float rowY = y;
		for (int i = 0; i < rows.size(); i++) {
			Row row = rows.get(i);
			widest = Math.max(widest, row.width());
			int top = Math.round(rowY);
			int slide = Math.round((1f - row.shown()) * (row.width() + MARGIN));
			int x1 = right ? rightEdge - row.width() + slide : leftEdge - slide;
			int x2 = x1 + row.width();
			int color = switch (textColor.get()) {
				case "Akzent" -> Theme.accent(i * 0.03f);
				case "Welle" -> Theme.wave(i * 0.07f);
				default -> 0xFFFFFFFF;
			};
			g.fill(x1, top, x2, top + ROW_H, background);
			int textX = x1 + 4;
			if (accentBar.isOn()) {
				int bar = right ? x2 - 2 : x1;
				g.fill(bar, top, bar + 2, top + ROW_H, Theme.accent(i * 0.03f));
				textX += right ? -1 : 2;
			}
			g.text(font, row.name(), textX, top + 2, color, true);
			if (!row.extra().isEmpty()) {
				g.text(font, row.extra(), textX + font.width(row.name()) + space, top + 2, 0xFFA0A0A8, true);
			}
			rowY += ROW_H * row.shown();
		}
		width = widest + MARGIN;
		height = Math.max(20, Math.round(rowY) - getY(g.guiHeight()));
	}
}
