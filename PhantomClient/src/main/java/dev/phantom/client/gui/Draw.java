package dev.phantom.client.gui;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;

import dev.phantom.client.PhantomClient;

/** Zeichenhilfen für ClickGUI und HUD: geglättete runde Ecken, Symbole, Schatten und weiche Übergänge. */
public final class Draw {
	private Draw() {
	}

	private static final Identifier ROUND = Identifier.fromNamespaceAndPath(PhantomClient.MOD_ID, "textures/gui/round.png");
	private static final Identifier ICONS = Identifier.fromNamespaceAndPath(PhantomClient.MOD_ID, "textures/gui/icons.png");
	private static final int ROUND_SIZE = 64;
	private static final int ICON_SIZE = 48;

	/** Symbole in icons.png, in dieser Reihenfolge. */
	public enum Icon {
		COMBAT, RENDER, MOVEMENT, PLAYER, UTILITY, HUD, CLIENT, STAR, STAR_OUTLINE, SEARCH, RESET, EDIT, CHEVRON, PHANTOM,
		CHECK, CLOSE
	}

	public static void icon(GuiGraphicsExtractor g, Icon icon, int x, int y, int size, int color) {
		if ((color >>> 24) == 0) {
			return;
		}
		g.blit(RenderPipelines.GUI_TEXTURED, ICONS, x, y, icon.ordinal() * ICON_SIZE, 0, size, size, ICON_SIZE, ICON_SIZE,
			Icon.values().length * ICON_SIZE, ICON_SIZE, color);
	}

	/** Pfeil nach unten, um turn (0..1) nach rechts gedreht. */
	public static void chevron(GuiGraphicsExtractor g, int x, int y, int size, float turn, int color) {
		g.pose().pushMatrix();
		g.pose().translate(x + size / 2f, y + size / 2f);
		g.pose().rotate((float) (-Math.PI / 2) * turn);
		g.pose().translate(-size / 2f, -size / 2f);
		icon(g, Icon.CHEVRON, 0, 0, size, color);
		g.pose().popMatrix();
	}

	public static void roundRect(GuiGraphicsExtractor g, int x1, int y1, int x2, int y2, int radius, int color) {
		roundRect(g, x1, y1, x2, y2, radius, radius, color);
	}

	/** Rechteck mit geglätteten runden Ecken, oben und unten getrennt einstellbar (0 = eckig). */
	public static void roundRect(GuiGraphicsExtractor g, int x1, int y1, int x2, int y2, int top, int bottom, int color) {
		if (x2 <= x1 || y2 <= y1 || (color >>> 24) == 0) {
			return;
		}
		int limit = Math.min((x2 - x1) / 2, (y2 - y1) / 2);
		top = Math.min(top, limit);
		bottom = Math.min(bottom, limit);
		if (top > 0) {
			corner(g, x1, y1, top, 0, 0, color);
			corner(g, x2 - top, y1, top, 1, 0, color);
			g.fill(x1 + top, y1, x2 - top, y1 + top, color);
		}
		if (bottom > 0) {
			corner(g, x1, y2 - bottom, bottom, 0, 1, color);
			corner(g, x2 - bottom, y2 - bottom, bottom, 1, 1, color);
			g.fill(x1 + bottom, y2 - bottom, x2 - bottom, y2, color);
		}
		if (y2 - bottom > y1 + top) {
			g.fill(x1, y1 + top, x2, y2 - bottom, color);
		}
	}

	private static void corner(GuiGraphicsExtractor g, int x, int y, int r, int right, int lower, int color) {
		int half = ROUND_SIZE / 2;
		g.blit(RenderPipelines.GUI_TEXTURED, ROUND, x, y, right * half, lower * half, r, r, half, half, ROUND_SIZE,
			ROUND_SIZE, color);
	}

	/** Weicher Schatten rund um ein Rechteck, etwas nach unten versetzt. */
	public static void shadow(GuiGraphicsExtractor g, int x1, int y1, int x2, int y2, int radius, float strength) {
		int color = Theme.fade(0x16000000, strength);
		for (int i = 4; i >= 1; i--) {
			roundRect(g, x1 - i, y1 - i + 2, x2 + i, y2 + i + 1, radius + i, color);
		}
	}

	/** Dunkler Kasten des HUDs. */
	public static void box(GuiGraphicsExtractor g, int x, int y, int w, int h) {
		roundRect(g, x, y, x + w, y + h, 3, Theme.HUD_BOX);
	}

	/** Schild in der Welt: farbiger Punkt, Name, Zusatz in Grau. (centerX, bottom) ist die Mitte der Unterkante. */
	public static void label(GuiGraphicsExtractor g, Font font, float centerX, float bottom, float scale, int rgb,
		String name, String extra) {
		int w = font.width(name) + (extra.isEmpty() ? 0 : font.width(extra) + 4) + 16;
		g.pose().pushMatrix();
		g.pose().translate(centerX, bottom);
		g.pose().scale(scale);
		int x = -w / 2;
		roundRect(g, x, -13, x + w, 0, 3, Theme.HUD_BOX);
		roundRect(g, x + 4, -9, x + 9, -4, 2, 0xFF000000 | rgb);
		g.text(font, name, x + 12, -10, Theme.TEXT, true);
		if (!extra.isEmpty()) {
			g.text(font, extra, x + 16 + font.width(name), -10, Theme.TEXT_DIM, true);
		}
		g.pose().popMatrix();
	}

	public static void centered(GuiGraphicsExtractor g, Font font, String text, int centerX, int y, int color) {
		g.text(font, text, centerX - font.width(text) / 2, y, color, true);
	}

	/**
	 * Nähert current weich an target an, unabhängig von der Bildrate.
	 * @param seconds vergangene Zeit
	 * @param speed Anteil pro Sekunde (12 = nach einer Viertelsekunde praktisch am Ziel)
	 */
	public static float approach(float current, float target, float seconds, float speed) {
		float next = current + (target - current) * (1f - (float) Math.exp(-speed * seconds));
		return Math.abs(target - next) < 0.003f ? target : next;
	}
}
