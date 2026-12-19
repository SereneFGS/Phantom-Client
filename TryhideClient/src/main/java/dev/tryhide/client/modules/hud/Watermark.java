package dev.tryhide.client.modules.hud;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import dev.tryhide.client.TryhideClient;
import dev.tryhide.client.gui.Theme;
import dev.tryhide.client.setting.BoolSetting;

public class Watermark extends HudModule {
	private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm");

	public final BoolSetting showFps = add(new BoolSetting("FPS", "Zeigt die FPS neben dem Logo.", true));
	public final BoolSetting showTime = add(new BoolSetting("Uhrzeit", "Zeigt die aktuelle Uhrzeit.", false));

	public Watermark() {
		super("Watermark", "Client-Logo oben links.", 0.0, 0.0);
		setEnabledSilently(true);
	}

	@Override
	protected void draw(GuiGraphicsExtractor g, int x, int y, float partialTicks) {
		Font font = mc.font;
		x += 4;
		y += 4;

		String logo = TryhideClient.NAME;
		StringBuilder info = new StringBuilder(" " + TryhideClient.VERSION);
		if (showFps.isOn()) {
			info.append("  ").append(mc.getFps()).append(" fps");
		}
		if (showTime.isOn()) {
			info.append("  ").append(LocalTime.now().format(TIME));
		}

		float scale = 1.5f;
		int logoW = Math.round(font.width(logo) * scale);
		int infoW = font.width(info.toString());
		int w = logoW + infoW + 12;
		int h = 20;

		panel(g, x, y, w, h, Theme.wave(0f));

		g.pose().pushMatrix();
		g.pose().translate(x + 6, y + 5);
		g.pose().scale(scale);
		int cx = 0;
		for (int i = 0; i < logo.length(); i++) {
			String ch = String.valueOf(logo.charAt(i));
			g.text(font, ch, cx, 0, Theme.wave(i * 0.08f), true);
			cx += font.width(ch);
		}
		g.pose().popMatrix();

		g.text(font, info.toString(), x + 6 + logoW, y + 8, Theme.TEXT_DIM, true);

		width = w + 8;
		height = h + 8;
	}
}
