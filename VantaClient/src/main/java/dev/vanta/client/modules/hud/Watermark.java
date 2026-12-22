package dev.vanta.client.modules.hud;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import dev.vanta.client.gui.ClientFont;
import dev.vanta.client.VantaClient;
import dev.vanta.client.gui.Draw;
import dev.vanta.client.gui.Theme;
import dev.vanta.client.setting.BoolSetting;

public class Watermark extends HudModule {
	private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm");

	public final BoolSetting showFps = add(new BoolSetting("FPS", "Zeigt die FPS neben dem Logo.", true));
	public final BoolSetting showTime = add(new BoolSetting("Uhrzeit", "Zeigt die aktuelle Uhrzeit.", false));

	private final List<String> info = new ArrayList<>();

	public Watermark() {
		super("Watermark", "Client-Logo oben links.", 0.0, 0.0);
		setEnabledSilently(true);
	}

	@Override
	protected boolean hiddenByCleanHud() {
		return true;
	}

	@Override
	protected void draw(GuiGraphicsExtractor g, int x, int y, float partialTicks) {
		Font font = ClientFont.get();
		x += 4;
		y += 4;

		String first = VantaClient.NAME.substring(0, VantaClient.NAME.indexOf(' '));
		String second = VantaClient.NAME.substring(first.length() + 1);
		if (textDue()) {
			info.clear();
			info.add(VantaClient.VERSION);
			if (showFps.isOn()) {
				info.add(mc.getFps() + " fps");
			}
			if (showTime.isOn()) {
				info.add(LocalTime.now().format(TIME));
			}
		}

		int h = 17;
		int w = 23 + font.width(first) + 4 + font.width(second);
		for (String text : info) {
			w += 11 + font.width(text);
		}
		w += 6;
		panel(g, x, y, w, h);

		Draw.icon(g, Draw.Icon.VANTA, x + 5, y + 2, 13, Theme.accent());
		int cx = x + 21;
		g.text(font, first, cx, y + 5, textColor(), shadow());
		cx += font.width(first) + 4;
		g.text(font, second, cx, y + 5, Theme.mix(Theme.accent(), Theme.accentSecondary(0f), 0.5f), true);
		cx += font.width(second) + 5;
		for (String text : info) {
			g.fill(cx, y + 4, cx + 1, y + h - 4, 0x38FFFFFF);
			g.text(font, text, cx + 6, y + 5, Theme.TEXT_DIM, shadow());
			cx += 11 + font.width(text);
		}

		width = w + 8;
		height = h + 8;
	}
}
