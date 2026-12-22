package dev.vanta.client.modules.hud;

import java.util.Locale;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import dev.vanta.client.gui.ClientFont;
import dev.vanta.client.gui.Theme;
import dev.vanta.client.util.PvpStats;

public class ReachDisplay extends HudModule {
	public ReachDisplay() {
		super("Reach-Anzeige", "Zeigt, aus welcher Entfernung dein letzter Treffer kam.", 0.45, 0.70);
	}

	@Override
	protected void draw(GuiGraphicsExtractor g, int x, int y, float partialTicks) {
		Font font = ClientFont.get();
		double reach = PvpStats.lastReach();
		String value = reach < 0 ? "-" : String.format(Locale.ROOT, "%.2f", reach);
		String text = "Reach " + value;
		int w = font.width(text) + 10;
		int h = 14;
		boolean fresh = reach >= 0 && PvpStats.msSinceReach() < 3000;
		panel(g, x + 2, y + 2, w, h);
		g.text(font, "Reach ", x + 7, y + 5, Theme.TEXT_DIM, shadow());
		g.text(font, value, x + 7 + font.width("Reach "), y + 5, fresh ? textColor() : Theme.TEXT_MUTED, shadow());
		width = w + 4;
		height = h + 4;
	}
}
