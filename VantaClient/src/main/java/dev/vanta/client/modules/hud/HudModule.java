package dev.vanta.client.modules.hud;

import net.minecraft.client.gui.GuiGraphicsExtractor;

import dev.vanta.client.gui.Draw;
import dev.vanta.client.gui.HudEditScreen;
import dev.vanta.client.module.Category;
import dev.vanta.client.module.Module;
import dev.vanta.client.setting.NumberSetting;
import dev.vanta.client.modules.client.CleanHud;
import dev.vanta.client.modules.client.Performance;
import dev.vanta.client.setting.Setting;

/**
 * HUD-Element, das sich im Modus "HUD bearbeiten" (HudEditScreen) verschieben lässt.
 * Position wird relativ zur Bildschirmgröße gespeichert.
 */
public abstract class HudModule extends Module {
	public final NumberSetting posX;
	public final NumberSetting posY;

	protected int width = 10;
	protected int height = 10;

	protected HudModule(String name, String description, double defaultX, double defaultY) {
		super(name, description, Category.HUD);
		posX = add(new NumberSetting("X", "Platz auf dem Bildschirm, lässt sich unter \"HUD bearbeiten\" ziehen.", defaultX, 0, 1, 0)).visibleWhen(() -> false);
		posY = add(new NumberSetting("Y", "Platz auf dem Bildschirm, lässt sich unter \"HUD bearbeiten\" ziehen.", defaultY, 0, 1, 0)).visibleWhen(() -> false);
	}

	/** Zeichnet das Element an (x, y) und setzt width/height. */
	protected abstract void draw(GuiGraphicsExtractor g, int x, int y, float partialTicks);

	public int getX(int screenW) {
		return (int) Math.round(Math.clamp(posX.get(), 0, 1) * Math.max(0, screenW - width));
	}

	public int getY(int screenH) {
		return (int) Math.round(Math.clamp(posY.get(), 0, 1) * Math.max(0, screenH - height));
	}

	public int getWidth() {
		return width;
	}

	public int getHeight() {
		return height;
	}

	public void setPixelPos(int x, int y, int screenW, int screenH) {
		int maxX = Math.max(1, screenW - width);
		int maxY = Math.max(1, screenH - height);
		posX.set(Math.clamp(x / (double) maxX, 0, 1));
		posY.set(Math.clamp(y / (double) maxY, 0, 1));
	}

	public void resetPosition() {
		posX.reset();
		posY.reset();
	}

	@Override
	public void onRender2D(GuiGraphicsExtractor g, float partialTicks) {
		if (!inGame() || hiddenByCleanHud() && CleanHud.active() && !(mc.screen instanceof HudEditScreen)) {
			return;
		}
		draw(g, getX(g.guiWidth()), getY(g.guiHeight()), partialTicks);
	}

	/** Verschwindet dieses Element mit "Clean HUD"? */
	protected boolean hiddenByCleanHud() {
		return false;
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

	/** Dunkler Kasten im Client-Stil. */
	protected static void panel(GuiGraphicsExtractor g, int x, int y, int w, int h) {
		Draw.box(g, x, y, w, h);
	}
}
