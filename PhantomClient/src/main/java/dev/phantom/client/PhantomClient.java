package dev.phantom.client;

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

import dev.phantom.client.blocksearch.BlockSearchList;
import dev.phantom.client.blocksearch.JunkList;
import dev.phantom.client.config.Config;
import dev.phantom.client.gui.ClickGuiScreen;
import dev.phantom.client.hud.HudRenderer;
import dev.phantom.client.macros.MacroManager;
import dev.phantom.client.module.ModuleRunner;
import dev.phantom.client.module.Modules;
import dev.phantom.client.modules.hud.SeedDisplay;
import dev.phantom.client.render.PhantomRenderTypes;
import dev.phantom.client.modules.client.Performance;
import dev.phantom.client.render.Render3D;
import dev.phantom.client.render.ShulkerTooltip;
import dev.phantom.client.util.ChunkWatcher;
import dev.phantom.client.util.PopTracker;
import dev.phantom.client.util.PvpStats;
import dev.phantom.client.util.Rotations;
import dev.phantom.client.util.Smash;
import dev.phantom.client.waypoints.WaypointManager;
import dev.phantom.client.gui.WelcomeScreen;

public class PhantomClient implements ClientModInitializer {
	public static final String MOD_ID = "phantomclient";
	public static final String NAME = "Phantom Client";
	/** Version aus fabric.mod.json (setzt build.gradle beim Bauen), z. B. "v1.0.0" oder "v1.0.0-dev". */
	public static final String VERSION = "v" + FabricLoader.getInstance().getModContainer(MOD_ID).orElseThrow()
		.getMetadata().getVersion().getFriendlyString();
	public static final Logger LOGGER = LoggerFactory.getLogger("Phantom Client");

	private static final Render3D RENDER = new Render3D();

	private static boolean openGuiRequested;
	private static int autosaveTimer;

	@Override
	public void onInitializeClient() {
		PhantomRenderTypes.init();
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

		ClientTickEvents.END_CLIENT_TICK.register(PhantomClient::onTick);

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
		Rotations.tick();
		PvpStats.tick();
		PopTracker.tick();
		Smash.tick();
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
