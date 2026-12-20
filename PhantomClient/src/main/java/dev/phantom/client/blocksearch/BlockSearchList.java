package dev.phantom.client.blocksearch;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.mojang.brigadier.arguments.StringArgumentType;

import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;

import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.loader.api.FabricLoader;

import dev.phantom.client.PhantomClient;
import dev.phantom.client.module.Modules;
import dev.phantom.client.modules.render.BlockSearch;
import dev.phantom.client.util.Chat;

/**
 * Eigene Blöcke für die Block-Suche. Befehle: /bsuche add|remove|list|clear.
 */
public final class BlockSearchList {
	private BlockSearchList() {
	}

	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static final Set<String> IDS = new LinkedHashSet<>();
	private static volatile Set<String> snapshot = Set.of();
	private static volatile int version;

	private static Path file() {
		return FabricLoader.getInstance().getConfigDir().resolve(PhantomClient.MOD_ID + "-blocksearch.json");
	}

	/** Volle IDs wie "minecraft:diamond_block". Darf aus anderen Threads gelesen werden. */
	public static Set<String> ids() {
		return snapshot;
	}

	/** Zählt bei jeder Änderung hoch, damit die Suche neu startet. */
	public static int version() {
		return version;
	}

	private static void changed() {
		snapshot = Set.copyOf(IDS);
		version++;
		save();
	}

	private static Identifier parse(String raw) {
		String s = raw.trim().toLowerCase();
		if (s.isEmpty()) {
			return null;
		}
		Identifier id = Identifier.tryParse(s);
		if (id == null || !BuiltInRegistries.BLOCK.containsKey(id)) {
			return null;
		}
		return id;
	}

	public static void save() {
		JsonArray arr = new JsonArray();
		for (String id : IDS) {
			arr.add(id);
		}
		try {
			Files.createDirectories(file().getParent());
			try (Writer writer = Files.newBufferedWriter(file(), StandardCharsets.UTF_8)) {
				GSON.toJson(arr, writer);
			}
		} catch (IOException e) {
			PhantomClient.LOGGER.warn("Konnte Block-Suche nicht speichern", e);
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
			IDS.clear();
			for (JsonElement el : root.getAsJsonArray()) {
				if (el.isJsonPrimitive()) {
					IDS.add(el.getAsString());
				}
			}
			snapshot = Set.copyOf(IDS);
			version++;
		} catch (Exception e) {
			PhantomClient.LOGGER.warn("Konnte Block-Suche nicht laden", e);
		}
	}

	public static void registerCommands() {
		ClientCommandRegistrationCallback.EVENT.register((dispatcher, buildContext) -> dispatcher.register(
			ClientCommands.literal("bsuche")
				.then(ClientCommands.literal("add")
					.then(ClientCommands.argument("block", StringArgumentType.greedyString())
						.suggests((ctx, builder) -> SharedSuggestionProvider.suggestResource(
							BuiltInRegistries.BLOCK.keySet(), builder))
						.executes(ctx -> {
							String raw = StringArgumentType.getString(ctx, "block");
							Identifier id = parse(raw);
							if (id == null) {
								ctx.getSource().sendError(Chat.prefixed("Unbekannter Block: " + raw));
								return 0;
							}
							IDS.add(id.toString());
							changed();
							Modules.BLOCK_SEARCH.blocks.setSelected(BlockSearch.customName(id.toString()), true);
							ctx.getSource().sendFeedback(Chat.prefixed("\u00a7e" + id + "\u00a7r wird jetzt gesucht."));
							return 1;
						})))
				.then(ClientCommands.literal("remove")
					.then(ClientCommands.argument("block", StringArgumentType.greedyString())
						.suggests((ctx, builder) -> {
							List<Identifier> current = new ArrayList<>();
							for (String s : IDS) {
								Identifier id = Identifier.tryParse(s);
								if (id != null) {
									current.add(id);
								}
							}
							return SharedSuggestionProvider.suggestResource(current, builder);
						})
						.executes(ctx -> {
							String raw = StringArgumentType.getString(ctx, "block").trim().toLowerCase();
							Identifier id = Identifier.tryParse(raw);
							String key = id == null ? raw : id.toString();
							if (IDS.remove(key)) {
								changed();
								ctx.getSource().sendFeedback(Chat.prefixed("\u00a7e" + key + "\u00a7r entfernt."));
								return 1;
							}
							ctx.getSource().sendError(Chat.prefixed(key + " ist nicht in der Liste."));
							return 0;
						})))
				.then(ClientCommands.literal("list").executes(ctx -> {
					if (IDS.isEmpty()) {
						ctx.getSource().sendFeedback(Chat.prefixed("Keine eigenen Blöcke. /bsuche add <Block>"));
						return 1;
					}
					ctx.getSource().sendFeedback(Chat.prefixed("Eigene Blöcke: \u00a7e" + String.join("\u00a77, \u00a7e", IDS)));
					return IDS.size();
				}))
				.then(ClientCommands.literal("clear").executes(ctx -> {
					int n = IDS.size();
					IDS.clear();
					changed();
					ctx.getSource().sendFeedback(Chat.prefixed(n + " eigene Blöcke entfernt."));
					return n;
				}))));
	}
}
