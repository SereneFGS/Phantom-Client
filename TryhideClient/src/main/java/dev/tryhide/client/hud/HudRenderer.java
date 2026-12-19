package dev.tryhide.client.hud;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import dev.tryhide.client.TryhideClient;
import dev.tryhide.client.module.Module;
import dev.tryhide.client.module.Modules;

public final class HudRenderer {
	private HudRenderer() {
	}

	public static void render(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.options.hideGui || mc.player == null || !Modules.isReady()) {
			return;
		}
		if (mc.debugEntries.isOverlayVisible()) {
			return;
		}
		float partialTicks = deltaTracker.getGameTimeDeltaPartialTick(true);
		for (Module m : Modules.all()) {
			if (m.isEnabled()) {
				try {
					m.onRender2D(graphics, partialTicks);
				} catch (RuntimeException e) {
					TryhideClient.LOGGER.error("Fehler im HUD von {}", m.getName(), e);
				}
				graphics.guiRenderState.up();
			}
		}
		Notifications.render(graphics);
	}
}
