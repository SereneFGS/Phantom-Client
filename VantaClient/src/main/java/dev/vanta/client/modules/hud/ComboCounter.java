package dev.vanta.client.modules.hud;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import dev.vanta.client.gui.ClientFont;
import dev.vanta.client.gui.Draw;
import dev.vanta.client.gui.Theme;
import dev.vanta.client.hud.HudRenderer;
import dev.vanta.client.util.PvpStats;

public class ComboCounter extends HudModule {
	private int lastCombo;
	private float pop;

	public ComboCounter() {
		super("Combo", "Zählt deine Treffer am Stück, bis du selbst getroffen wirst.", 0.45, 0.75);
	}

	@Override
	protected void draw(GuiGraphicsExtractor g, int x, int y, float partialTicks) {
		Font font = ClientFont.get();
		int combo = PvpStats.combo();
		if (combo > lastCombo) {
			pop = 1f;
		}
		lastCombo = combo;
		pop = Draw.approach(pop, 0f, HudRenderer.frameSeconds(), 10f);

		String text = combo + " Combo";
		int w = font.width(text) + 10;
		int h = 14;
		int color = combo >= 5 ? Theme.accent() : combo >= 1 ? Theme.TEXT : Theme.TEXT_MUTED;
		panel(g, x + 2, y + 2, w, h);

		float scale = 1f + pop * 0.25f;
		g.pose().pushMatrix();
		g.pose().translate(x + 7, y + 5);
		g.pose().scale(scale);
		g.text(ClientFont.get(scale), text, 0, 0, color, shadow());
		g.pose().popMatrix();
		width = w + 4;
		height = h + 4;
	}
}
