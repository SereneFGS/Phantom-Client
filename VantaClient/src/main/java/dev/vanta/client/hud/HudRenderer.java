package dev.vanta.client.hud;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import dev.vanta.client.gui.ClientFont;
import dev.vanta.client.gui.HudEditScreen;
import dev.vanta.client.module.Module;
import dev.vanta.client.module.Modules;
import dev.vanta.client.gui.QuadBatch;
import dev.vanta.client.gui.Theme;
import dev.vanta.client.module.ModuleRunner;
import dev.vanta.client.util.Lang;

public final class HudRenderer {
	private HudRenderer() {
	}

	private static long lastFrame = System.nanoTime();
	private static float frameSeconds;

	/** Zeit seit dem letzten Bild in Sekunden, für Animationen unabhängig von der Bildrate. */
	public static float frameSeconds() {
		return frameSeconds;
	}

	public static void render(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker) {
		long now = System.nanoTime();
		frameSeconds = Math.min(0.1f, (now - lastFrame) / 1_000_000_000f);
		lastFrame = now;
		QuadBatch.newFrame();
		Minecraft mc = Minecraft.getInstance();
		if (mc.options.hideGui || mc.player == null || !Modules.isReady()) {
			return;
		}
		if (mc.debugEntries.isOverlayVisible()) {
			return;
		}
		float partialTicks = deltaTracker.getGameTimeDeltaPartialTick(true);
		boolean editing = mc.screen instanceof HudEditScreen; // dort sieht man auch ausgeschaltete Elemente
		ModuleRunner.renderHud(graphics, partialTicks, editing);
		drawCosts(graphics);
		Notifications.render(graphics);
	}

	/** Die teuersten Module am linken Rand, wenn unter "Leistung" eingeschaltet. */
	private static void drawCosts(GuiGraphicsExtractor g) {
		if (Modules.PERFORMANCE == null || !Modules.PERFORMANCE.showCosts.isOn()) {
			return;
		}
		var font = ClientFont.get();
		QuadBatch batch = QuadBatch.begin();
		int y = g.guiHeight() / 3;
		batch.fill(2, y - 2, 172, y + 11 * 11, Theme.HUD_BOX);
		batch.text(Lang.tr("Modul"), 6, y, 1f, Theme.TEXT_DIM);
		batch.text(Lang.tr("µs/Bild"), 104, y, 1f, Theme.TEXT_DIM);
		batch.text("µs/Tick", 140, y, 1f, Theme.TEXT_DIM);
		for (var entry : ModuleRunner.mostExpensive(10)) {
			y += 11;
			batch.text(entry.getKey().getTitle(), 6, y, 1f, Theme.TEXT);
			batch.text(Long.toString(Math.round(entry.getValue().frame / 1000)), 104, y, 1f, Theme.TEXT);
			batch.text(Long.toString(Math.round(entry.getValue().tick / 1000)), 140, y, 1f, Theme.TEXT);
		}
		batch.end(g);
	}
}
