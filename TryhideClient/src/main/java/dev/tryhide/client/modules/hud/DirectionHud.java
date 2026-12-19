package dev.tryhide.client.modules.hud;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import dev.tryhide.client.gui.Theme;

/** Kompass-Leiste mit Himmelsrichtungen. */
public class DirectionHud extends HudModule {
	private static final String[] LABELS = {"N", "NO", "O", "SO", "S", "SW", "W", "NW"};
	private static final int W = 160;

	public DirectionHud() {
		super("DirectionHUD", "Kompass mit Himmelsrichtungen und Grad.", 0.5, 0.0);
	}

	@Override
	protected void draw(GuiGraphicsExtractor g, int x, int y, float partialTicks) {
		Font font = mc.font;
		float heading = ((mc.player.getYRot() + 180f) % 360f + 360f) % 360f;
		int x0 = x + 2;
		int y0 = y + 2;
		int cx = x0 + W / 2;
		int h = 22;
		g.fill(x0, y0, x0 + W, y0 + h, 0xB0101014);
		g.fill(x0, y0, x0 + W, y0 + 1, Theme.accent());

		for (int deg = 0; deg < 360; deg += 15) {
			float offset = wrap(deg - heading);
			if (Math.abs(offset) > 85) {
				continue;
			}
			int tx = cx + Math.round(offset * (W / 2f) / 90f);
			boolean major = deg % 45 == 0;
			g.fill(tx, y0 + 2, tx + 1, y0 + (major ? 7 : 5), major ? 0xC0FFFFFF : 0x60FFFFFF);
			if (major) {
				String label = LABELS[deg / 45];
				int color = label.equals("N") ? 0xFFFF5252 : Theme.TEXT;
				g.text(font, label, tx - font.width(label) / 2, y0 + 8, color, true);
			}
		}
		g.fill(cx, y0 + 1, cx + 1, y0 + h, Theme.accent());
		String degText = Math.round(heading) % 360 + "\u00b0";
		g.text(font, degText, x0 + W - font.width(degText) - 3, y0 + 13, Theme.TEXT_DIM, true);
		width = W + 4;
		height = h + 4;
	}

	private static float wrap(float angle) {
		angle %= 360f;
		if (angle > 180f) {
			angle -= 360f;
		}
		if (angle < -180f) {
			angle += 360f;
		}
		return angle;
	}
}
