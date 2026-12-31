package dev.vanta.client.modules.hud;

import java.util.ArrayList;
import java.util.List;

import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffectUtil;

import dev.vanta.client.gui.ClientFont;
import dev.vanta.client.gui.Theme;

public class PotionHud extends HudModule {
	private static final String[] ROMAN = {"", " II", " III", " IV", " V", " VI", " VII", " VIII", " IX", " X"};

	public PotionHud() {
		super("PotionHUD", "Zeigt aktive Effekte mit Restzeit.", 0.99, 0.45);
	}

	/** Früher ein Schalter mit demselben Namen wie die Deckkraft aus dem HUD-Editor. Aus heißt jetzt 0 %. */
	@Override
	public void migrate(JsonObject settings) {
		if (settings.get(background.getName()) instanceof JsonPrimitive old && old.isBoolean()) {
			background.set(old.getAsBoolean() ? 100.0 : 0.0);
		}
	}

	private final List<String> names = new ArrayList<>();
	private final List<String> times = new ArrayList<>();
	private final List<Integer> colors = new ArrayList<>();

	@Override
	protected void draw(GuiGraphicsExtractor g, int x, int y, float partialTicks) {
		Font font = ClientFont.get();
		if (textDue()) {
			names.clear();
			times.clear();
			colors.clear();
			float tickrate = mc.level.tickRateManager().tickrate();
			for (MobEffectInstance effect : mc.player.getActiveEffects()) {
				int amp = effect.getAmplifier();
				String level = amp >= 0 && amp < ROMAN.length ? ROMAN[amp] : " " + (amp + 1);
				names.add(I18n.get(effect.getEffect().value().getDescriptionId()) + level);
				times.add(MobEffectUtil.formatDuration(effect, 1.0f, tickrate).getString());
				colors.add(0xFF000000 | effect.getEffect().value().getColor());
			}
		}

		if (names.isEmpty()) {
			width = 60;
			height = 12;
			return;
		}

		int w = 0;
		for (int i = 0; i < names.size(); i++) {
			w = Math.max(w, font.width(names.get(i)) + font.width(times.get(i)) + 18);
		}
		int h = names.size() * 10 + 6;
		int px = x + 2;
		int py = y + 2;
		panel(g, px, py, w, h);
		int ly = py + 4;
		for (int i = 0; i < names.size(); i++) {
			g.fill(px + 4, ly, px + 5, ly + 8, colors.get(i));
			g.text(font, names.get(i), px + 8, ly, textColor(), shadow());
			String t = times.get(i);
			g.text(font, t, px + w - 4 - font.width(t), ly, Theme.TEXT_DIM, shadow());
			ly += 10;
		}
		width = w + 4;
		height = h + 4;
	}
}
