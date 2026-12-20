package dev.phantom.client.modules.hud;

import net.minecraft.client.gui.GuiGraphicsExtractor;

import dev.phantom.client.gui.Theme;
import dev.phantom.client.module.Category;
import dev.phantom.client.module.Module;
import dev.phantom.client.setting.ColorSetting;
import dev.phantom.client.setting.NumberSetting;
import dev.phantom.client.util.PvpStats;

/**
 * Kleines X am Fadenkreuz, wenn du etwas triffst.
 */
public class Hitmarker extends Module {
	public final ColorSetting color = add(new ColorSetting("Farbe", "Farbe der Anzeige.", 0xFFFFFFFF));
	public final NumberSetting duration = add(
		new NumberSetting("Dauer", "Wie lange das X sichtbar bleibt.", 300, 100, 1000, 50).suffix("ms"));

	public Hitmarker() {
		super("Hitmarker", "Zeigt ein X am Fadenkreuz, wenn dein Schlag trifft.", Category.HUD);
	}

	@Override
	public void onRender2D(GuiGraphicsExtractor g, float partialTicks) {
		if (!inGame()) {
			return;
		}
		long age = PvpStats.msSinceHit();
		long max = duration.getInt();
		if (age > max) {
			return;
		}
		float fade = 1f - age / (float) max;
		int c = Theme.withAlpha(color.getRgb(), Math.round(255 * fade));
		int cx = g.guiWidth() / 2;
		int cy = g.guiHeight() / 2;
		for (int i = 3; i <= 6; i++) {
			g.fill(cx - i, cy - i, cx - i + 1, cy - i + 1, c);
			g.fill(cx + i, cy - i, cx + i + 1, cy - i + 1, c);
			g.fill(cx - i, cy + i, cx - i + 1, cy + i + 1, c);
			g.fill(cx + i, cy + i, cx + i + 1, cy + i + 1, c);
		}
	}
}
