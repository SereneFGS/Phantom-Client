package dev.vanta.client;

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

import dev.vanta.client.blocksearch.BlockSearchList;
import dev.vanta.client.blocksearch.JunkList;
import dev.vanta.client.config.Config;
import dev.vanta.client.gui.ClickGuiScreen;
import dev.vanta.client.hud.HudRenderer;
import dev.vanta.client.macros.MacroManager;
import dev.vanta.client.module.ModuleRunner;
import dev.vanta.client.module.Modules;
import dev.vanta.client.modules.hud.SeedDisplay;
import dev.vanta.client.render.VantaRenderTypes;
import dev.vanta.client.modules.client.Performance;
import dev.vanta.client.render.Render3D;
import dev.vanta.client.render.ShulkerTooltip;
import dev.vanta.client.util.ChunkWatcher;
import dev.vanta.client.util.PopTracker;
import dev.vanta.client.util.PvpStats;
import dev.vanta.client.util.Rotations;
import dev.vanta.client.util.Smash;
import dev.vanta.client.waypoints.WaypointManager;
import dev.vanta.client.gui.WelcomeScreen;

public class VantaClient implements ClientModInitializer {
	public static final String MOD_ID = "vantaclient";
	public static final String NAME = "Vanta Client";
	/** Version aus fabric.mod.json (setzt build.gradle beim Bauen), z. B. "v1.0.0" oder "v1.0.0-dev". */
	public static final String VERSION = "v" + FabricLoader.getInstance().getModContainer(MOD_ID).orElseThrow()
		.getMetadata().getVersion().getFriendlyString();
	public static final Logger LOGGER = LoggerFactory.getLogger("Vanta Client");

	private static final Render3D RENDER = new Render3D();

	private static boolean openGuiRequested;
	private static int autosaveTimer;

	@Override
	public void onInitializeClient() {
		VantaRenderTypes.init();
		ChunkWatcher.init();
		Modules.init();
		Config.copyOldFiles();
		Config.load();
		WaypointManager.load();
		WaypointManager.registerCommands();
		BlockSearchList.load();
		Modules.BLOCK_SEARCH.migrateCustomBlocks();
		BlockSearchList.registerCommands();
		SeedDisplay.registerCommands();
		JunkList.load();
		JunkList.registerCommands();
		MacroManager.load();
		MacroManager.registerCommands();

		ClientTooltipComponentCallback.EVENT.register(
			data -> data instanceof ShulkerTooltip.Data d ? new ShulkerTooltip.Component(d) : null);

		ClientTickEvents.END_CLIENT_TICK.register(VantaClient::onTick);

		HudElementRegistry.addLast(Identifier.fromNamespaceAndPath(MOD_ID, "hud"), HudRenderer::render);

		LevelRenderEvents.END_MAIN.register(context -> {
			Minecraft mc = Minecraft.getInstance();
			if (mc.player == null || mc.level == null || !ModuleRunner.drawsInWorld()) {
				return;
			}
			Vec3 camera = context.levelState().cameraRenderState.pos;
			float partialTicks = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
			float yaw = mc.gameRenderer.getMainCamera().yRot();
			float pitch = mc.gameRenderer.getMainCamera().xRot();
			RENDER.begin(context.poseStack(), context.bufferSource(), camera, yaw, pitch, partialTicks);
			ModuleRunner.renderWorld(RENDER);
			RENDER.flush();
		});

		ClientLifecycleEvents.CLIENT_STOPPING.register(client -> Config.save());

		LOGGER.info("{} {} geladen", NAME, VERSION);
	}

	private static void onTick(Minecraft mc) {
		ModuleRunner.protect("Rotations", Rotations::tick);
		ModuleRunner.protect("ChunkWatcher", () -> ChunkWatcher.tick(mc.level));
		ModuleRunner.protect("PvpStats", PvpStats::tick);
		ModuleRunner.protect("PopTracker", PopTracker::tick);
		ModuleRunner.protect("Smash", Smash::tick);
		Performance.tick();
		if (openGuiRequested) {
			openGuiRequested = false;
			if (mc.screen == null) {
				Modules.releaseHoldKeys();
				mc.setScreen(new ClickGuiScreen());
			}
		}

		if (mc.player != null && mc.screen == null && mc.getOverlay() == null && Config.takeIntro()) {
			mc.setScreen(new WelcomeScreen(null));
		}

		ModuleRunner.tick();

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
