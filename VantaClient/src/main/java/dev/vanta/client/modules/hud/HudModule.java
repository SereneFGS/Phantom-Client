package dev.vanta.client.modules.hud;

import net.minecraft.client.gui.GuiGraphicsExtractor;

import dev.vanta.client.gui.Draw;
import dev.vanta.client.gui.HudEditScreen;
import dev.vanta.client.gui.Theme;
import dev.vanta.client.module.Category;
import dev.vanta.client.module.Module;
import dev.vanta.client.setting.BoolSetting;
import dev.vanta.client.setting.ColorSetting;
import dev.vanta.client.setting.NumberSetting;
import dev.vanta.client.modules.client.CleanHud;
import dev.vanta.client.modules.client.Performance;
import dev.vanta.client.setting.Setting;

/**
 * HUD-Element, das sich im Modus "HUD bearbeiten" (HudEditScreen) verschieben lässt.
 * Position wird relativ zur Bildschirmgröße gespeichert.
 *
 * Größe, Hintergrund, Textfarbe und Schatten stellt man ebenfalls im HUD-Editor ein, deshalb stehen sie nicht im
 * ClickGUI. Elemente nehmen dafür {@link #panel}, {@link #textColor()} und {@link #shadow()}. Die Größe wird hier über
 * die Matrix gemacht: {@link #draw} zeichnet immer in Originalgröße, width/height sind ungeskaliert.
 */
public abstract class HudModule extends Module {
	public final NumberSetting posX;
	public final NumberSetting posY;
	public final NumberSetting scale;
	public final NumberSetting background;
	public final ColorSetting textColor;
	public final BoolSetting shadow;

	protected int width = 10;
	protected int height = 10;

	protected HudModule(String name, String description, double defaultX, double defaultY) {
		super(name, description, Category.HUD);
		posX = add(new NumberSetting("X", "Platz auf dem Bildschirm, lässt sich unter \"HUD bearbeiten\" ziehen.", defaultX, 0, 1, 0)).visibleWhen(() -> false);
		posY = add(new NumberSetting("Y", "Platz auf dem Bildschirm, lässt sich unter \"HUD bearbeiten\" ziehen.", defaultY, 0, 1, 0)).visibleWhen(() -> false);
		scale = add(new NumberSetting("Größe", "Größe des Elements, unter \"HUD bearbeiten\" mit dem Mausrad.", 1, 0.5, 2.5, 0.05)).visibleWhen(() -> false);
		background = add(new NumberSetting("Hintergrund", "Deckkraft des Hintergrunds.", 100, 0, 100, 25)).visibleWhen(() -> false);
		textColor = add(new ColorSetting("Textfarbe", "Farbe der Schrift.", Theme.TEXT)).visibleWhen(() -> false);
		shadow = add(new BoolSetting("Schatten", "Schatten unter der Schrift.", true)).visibleWhen(() -> false);
	}

	/** Zeichnet das Element an (x, y) und setzt width/height. */
	protected abstract void draw(GuiGraphicsExtractor g, int x, int y, float partialTicks);

	public int getX(int screenW) {
		return (int) Math.round(Math.clamp(posX.get(), 0, 1) * Math.max(0, screenW - getWidth()));
	}

	public int getY(int screenH) {
		return (int) Math.round(Math.clamp(posY.get(), 0, 1) * Math.max(0, screenH - getHeight()));
	}

	/** Breite auf dem Bildschirm, mit Größe. */
	public int getWidth() {
		return (int) Math.ceil(width * scale.get());
	}

	public int getHeight() {
		return (int) Math.ceil(height * scale.get());
	}

	public void setPixelPos(int x, int y, int screenW, int screenH) {
		int maxX = Math.max(1, screenW - getWidth());
		int maxY = Math.max(1, screenH - getHeight());
		posX.set(Math.clamp(x / (double) maxX, 0, 1));
		posY.set(Math.clamp(y / (double) maxY, 0, 1));
	}

	public void resetPosition() {
		posX.reset();
		posY.reset();
	}

	/** Größe, Hintergrund, Textfarbe und Schatten zurück auf Standard. */
	public void resetStyle() {
		scale.reset();
		background.reset();
		textColor.reset();
		shadow.reset();
	}

	@Override
	public void onRender2D(GuiGraphicsExtractor g, float partialTicks) {
		if (!inGame() || hiddenByCleanHud() && CleanHud.active() && !(mc.screen instanceof HudEditScreen)) {
			return;
		}
		int x = getX(g.guiWidth());
		int y = getY(g.guiHeight());
		float s = scale.getFloat();
		if (Math.abs(s - 1f) < 1e-3f) {
			draw(g, x, y, partialTicks);
			return;
		}
		g.pose().pushMatrix();
		g.pose().translate(x, y);
		g.pose().scale(s);
		try {
			draw(g, 0, 0, partialTicks);
		} finally {
			g.pose().popMatrix();
		}
	}

	/** Verschwindet dieses Element mit "Clean HUD"? Normalerweise ja, wenn Clean HUD alle Elemente ausblendet. */
	protected boolean hiddenByCleanHud() {
		return CleanHud.hidesAllHud();
	}

	private int textTick = Integer.MIN_VALUE;
	private int textSettings = -1;

	/**
	 * Müssen die Texte neu gebaut werden? Das ist alle paar Ticks so (Leistung → Texte alle) und sofort nach einer
	 * geänderten Einstellung. Nur einmal pro Bild aufrufen.
	 */
	protected final boolean textDue() {
		int tick = mc.player == null ? 0 : mc.player.tickCount;
		int age = tick - textTick;
		if (age >= 0 && age < Performance.textTicks() && textSettings == Setting.version()) {
			return false;
		}
		textTick = tick;
		textSettings = Setting.version();
		return true;
	}

	/** Schriftfarbe aus dem HUD-Editor. */
	protected int textColor() {
		return textColor.getArgb() | 0xFF000000;
	}

	protected boolean shadow() {
		return shadow.isOn();
	}

	/** Farbe des Hintergrunds mit der Deckkraft aus dem HUD-Editor. */
	protected int boxColor() {
		return Theme.fade(Theme.HUD_BOX, background.getFloat() / 100f);
	}

	/** Dunkler Kasten im Client-Stil, mit der eingestellten Deckkraft. */
	protected void panel(GuiGraphicsExtractor g, int x, int y, int w, int h) {
		if (background.get() > 0) {
			Draw.roundRect(g, x, y, x + w, y + h, 4, boxColor());
		}
	}
}
