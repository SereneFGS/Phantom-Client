package dev.vanta.client.modules.hud;

import java.util.HashMap;
import java.util.Map;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import dev.vanta.client.gui.ClientFont;
import dev.vanta.client.gui.Draw;
import dev.vanta.client.gui.QuadBatch;
import dev.vanta.client.gui.Theme;
import dev.vanta.client.hud.HudRenderer;
import dev.vanta.client.setting.BoolSetting;
import dev.vanta.client.util.ClickCounter;

public class Keystrokes extends HudModule {
	public final BoolSetting mouse = add(new BoolSetting("Maustasten", "LMB/RMB mit CPS anzeigen.", true));
	public final BoolSetting space = add(new BoolSetting("Leertaste", "Auch die Leertaste anzeigen.", true));
	public final BoolSetting glow = add(new BoolSetting("Leuchten", "Gedrückte Tasten leuchten in der Akzentfarbe.", true));

	private final Map<String, Float> press = new HashMap<>();

	public Keystrokes() {
		super("Keystrokes", "Zeigt gedrückte Tasten (WASD, Maus, Leertaste).", 0.99, 0.2);
	}

	private void key(QuadBatch boxes, Font font, String id, String label, boolean down, int x, int y, int w,
		int h) {
		float p = Draw.approach(press.getOrDefault(id, 0f), down ? 1f : 0f, HudRenderer.frameSeconds(), 20f);
		press.put(id, p);

		if (glow.isOn() && p > 0.01f) {
			boxes.round(x - 2, y - 2, x + w + 2, y + h + 2, 6, Theme.withAlpha(Theme.accent(), Math.round(0x50 * p)));
		}
		boxes.round(x, y, x + w, y + h, 4, Theme.mix(boxColor(), 0xD0F2F2F2, p));
		// Gedrückt: helle Taste mit dunkler Schrift
		boxes.text(label, x + (w - font.width(label) + 1) / 2, y + (h - 7) / 2, 1f, Theme.mix(textColor(), 0xFF101010, p),
			shadow() && p < 0.5f);
	}

	private static boolean down(KeyMapping k) {
		return k.isDown();
	}

	@Override
	protected void draw(GuiGraphicsExtractor g, int x, int y, float partialTicks) {
		Font font = ClientFont.get();
		QuadBatch boxes = QuadBatch.begin();
		int s = 22;
		int gap = 2;
		int total = s * 3 + gap * 2;
		int ox = x + 2;
		int oy = y + 2;

		key(boxes, font, "w", "W", down(mc.options.keyUp), ox + s + gap, oy, s, s);
		oy += s + gap;
		key(boxes, font, "a", "A", down(mc.options.keyLeft), ox, oy, s, s);
		key(boxes, font, "s", "S", down(mc.options.keyDown), ox + s + gap, oy, s, s);
		key(boxes, font, "d", "D", down(mc.options.keyRight), ox + (s + gap) * 2, oy, s, s);
		oy += s + gap;

		if (mouse.isOn()) {
			int mw = (total - gap) / 2;
			key(boxes, font, "lmb", "LMB " + ClickCounter.left(), down(mc.options.keyAttack), ox, oy, mw, s - 4);
			key(boxes, font, "rmb", "RMB " + ClickCounter.right(), down(mc.options.keyUse), ox + mw + gap, oy, total - mw - gap,
				s - 4);
			oy += s - 4 + gap;
		}
		if (space.isOn()) {
			key(boxes, font, "space", "", down(mc.options.keyJump), ox, oy, total, 12);
			// Strich statt Text, in der Farbe der Schrift
			boxes.fill(ox + total / 2 - 10, oy + 5, ox + total / 2 + 10, oy + 7,
				Theme.mix(Theme.TEXT, 0xFF101010, press.get("space")));
			oy += 12 + gap;
		}

		boxes.end(g);
		width = total + 4;
		height = oy - y;
	}
}
