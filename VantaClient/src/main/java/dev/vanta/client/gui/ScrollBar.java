package dev.vanta.client.gui;

import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * Scrollbalken am rechten Rand einer Liste, mit der Maus ziehbar. Pro Bild ruft die Liste {@link #layout} und
 * {@link #draw} auf, beim Klick {@link #press} und solange die Taste gedrückt ist {@link #scrollAt}.
 */
final class ScrollBar {
	/** So breit ist der Streifen, in dem man den Balken greifen kann. Der Balken selbst ist schmaler. */
	static final int GRAB_W = 7;
	private static final int MIN_LENGTH = 12;

	private int right;
	private int top;
	private int height;
	private int length;
	private int y;
	/** So viele Pixel der Liste sind gerade nicht zu sehen, 0 = kein Balken. */
	private float hidden;
	private boolean held;
	private double grabOffset;

	void layout(int right, int top, int height, float content, float scroll) {
		this.right = right;
		this.top = top;
		this.height = height;
		hidden = Math.max(0, content - height);
		length = Math.min(height, Math.max(MIN_LENGTH, Math.round(height * height / Math.max(1f, content))));
		y = top + (hidden > 0 ? Math.round((height - length) * Math.clamp(scroll / hidden, 0f, 1f)) : 0);
	}

	boolean isVisible() {
		return hidden > 0 && height > 0;
	}

	boolean isHeld() {
		return held;
	}

	boolean contains(double mx, double my) {
		return isVisible() && mx >= right - GRAB_W && mx < right && my >= top && my < top + height;
	}

	/** Greift den Balken. Ein Klick daneben holt ihn mit der Mitte zur Maus. */
	void press(double my) {
		held = true;
		grabOffset = my >= y && my < y + length ? my - y : length / 2.0;
	}

	void release() {
		held = false;
	}

	/** Scrollstand, bei dem der gegriffene Balken unter der Maus liegt. */
	float scrollAt(double my) {
		int way = height - length;
		return way <= 0 ? 0 : (float) Math.clamp((my - grabOffset - top) / way, 0, 1) * hidden;
	}

	void draw(GuiGraphicsExtractor g, int mx, int my, float fade) {
		if (!isVisible()) {
			return;
		}
		boolean active = held || contains(mx, my);
		Draw.roundRect(g, right - (active ? 4 : 3), y, right - 1, y + length, 1,
			Theme.fade(held ? 0xD0FFFFFF : active ? 0x98FFFFFF : 0x58FFFFFF, fade));
	}
}
