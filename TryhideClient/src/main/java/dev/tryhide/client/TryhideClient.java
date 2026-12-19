package dev.tryhide.client;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.ClientTooltipComponentCallback;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.fabricmc.loader.api.FabricLoader;

import dev.tryhide.client.blocksearch.BlockSearchList;
import dev.tryhide.client.blocksearch.JunkList;
import dev.tryhide.client.config.Config;
import dev.tryhide.client.gui.ClickGuiScreen;
import dev.tryhide.client.hud.HudRenderer;
import dev.tryhide.client.macros.MacroManager;
import dev.tryhide.client.module.Module;
import dev.tryhide.client.module.Modules;
import dev.tryhide.client.modules.hud.SeedDisplay;
import dev.tryhide.client.render.TryhideRenderTypes;
import dev.tryhide.client.render.Render3D;
import dev.tryhide.client.render.ShulkerTooltip;
import dev.tryhide.client.util.PopTracker;
import dev.tryhide.client.util.PvpStats;
import dev.tryhide.client.waypoints.WaypointManager;

public class TryhideClient implements ClientModInitializer {
	public static final String MOD_ID = "tryhideclient";
	public static final String NAME = "Tryhide";
	/** Version aus fabric.mod.json (setzt build.gradle beim Bauen), z. B. "v1.0.0" oder "v1.0.0-dev". */
	public static final String VERSION = "v" + FabricLoader.getInstance().getModContainer(MOD_ID).orElseThrow()
		.getMetadata().getVersion().getFriendlyString();
	public static final Logger LOGGER = LoggerFactory.getLogger("Tryhide Client");

	private static boolean openGuiRequested;
	private static int autosaveTimer;

	@Override
	public void onInitializeClient() {
		TryhideRenderTypes.init();
		Modules.init();
		Config.load();
		WaypointManager.load();
		WaypointManager.registerCommands();
		BlockSearchList.load();
		BlockSearchList.registerCommands();
		SeedDisplay.registerCommands();
		JunkList.load();
		JunkList.registerCommands();
		MacroManager.load();
		MacroManager.registerCommands();

		ClientTooltipComponentCallback.EVENT.register(
			data -> data instanceof ShulkerTooltip.Data d ? new ShulkerTooltip.Component(d) : null);

		ClientTickEvents.END_CLIENT_TICK.register(TryhideClient::onTick);

		HudElementRegistry.addLast(Identifier.fromNamespaceAndPath(MOD_ID, "hud"), HudRenderer::render);

		LevelRenderEvents.END_MAIN.register(context -> {
			Minecraft mc = Minecraft.getInstance();
			if (mc.player == null || mc.level == null) {
				return;
			}
			Vec3 camera = context.levelState().cameraRenderState.pos;
			float partialTicks = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
			float yaw = mc.gameRenderer.getMainCamera().yRot();
			float pitch = mc.gameRenderer.getMainCamera().xRot();
			Render3D render = new Render3D(context.poseStack(), context.bufferSource(), camera, yaw, pitch,
				partialTicks);
			for (Module m : Modules.all()) {
				if (m.isEnabled()) {
					try {
						m.onRender3D(render);
					} catch (RuntimeException e) {
						LOGGER.error("Fehler beim Rendern von {}", m.getName(), e);
					}
				}
			}
			render.flush();
		});

		ClientLifecycleEvents.CLIENT_STOPPING.register(client -> Config.save());

		LOGGER.info("{} {} geladen", NAME, VERSION);
	}

	private static void onTick(Minecraft mc) {
		PvpStats.tick();
		PopTracker.tick();
		if (openGuiRequested) {
			openGuiRequested = false;
			if (mc.screen == null) {
				Modules.releaseHoldKeys();
				mc.setScreen(new ClickGuiScreen());
			}
		}

		for (Module m : Modules.all()) {
			if (m.isEnabled()) {
				try {
					m.onTick();
				} catch (RuntimeException e) {
					LOGGER.error("Fehler im Tick von {}", m.getName(), e);
				}
			}
		}

		if (++autosaveTimer >= 20 * 60) {
			autosaveTimer = 0;
			Config.save();
		}
	}

	/** Öffnet das ClickGUI im nächsten Tick (nicht mitten in der Tastenverarbeitung). */
	public static void requestOpenGui() {
		openGuiRequested = true;
	}
}
