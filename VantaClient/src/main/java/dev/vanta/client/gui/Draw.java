package dev.vanta.client.gui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;

import dev.vanta.client.VantaClient;
import dev.vanta.client.module.Modules;
import dev.vanta.client.modules.client.Performance;

/** Zeichenhilfen für ClickGUI und HUD: geglättete runde Ecken, Symbole, Schatten und weiche Übergänge. */
public final class Draw {
	private Draw() {
	}

	private static final Identifier ROUND = Identifier.fromNamespaceAndPath(VantaClient.MOD_ID, "textures/gui/round.png");
	private static final Identifier ICONS = Identifier.fromNamespaceAndPath(VantaClient.MOD_ID, "textures/gui/icons.png");
	/** Kreisringe für Rahmen, einer je Radius von 1 bis 10. */
	private static final Identifier RINGS = Identifier.fromNamespaceAndPath(VantaClient.MOD_ID, "textures/gui/rings.png");
	private static final Identifier GLOW = Identifier.fromNamespaceAndPath(VantaClient.MOD_ID, "textures/gui/glow.png");
	private static final Identifier SMOKE = Identifier.fromNamespaceAndPath(VantaClient.MOD_ID, "textures/gui/smoke.png");
	/** Dieselben Symbole doppelt so groß, für hohe GUI-Größen. */
	private static final Identifier ICONS_LARGE = Identifier.fromNamespaceAndPath(VantaClient.MOD_ID, "textures/gui/icons_large.png");
	private static final int[] LOGO_SIZES = {128, 256, 512, 1024};
	private static final Identifier[] LOGOS = java.util.Arrays.stream(LOGO_SIZES)
		.mapToObj(size -> Identifier.fromNamespaceAndPath(VantaClient.MOD_ID, "textures/gui/logo_" + size + ".png")).toArray(Identifier[]::new);
	private static final int RING_COUNT = 10;
	private static final int ROUND_SIZE = 64;
	private static final int SMOKE_SIZE = 2048;
	private static final int ICON_SIZE = 48;

	/** Symbole in icons.png, in dieser Reihenfolge. */
	public enum Icon {
		COMBAT, RENDER, MOVEMENT, PLAYER, UTILITY, HUD, CLIENT, STAR, STAR_OUTLINE, SEARCH, RESET, EDIT, CHEVRON, VANTA,
		CHECK, CLOSE, SAVE, KEYS, SHARE
	}

	public static void icon(GuiGraphicsExtractor g, Icon icon, int x, int y, int size, int color) {
		if ((color >>> 24) == 0) {
			return;
		}
		Identifier texture = pixels(g, size) > ICON_SIZE ? ICONS_LARGE : ICONS;
		g.blit(RenderPipelines.GUI_TEXTURED, texture, x, y, icon.ordinal() * ICON_SIZE, 0, size, size, ICON_SIZE, ICON_SIZE,
			Icon.values().length * ICON_SIZE, ICON_SIZE, color);
	}

