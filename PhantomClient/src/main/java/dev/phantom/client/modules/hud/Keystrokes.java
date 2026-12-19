package dev.phantom.client.modules.hud;

import java.util.HashMap;
import java.util.Map;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import dev.phantom.client.gui.Theme;
import dev.phantom.client.setting.BoolSetting;
import dev.phantom.client.util.ClickCounter;

public class Keystrokes extends HudModule {
	public final BoolSetting mouse = add(new BoolSetting("Maustasten", "LMB/RMB mit CPS anzeigen.", true));
	public final BoolSetting space = add(new BoolSetting("Leertaste", "", true));

	private final Map<String, Float> press = new HashMap<>();

	public Keystrokes() {
		super("Keystrokes", "Zeigt gedrückte Tasten (WASD, Maus, Leertaste).", 0.01, 0.35);
	}

	private void key(GuiGraphicsExtractor g, Font font, String id, String label, boolean down, int x, int y, int w,
		int h) {
		float p = press.getOrDefault(id, 0f);
		p += ((down ? 1f : 0f) - p) * 0.35f;
		press.put(id, p);

		int bg = Theme.mix(0xA0101014, Theme.withAlpha(Theme.accent(), 0xD0), p);
		g.fill(x, y, x + w, y + h, bg);
		int tc = Theme.mix(Theme.TEXT, 0xFFFFFFFF, p);
		int tw = font.width(label);
		g.text(font, label, x + (w - tw) / 2, y + (h - 8) / 2, tc, true);
	}

	private static boolean down(KeyMapping k) {
		return k.isDown();
	}

	@Override
	protected void draw(GuiGraphicsExtractor g, int x, int y, float partialTicks) {
		Font font = mc.font;
		int s = 22;
		int gap = 2;
		int total = s * 3 + gap * 2;
		int ox = x + 2;
		int oy = y + 2;

		key(g, font, "w", "W", down(mc.options.keyUp), ox + s + gap, oy, s, s);
		oy += s + gap;
		key(g, font, "a", "A", down(mc.options.keyLeft), ox, oy, s, s);
		key(g, font, "s", "S", down(mc.options.keyDown), ox + s + gap, oy, s, s);
		key(g, font, "d", "D", down(mc.options.keyRight), ox + (s + gap) * 2, oy, s, s);
		oy += s + gap;

		if (mouse.isOn()) {
			int mw = (total - gap) / 2;
			key(g, font, "lmb", "LMB " + ClickCounter.left(), down(mc.options.keyAttack), ox, oy, mw, s - 4);
			key(g, font, "rmb", "RMB " + ClickCounter.right(), down(mc.options.keyUse), ox + mw + gap, oy, total - mw - gap,
				s - 4);
			oy += s - 4 + gap;
		}
		if (space.isOn()) {
			key(g, font, "space", "Space", down(mc.options.keyJump), ox, oy, total, 12);
			oy += 12 + gap;
		}

		width = total + 4;
		height = oy - y;
	}
}
