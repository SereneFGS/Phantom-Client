package dev.phantom.client.macros;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;

import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.loader.api.FabricLoader;

import dev.phantom.client.PhantomClient;
import dev.phantom.client.module.Modules;
import dev.phantom.client.util.Chat;
import dev.phantom.client.util.KeyNames;
import dev.phantom.client.util.Lang;

/** Makros: Taste → Chat-Nachricht oder Befehl. */
public final class MacroManager {
	private MacroManager() {
	}

	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static final Map<Integer, String> MACROS = new LinkedHashMap<>();
	private static long lastSent;

	private static Path file() {
		return FabricLoader.getInstance().getConfigDir().resolve(PhantomClient.MOD_ID + "-macros.json");
	}

	/** Wird bei jedem Tastendruck im Spiel aufgerufen (kein Menü offen). */
	public static void onKey(int key) {
		if (Modules.MACROS == null || !Modules.MACROS.isEnabled()) {
			return;
		}
		String text = MACROS.get(key);
		if (text == null) {
			return;
		}
		long now = System.currentTimeMillis();
		if (now - lastSent < 300) {
			return;
		}
		lastSent = now;
		ClientPacketListener connection = Minecraft.getInstance().getConnection();
		if (connection == null) {
			return;
		}
		if (text.startsWith("/")) {
			connection.sendCommand(text.substring(1));
		} else {
			connection.sendChat(text);
		}
	}

	/** Alle Makros: Taste → Text. */
	public static Map<Integer, String> all() {
		return Collections.unmodifiableMap(MACROS);
	}

	/** Legt ein Makro auf eine andere Taste. to = -1 löscht es. */
	public static void move(int from, int to) {
		String text = MACROS.remove(from);
		if (text != null && to >= 0) {
			MACROS.put(to, text);
		}
		save();
	}

	public static void save() {
		JsonObject root = new JsonObject();
		for (Map.Entry<Integer, String> e : MACROS.entrySet()) {
			root.addProperty(KeyNames.name(e.getKey()), e.getValue());
		}
		try {
			Files.createDirectories(file().getParent());
			try (Writer writer = Files.newBufferedWriter(file(), StandardCharsets.UTF_8)) {
				GSON.toJson(root, writer);
			}
		} catch (IOException e) {
			PhantomClient.LOGGER.warn("Konnte Makros nicht speichern", e);
		}
	}

	public static void load() {
		Path path = file();
		if (!Files.exists(path)) {
			return;
		}
		try (Reader reader = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
			JsonElement root = JsonParser.parseReader(reader);
			if (!root.isJsonObject()) {
				return;
			}
			MACROS.clear();
			for (Map.Entry<String, JsonElement> e : root.getAsJsonObject().entrySet()) {
				int key = KeyNames.parse(e.getKey());
				if (key >= 0 && e.getValue().isJsonPrimitive()) {
					MACROS.put(key, e.getValue().getAsString());
				}
			}
		} catch (Exception e) {
			PhantomClient.LOGGER.warn("Konnte Makros nicht laden", e);
		}
	}

	private static CompletableFuture<Suggestions> suggestKeys(SuggestionsBuilder builder, Iterable<String> names) {
		String typed = builder.getRemaining().toUpperCase();
		for (String name : names) {
			if (name.startsWith(typed)) {
				builder.suggest(name);
			}
		}
		return builder.buildFuture();
	}

	public static void registerCommands() {
		ClientCommandRegistrationCallback.EVENT.register((dispatcher, buildContext) -> dispatcher.register(
			ClientCommands.literal("makro")
				.then(ClientCommands.literal("add")
					.then(ClientCommands.argument("taste", StringArgumentType.word())
						.suggests((ctx, builder) -> suggestKeys(builder, KeyNames.names()))
						.then(ClientCommands.argument("text", StringArgumentType.greedyString()).executes(ctx -> {
							String keyName = StringArgumentType.getString(ctx, "taste");
							int key = KeyNames.parse(keyName);
							if (key < 0) {
								ctx.getSource().sendError(Chat.prefixed("Unbekannte Taste: %s. Beispiele: R, F6, NUM1, LALT", keyName));
								return 0;
							}
							String text = StringArgumentType.getString(ctx, "text");
							MACROS.put(key, text);
							save();
							ctx.getSource().sendFeedback(Chat.prefixed("Makro §e%s§r: %s", KeyNames.name(key), text
								+ (Modules.MACROS.isEnabled() ? "" : " §7" + Lang.tr("(Modul Makros einschalten)"))));
							return 1;
						}))))
				.then(ClientCommands.literal("remove")
					.then(ClientCommands.argument("taste", StringArgumentType.word())
						.suggests((ctx, builder) -> {
							java.util.List<String> names = new java.util.ArrayList<>();
							for (int k : MACROS.keySet()) {
								names.add(KeyNames.name(k));
							}
							return suggestKeys(builder, names);
						})
						.executes(ctx -> {
							int key = KeyNames.parse(StringArgumentType.getString(ctx, "taste"));
							if (key >= 0 && MACROS.remove(key) != null) {
								save();
								ctx.getSource().sendFeedback(Chat.prefixed("Makro entfernt."));
								return 1;
							}
							ctx.getSource().sendError(Chat.prefixed("Auf dieser Taste liegt kein Makro."));
							return 0;
						})))
				.then(ClientCommands.literal("list").executes(ctx -> {
					if (MACROS.isEmpty()) {
						ctx.getSource().sendFeedback(Chat.prefixed("Keine Makros. /makro add <Taste> <Text>"));
						return 1;
					}
					for (Map.Entry<Integer, String> e : MACROS.entrySet()) {
						ctx.getSource().sendFeedback(Chat.prefixed("\u00a7e" + KeyNames.name(e.getKey()) + "\u00a77: \u00a7r"
							+ e.getValue()));
					}
					return MACROS.size();
				}))
				.then(ClientCommands.literal("clear").executes(ctx -> {
					int n = MACROS.size();
					MACROS.clear();
					save();
					ctx.getSource().sendFeedback(Chat.prefixed("%s Makros gelöscht.", n));
					return n;
				}))));
	}
}