	/** So viele echte Bildschirm-Pixel ist diese Länge breit. */
	private static float pixels(GuiGraphicsExtractor g, int size) {
		float scale = (float) Math.hypot(g.pose().m00(), g.pose().m01());
		return size * scale * Minecraft.getInstance().getWindow().getGuiScale();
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

	/** Rahmen mit einem Pixel Breite und runden Ecken. */
	public static void border(GuiGraphicsExtractor g, int x1, int y1, int x2, int y2, int radius, int color) {
		int r = Math.min(Math.min(radius, RING_COUNT), Math.min((x2 - x1) / 2, (y2 - y1) / 2));
		if (r < 1 || (color >>> 24) == 0) {
			return;
		}
		g.fill(x1 + r, y1, x2 - r, y1 + 1, color);
		g.fill(x1 + r, y2 - 1, x2 - r, y2, color);
		g.fill(x1, y1 + r, x1 + 1, y2 - r, color);
		g.fill(x2 - 1, y1 + r, x2, y2 - r, color);
		int half = ROUND_SIZE / 2;
		for (int i = 0; i < 4; i++) {
			int right = i & 1;
			int lower = i >> 1;
			g.blit(RenderPipelines.GUI_TEXTURED, RINGS, right == 0 ? x1 : x2 - r, lower == 0 ? y1 : y2 - r,
				(r - 1) * ROUND_SIZE + right * half, lower * half, r, r, half, half, RING_COUNT * ROUND_SIZE, ROUND_SIZE, color);
		}
	}

	/** Fläche im Client-Stil: Schatten, Füllung und feiner Rand. */
	public static void card(GuiGraphicsExtractor g, int x1, int y1, int x2, int y2, int radius, int color, float fade) {
		shadow(g, x1, y1, x2, y2, radius, fade);
		roundRect(g, x1, y1, x2, y2, radius, Theme.fade(color, fade));
		border(g, x1, y1, x2, y2, radius, Theme.fade(Theme.BORDER, fade));
	}

	/** Rundes Rechteck mit Verlauf von links nach rechts. */
	public static void gradient(GuiGraphicsExtractor g, int x1, int y1, int x2, int y2, int radius, int left, int right) {
		int w = x2 - x1;
		int h = y2 - y1;
		int r = Math.min(radius, Math.min(w, h) / 2);
		if (w <= 0 || h <= 0) {
			return;
		}
		if (r > 0) {
			corner(g, x1, y1, r, 0, 0, left);
			corner(g, x1, y2 - r, r, 0, 1, left);
			corner(g, x2 - r, y1, r, 1, 0, right);
			corner(g, x2 - r, y2 - r, r, 1, 1, right);
			g.fill(x1, y1 + r, x1 + r, y2 - r, left);
			g.fill(x2 - r, y1 + r, x2, y2 - r, right);
		}
		// Minecraft kann nur senkrechte Verläufe, deshalb um 90 Grad gedreht
		g.pose().pushMatrix();
		g.pose().translate(x1 + r, y2);
		g.pose().rotate((float) (-Math.PI / 2));
		g.fillGradient(0, 0, h, w - 2 * r, left, right);
		g.pose().popMatrix();
	}

	/** Weiches Leuchten rund um eine Fläche. */
	public static void glow(GuiGraphicsExtractor g, int x1, int y1, int x2, int y2, int size, int color) {
		if (Performance.reduced() || (color >>> 24) == 0) {
			return;
		}
		for (int row = 0; row < 3; row++) {
			int y = row == 0 ? y1 - size : row == 1 ? y1 : y2;
			int h = row == 1 ? y2 - y1 : size;
			if (h <= 0) {
				continue;
			}
			g.blit(RenderPipelines.GUI_TEXTURED, GLOW, x1 - size, y, 0, row * 32, size, h, 32, 32, 96, 96, color);
			if (row != 1 && x2 > x1) {
				g.blit(RenderPipelines.GUI_TEXTURED, GLOW, x1, y, 32, row * 32, x2 - x1, h, 32, 32, 96, 96, color);
			}
			g.blit(RenderPipelines.GUI_TEXTURED, GLOW, x2, y, 64, row * 32, size, h, 32, 32, 96, 96, color);
		}
	}

	/** Weicher runder Fleck: die vier Ecken des Leuchtens aneinandergesetzt. */
	public static void spot(GuiGraphicsExtractor g, int centerX, int centerY, int radius, int color) {
		glow(g, centerX, centerY, centerX, centerY, radius, color);
	}

	/** Das große Logo ohne Kachel, quadratisch. Nimmt das kleinste Bild, das nicht vergrößert werden muss. */
	public static void logo(GuiGraphicsExtractor g, int x, int y, int size, int color) {
		int i = 0;
		while (i < LOGOS.length - 1 && LOGO_SIZES[i] < pixels(g, size)) {
			i++;
		}
		int full = LOGO_SIZES[i];
		g.blit(RenderPipelines.GUI_TEXTURED, LOGOS[i], x, y, 0, 0, size, size, full, full, full, full, color);
	}

	/** Name des Clients in groß unter dem Logo. */
	public static void title(GuiGraphicsExtractor g, int centerX, int y, float alpha) {
		Font font = ClientFont.get(1.5f);
		String name = VantaClient.NAME.toUpperCase();
		g.pose().pushMatrix();
		g.pose().translate(centerX, y);
		g.pose().scale(1.5f);
		g.text(font, name, -font.width(name) / 2, 0, Theme.fade(Theme.TEXT, alpha), false);
		g.pose().popMatrix();
	}

	/** Zwei Lagen Rauch, die langsam aneinander vorbeiziehen. Aus im FPS-Modus und bei ClickGUI → Rauch. */
	public static void smoke(GuiGraphicsExtractor g, int width, int height, float strength) {
		if (Performance.reduced() || Modules.CLICK_GUI != null && !Modules.CLICK_GUI.smoke.isOn()) {
			return;
		}
		float seconds = (System.currentTimeMillis() % 3_600_000L) / 1000f;
		// Möglichst ein Bildpunkt je Bildschirm-Pixel, sonst wirkt der Rauch verwaschen
		float longest = Math.max(width, height);
		float size = Math.clamp(SMOKE_SIZE / (float) Minecraft.getInstance().getWindow().getGuiScale(), longest * 0.6f, longest * 1.1f);
		smokeLayer(g, width, height, Math.round(size), seconds * 0.006f, seconds * 0.010f, strength * 0.34f);
		smokeLayer(g, width, height, Math.round(size * 0.75f), 0.4f - seconds * 0.008f, seconds * 0.005f, strength * 0.16f);
	}

	private static void smokeLayer(GuiGraphicsExtractor g, int width, int height, int size, float u, float v, float alpha) {
		g.blit(RenderPipelines.GUI_TEXTURED, SMOKE, 0, 0, u % 1f * size, v % 1f * size, width, height, size, size,
			Theme.withAlpha(0xFFFFFF, Math.round(alpha * 255)));
	}

	/** Schwarzer Hintergrund mit Rauch für Hauptmenü und Ladebildschirm. */
	public static void background(GuiGraphicsExtractor g, int width, int height, float fade) {
		g.fill(0, 0, width, height, Theme.fade(Theme.BACKGROUND, fade));
		smoke(g, width, height, fade);
		int edge = Theme.fade(0xE0050505, fade);
		g.fillGradient(0, height * 2 / 3, width, height, edge & 0xFFFFFF, edge);
	}

	/** Weicher Schatten rund um ein Rechteck, etwas nach unten versetzt. */
	public static void shadow(GuiGraphicsExtractor g, int x1, int y1, int x2, int y2, int radius, float strength) {
		int inset = radius / 2; // die runden Ecken lassen sonst eine helle Stelle frei
		glow(g, x1 + inset, y1 + inset + 2, x2 - inset, y2 - inset + 2, 8 + inset, Theme.fade(0x90000000, strength));
	}

	/** Dunkler Kasten des HUDs. */
	public static void box(GuiGraphicsExtractor g, int x, int y, int w, int h) {
		roundRect(g, x, y, x + w, y + h, 4, Theme.HUD_BOX);
		if (!Performance.reduced()) {
			border(g, x, y, x + w, y + h, 4, Theme.fade(Theme.BORDER, 0.7f));
		}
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
		if (Performance.reduced()) {
			return target;
		}
		float next = current + (target - current) * (1f - (float) Math.exp(-speed * seconds));
		return Math.abs(target - next) < 0.003f ? target : next;
	}
}
