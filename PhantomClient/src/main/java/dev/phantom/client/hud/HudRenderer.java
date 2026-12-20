package dev.phantom.client.hud;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import dev.phantom.client.PhantomClient;
import dev.phantom.client.gui.HudEditScreen;
import dev.phantom.client.module.Module;
import dev.phantom.client.module.Modules;
import dev.phantom.client.modules.hud.HudModule;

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
		Minecraft mc = Minecraft.getInstance();
		if (mc.options.hideGui || mc.player == null || !Modules.isReady()) {
			return;
		}
		if (mc.debugEntries.isOverlayVisible()) {
			return;
		}
		float partialTicks = deltaTracker.getGameTimeDeltaPartialTick(true);
		boolean editing = mc.screen instanceof HudEditScreen; // dort sieht man auch ausgeschaltete Elemente
		for (Module m : Modules.all()) {
			if (m.isEnabled() || editing && m instanceof HudModule) {
				try {
					m.onRender2D(graphics, partialTicks);
				} catch (RuntimeException e) {
					PhantomClient.LOGGER.error("Fehler im HUD von {}", m.getName(), e);
				}
				graphics.guiRenderState.up();
			}
		}
		Notifications.render(graphics);
	}
}
