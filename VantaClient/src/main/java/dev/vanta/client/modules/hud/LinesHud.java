package dev.vanta.client.modules.hud;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.LocalPlayer;

import dev.vanta.client.gui.ClientFont;
import dev.vanta.client.gui.Theme;

/**
 * Kleines HUD-Element aus Zeilen "Bezeichnung  Wert" (FPS, Ping, Koordinaten ...). Die Zeilen werden nur neu gebaut,
 * wenn {@link #textDue()} es sagt.
 */
public abstract class LinesHud extends HudModule {
	private final List<String[]> lines = new ArrayList<>();
	private int labelW;
	private int valueW;

	protected LinesHud(String name, String description, double defaultX, double defaultY) {
		super(name, description, defaultX, defaultY);
	}

	/** Zeilen als {Bezeichnung, Wert}. Eine leere Bezeichnung zeigt nur den Wert. */
	protected abstract void build(LocalPlayer player, List<String[]> out);

	/** Farbe eines Werts, normalerweise die Textfarbe aus dem HUD-Editor. */
	protected int valueColor(int line) {
		return textColor();
	}

	@Override
	protected void draw(GuiGraphicsExtractor g, int x, int y, float partialTicks) {
		Font font = ClientFont.get();
		if (textDue()) {
			lines.clear();
			build(mc.player, lines);
			labelW = 0;
			valueW = 0;
			for (String[] l : lines) {
				labelW = Math.max(labelW, font.width(l[0]));
				valueW = Math.max(valueW, font.width(l[1]));
			}
		}
		if (lines.isEmpty()) {
			width = 10;
			height = 10;
			return;
		}
		int gap = labelW > 0 ? 6 : 0;
		int w = labelW + gap + valueW + 10;
		int h = lines.size() * 10 + 6;
		int px = x + 2;
		int py = y + 2;
		panel(g, px, py, w, h);
		int ly = py + 4;
		for (int i = 0; i < lines.size(); i++) {
			String[] l = lines.get(i);
			if (!l[0].isEmpty()) {
				g.text(font, l[0], px + 5, ly, Theme.TEXT_DIM, shadow());
			}
			g.text(font, l[1], px + 5 + labelW + gap, ly, valueColor(i), shadow());
			ly += 10;
		}
		width = w + 4;
		height = h + 4;
	}
}
