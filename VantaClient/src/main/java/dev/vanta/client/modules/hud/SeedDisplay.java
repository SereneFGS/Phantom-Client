package dev.vanta.client.modules.hud;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.server.IntegratedServer;

import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;

import dev.vanta.client.gui.ClientFont;
import dev.vanta.client.gui.Theme;
import dev.vanta.client.setting.BoolSetting;
import dev.vanta.client.util.Chat;
import dev.vanta.client.util.Lang;

/** Zeigt den Seed der Welt. Nur im Einzelspieler bekannt. Befehl /tseed kopiert ihn. */
public class SeedDisplay extends HudModule {
	public final BoolSetting showOnServers = add(new BoolSetting("Auf Servern zeigen",
		"Auf Servern \"unbekannt\" anzeigen statt auszublenden.", false));

	public SeedDisplay() {
		super("Seed-Anzeige", "Zeigt den Seed der Welt (nur Einzelspieler). /tseed kopiert ihn.", 0.0, 0.12);
	}

	/** Seed der aktuellen Welt oder null, wenn er unbekannt ist (Server). */
	public static Long currentSeed() {
		Minecraft mc = Minecraft.getInstance();
		IntegratedServer server = mc.getSingleplayerServer();
		if (server == null || mc.level == null) {
			return null;
		}
		try {
			return server.overworld().getSeed();
		} catch (RuntimeException e) {
			return null;
		}
	}

	@Override
	protected void draw(GuiGraphicsExtractor g, int x, int y, float partialTicks) {
		Long seed = currentSeed();
		if (seed == null && !showOnServers.isOn()) {
			width = 0;
			height = 0;
			return;
		}
		Font font = ClientFont.get();
		String value = seed == null ? Lang.tr("unbekannt (Server)") : Long.toString(seed);
		String label = "Seed ";
		int w = font.width(label + value) + 10;
		int h = 14;
		panel(g, x + 2, y + 2, w, h);
		g.text(font, label, x + 7, y + 5, Theme.TEXT_DIM, shadow());
		g.text(font, value, x + 7 + font.width(label), y + 5, seed == null ? Theme.TEXT_MUTED : textColor(), shadow());
		width = w + 4;
		height = h + 4;
	}

	public static void registerCommands() {
		ClientCommandRegistrationCallback.EVENT.register((dispatcher, buildContext) -> dispatcher.register(
			ClientCommands.literal("tseed").executes(ctx -> {
				Long seed = currentSeed();
				if (seed == null) {
					ctx.getSource().sendError(Chat.prefixed(
						"Seed ist nur im Einzelspieler bekannt. Server schicken ihn nicht an den Client."));
					return 0;
				}
				Minecraft.getInstance().keyboardHandler.setClipboard(Long.toString(seed));
				ctx.getSource().sendFeedback(Chat.prefixed("Seed §e%s§r in die Zwischenablage kopiert.", seed));
				return 1;
			})));
	}
}
