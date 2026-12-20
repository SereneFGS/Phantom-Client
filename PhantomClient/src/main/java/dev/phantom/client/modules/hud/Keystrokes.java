package dev.phantom.client.modules.hud;

import java.util.HashMap;
import java.util.Map;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import dev.phantom.client.gui.Draw;
import dev.phantom.client.gui.QuadBatch;
import dev.phantom.client.gui.Theme;
import dev.phantom.client.hud.HudRenderer;
import dev.phantom.client.setting.BoolSetting;
import dev.phantom.client.util.ClickCounter;

public class Keystrokes extends HudModule {
	public final BoolSetting mouse = add(new BoolSetting("Maustasten", "LMB/RMB mit CPS anzeigen.", true));
	public final BoolSetting space = add(new BoolSetting("Leertaste", "Auch die Leertaste anzeigen.", true));

	private final Map<String, Float> press = new HashMap<>();

	public Keystrokes() {
		super("Keystrokes", "Zeigt gedrückte Tasten (WASD, Maus, Leertaste).", 0.99, 0.2);
	}

	private void key(QuadBatch boxes, GuiGraphicsExtractor g, Font font, String id, String label, boolean down, int x, int y, int w,
		int h) {
		float p = Draw.approach(press.getOrDefault(id, 0f), down ? 1f : 0f, HudRenderer.frameSeconds(), 20f);
		press.put(id, p);

		boxes.round(x, y, x + w, y + h, 3, Theme.mix(Theme.HUD_BOX, 0xD0F2F2F6, p));
		// Gedrückt: helle Taste mit dunkler Schrift
		g.text(font, label, x + (w - font.width(label) + 1) / 2, y + (h - 7) / 2, Theme.mix(Theme.TEXT, 0xFF16161C, p),
			p < 0.5f);
	}

	private static boolean down(KeyMapping k) {
		return k.isDown();
	}

	@Override
	protected void draw(GuiGraphicsExtractor g, int x, int y, float partialTicks) {
		Font font = mc.font;
		QuadBatch boxes = QuadBatch.begin();
		int s = 22;
		int gap = 2;
		int total = s * 3 + gap * 2;
		int ox = x + 2;
		int oy = y + 2;

		key(boxes, g, font, "w", "W", down(mc.options.keyUp), ox + s + gap, oy, s, s);
		oy += s + gap;
		key(boxes, g, font, "a", "A", down(mc.options.keyLeft), ox, oy, s, s);
		key(boxes, g, font, "s", "S", down(mc.options.keyDown), ox + s + gap, oy, s, s);
		key(boxes, g, font, "d", "D", down(mc.options.keyRight), ox + (s + gap) * 2, oy, s, s);
		oy += s + gap;

		if (mouse.isOn()) {
			int mw = (total - gap) / 2;
			key(boxes, g, font, "lmb", "LMB " + ClickCounter.left(), down(mc.options.keyAttack), ox, oy, mw, s - 4);
			key(boxes, g, font, "rmb", "RMB " + ClickCounter.right(), down(mc.options.keyUse), ox + mw + gap, oy, total - mw - gap,
				s - 4);
			oy += s - 4 + gap;
		}
		if (space.isOn()) {
			key(boxes, g, font, "space", "", down(mc.options.keyJump), ox, oy, total, 12);
			// Strich statt Text, in der Farbe der Schrift
			boxes.fill(ox + total / 2 - 10, oy + 5, ox + total / 2 + 10, oy + 7,
				Theme.mix(Theme.TEXT, 0xFF16161C, press.get("space")));
			oy += 12 + gap;
		}

		boxes.end(g);
		width = total + 4;
		height = oy - y;
	}
}
