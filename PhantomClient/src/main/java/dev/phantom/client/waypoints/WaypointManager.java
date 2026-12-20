package dev.phantom.client.waypoints;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.brigadier.arguments.StringArgumentType;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.network.chat.Component;

import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.loader.api.FabricLoader;

import dev.phantom.client.PhantomClient;

/**
 * Wegpunkte pro Server und Dimension. Befehle: /wp add|remove|list|clear.
 */
public final class WaypointManager {
	private WaypointManager() {
	}

	public record Waypoint(String name, String server, String dimension, int x, int y, int z, int color) {
	}

	private static final int[] PALETTE = {0xFF4FC3F7, 0xFFFF5252, 0xFF69F0AE, 0xFFFFD740, 0xFFE040FB, 0xFFFF9100,
		0xFF18FFFF, 0xFFFFFFFF};

	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static final List<Waypoint> WAYPOINTS = new ArrayList<>();

	private static Path file() {
		return FabricLoader.getInstance().getConfigDir().resolve(PhantomClient.MOD_ID + "-waypoints.json");
	}

	public static String currentServer() {
		Minecraft mc = Minecraft.getInstance();
		ServerData server = mc.getCurrentServer();
		if (server != null && server.ip != null) {
			return server.ip.toLowerCase();
		}
		return "singleplayer";
	}

	public static String currentDimension() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.level == null) {
			return "";
		}
		return mc.level.dimension().identifier().toString();
	}

	/** Wegpunkte für den aktuellen Server und die aktuelle Dimension. */
	public static List<Waypoint> visible() {
		String server = currentServer();
		String dim = currentDimension();
		List<Waypoint> list = new ArrayList<>();
		for (Waypoint w : WAYPOINTS) {
			if (w.server().equals(server) && w.dimension().equals(dim)) {
				list.add(w);
			}
		}
		return list;
	}

	public static Waypoint add(String name) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null) {
			return null;
		}
		remove(name);
		int color = PALETTE[Math.floorMod(name.hashCode(), PALETTE.length)];
		Waypoint w = new Waypoint(name, currentServer(), currentDimension(), (int) Math.floor(mc.player.getX()),
			(int) Math.floor(mc.player.getY()), (int) Math.floor(mc.player.getZ()), color);
		WAYPOINTS.add(w);
		save();
		return w;
	}

	/** Wegpunkt an festen Koordinaten (z. B. für die Struktur-Suche). */
	public static Waypoint addAt(String name, int x, int y, int z) {
		remove(name);
		int color = PALETTE[Math.floorMod(name.hashCode(), PALETTE.length)];
		Waypoint w = new Waypoint(name, currentServer(), currentDimension(), x, y, z, color);
		WAYPOINTS.add(w);
		save();
		return w;
	}

	public static boolean remove(String name) {
		String server = currentServer();
		String dim = currentDimension();
		boolean removed = WAYPOINTS.removeIf(
			w -> w.name().equalsIgnoreCase(name) && w.server().equals(server) && w.dimension().equals(dim));
		if (removed) {
			save();
		}
		return removed;
	}

	public static int clearHere() {
		String server = currentServer();
		String dim = currentDimension();
		int before = WAYPOINTS.size();
		WAYPOINTS.removeIf(w -> w.server().equals(server) && w.dimension().equals(dim));
		save();
		return before - WAYPOINTS.size();
	}

	public static void save() {
		JsonArray arr = new JsonArray();
		for (Waypoint w : WAYPOINTS) {
			JsonObject o = new JsonObject();
			o.addProperty("name", w.name());
			o.addProperty("server", w.server());
			o.addProperty("dimension", w.dimension());
			o.addProperty("x", w.x());
			o.addProperty("y", w.y());
			o.addProperty("z", w.z());
			o.addProperty("color", w.color());
			arr.add(o);
		}
		try {
			Files.createDirectories(file().getParent());
			try (Writer writer = Files.newBufferedWriter(file(), StandardCharsets.UTF_8)) {
				GSON.toJson(arr, writer);
			}
		} catch (IOException e) {
			PhantomClient.LOGGER.warn("Konnte Wegpunkte nicht speichern", e);
		}
	}

	public static void load() {
		Path path = file();
		if (!Files.exists(path)) {
			return;
		}
		try (Reader reader = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
			JsonElement root = JsonParser.parseReader(reader);
			if (!root.isJsonArray()) {
				return;
			}
			WAYPOINTS.clear();
			for (JsonElement el : root.getAsJsonArray()) {
				if (!el.isJsonObject()) {
					continue;
				}
				JsonObject o = el.getAsJsonObject();
				WAYPOINTS.add(new Waypoint(o.get("name").getAsString(), o.get("server").getAsString(),
					o.get("dimension").getAsString(), o.get("x").getAsInt(), o.get("y").getAsInt(),
					o.get("z").getAsInt(), o.has("color") ? o.get("color").getAsInt() : 0xFFFFFFFF));
			}
		} catch (Exception e) {
			PhantomClient.LOGGER.warn("Konnte Wegpunkte nicht laden", e);
		}
	}

	private static Component msg(String text) {
		return Component.literal("\u00a75[Phantom Client] \u00a7r" + text);
	}

	public static void registerCommands() {
		ClientCommandRegistrationCallback.EVENT.register((dispatcher, buildContext) -> dispatcher.register(
			ClientCommands.literal("wp")
				.then(ClientCommands.literal("add")
					.then(ClientCommands.argument("name", StringArgumentType.greedyString()).executes(ctx -> {
						String name = StringArgumentType.getString(ctx, "name");
						Waypoint w = add(name);
						if (w == null) {
							ctx.getSource().sendError(msg("Nicht in einer Welt."));
							return 0;
						}
						ctx.getSource().sendFeedback(msg("Wegpunkt \u00a7e" + name + "\u00a7r gesetzt bei " + w.x() + " "
							+ w.y() + " " + w.z()));
						return 1;
					})))
				.then(ClientCommands.literal("remove")
					.then(ClientCommands.argument("name", StringArgumentType.greedyString()).executes(ctx -> {
						String name = StringArgumentType.getString(ctx, "name");
						if (remove(name)) {
							ctx.getSource().sendFeedback(msg("Wegpunkt \u00a7e" + name + "\u00a7r gelöscht."));
							return 1;
						}
						ctx.getSource().sendError(msg("Kein Wegpunkt mit dem Namen " + name + "."));
						return 0;
					})))
				.then(ClientCommands.literal("list").executes(ctx -> {
					List<Waypoint> list = visible();
					if (list.isEmpty()) {
						ctx.getSource().sendFeedback(msg("Hier gibt es noch keine Wegpunkte. /wp add <Name>"));
						return 1;
					}
					for (Waypoint w : list) {
						ctx.getSource().sendFeedback(msg("\u00a7e" + w.name() + "\u00a77: " + w.x() + " " + w.y() + " " + w.z()));
					}
					return list.size();
				}))
				.then(ClientCommands.literal("clear").executes(ctx -> {
					int n = clearHere();
					ctx.getSource().sendFeedback(msg(n + " Wegpunkte gelöscht."));
					return n;
				}))));
	}
}
