package dev.vanta.client.packs;

import java.io.File;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import net.fabricmc.loader.api.metadata.ModDependency;
import net.fabricmc.loader.api.metadata.ModOrigin;

import dev.vanta.client.VantaClient;

/**
 * Die Mods im Mods-Ordner und was der Nutzer daran ändern will.
 *
 * Fabric kann Mods im laufenden Spiel nicht entladen und Windows sperrt ihre Dateien. Hier wird deshalb nur in
 * {@code vanta-mods.json} vorgemerkt, was sich ändern soll. Umbenannt wird vor dem nächsten Start vom Launcher
 * ({@code modswitch.js}), beide lesen und schreiben dasselbe Format: {@code {"pending": {"mod-id": true}}}.
 */
public final class ModFiles {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	/** Ohne sie läuft nichts, sie bleiben immer an. */
	private static final Set<String> ALWAYS_ON = Set.of("fabric-api", VantaClient.MOD_ID);

	/**
	 * @param active ist der Mod gerade geladen?
	 * @param provides alle Mod-IDs, die mit dieser Jar da sind, auch die eigene
	 */
	public record Mod(String id, String name, String version, boolean active, Set<String> provides, Set<String> depends) {
		public boolean isFixed() {
			return ALWAYS_ON.contains(id);
		}
	}

	private final List<Mod> mods = new ArrayList<>();
	/** Mod-ID → soll nach dem Neustart an sein. Nur Mods, bei denen sich etwas ändert. */
	private final Map<String, Boolean> pending = new HashMap<>();

	/** Liest den Ordner neu ein. */
	public void load() {
		mods.clear();
		pending.clear();
		Path folder = gameDir().resolve("mods").toAbsolutePath().normalize();
		Set<String> active = new HashSet<>();
		for (ModContainer container : FabricLoader.getInstance().getAllMods()) {
			if (container.getContainingMod().isEmpty() && container.getOrigin().getKind() == ModOrigin.Kind.PATH
				&& container.getOrigin().getPaths().stream().anyMatch(path -> path.toAbsolutePath().normalize().startsWith(folder))) {
				Mod mod = describe(container);
				mods.add(mod);
				active.add(mod.id());
			}
		}
		try (Stream<Path> files = Files.list(folder)) {
			for (Path file : files.toList()) {
				String name = file.getFileName().toString().toLowerCase(Locale.ROOT);
				if (name.endsWith(".jar.disabled") || name.endsWith(".jar.aus")) {
					Mod mod = read(file);
					if (mod != null && active.add(mod.id())) { // sonst ist eine andere Version schon da
						mods.add(mod);
					}
				}
			}
		} catch (IOException e) {
			VantaClient.LOGGER.warn("Mods-Ordner nicht lesbar", e);
		}
		mods.sort((a, b) -> a.name().compareToIgnoreCase(b.name()));
		for (Map.Entry<String, JsonElement> entry : object(readJson(file()), "pending").entrySet()) {
			if (entry.getValue().isJsonPrimitive() && entry.getValue().getAsJsonPrimitive().isBoolean()) {
				pending.put(entry.getKey(), entry.getValue().getAsBoolean());
			}
		}
		pending.entrySet().removeIf(entry -> mods.stream()
			.noneMatch(mod -> mod.id().equals(entry.getKey()) && mod.active() != entry.getValue()));
	}

	public List<Mod> mods() {
		return mods;
	}

	/** An, so wie es nach dem nächsten Start sein wird. */
	public boolean isWanted(Mod mod) {
		return pending.getOrDefault(mod.id(), mod.active());
	}

	public boolean hasChanges() {
		return !pending.isEmpty();
	}

	/** Eingeschaltete Mods, die ohne diesen nicht mehr starten, auch über mehrere Ecken. */
	public List<Mod> dependents(Mod off) {
		Set<Mod> gone = new LinkedHashSet<>(List.of(off));
		boolean found = true;
		while (found) {
			List<Mod> left = mods.stream().filter(mod -> isWanted(mod) && !gone.contains(mod)).toList();
			found = left.stream().filter(mod -> !mod.isFixed() && mod.depends().stream()
				.anyMatch(id -> provided(gone, id) && !provided(left, id))).toList().stream().map(gone::add).reduce(false, Boolean::logicalOr);
		}
		gone.remove(off);
		return List.copyOf(gone);
	}

	/** Ausgeschaltete Mods, die dieser zum Starten braucht, auch über mehrere Ecken. */
	public List<Mod> requirements(Mod on) {
		List<Mod> needed = new ArrayList<>(List.of(on));
		for (int i = 0; i < needed.size(); i++) { // wächst beim Durchgehen
			for (String id : needed.get(i).depends()) {
				if (!provided(needed, id) && !provided(mods.stream().filter(this::isWanted).toList(), id)) {
					mods.stream().filter(mod -> !isWanted(mod) && mod.provides().contains(id)).findFirst().ifPresent(needed::add);
				}
			}
		}
		needed.remove(on);
		return needed;
	}

	private static boolean provided(Collection<Mod> by, String id) {
		return by.stream().anyMatch(mod -> mod.provides().contains(id));
	}

	/** Merkt die Änderung für den nächsten Start vor. */
	public void setWanted(Collection<Mod> changed, boolean on) throws IOException {
		Map<String, Boolean> before = Map.copyOf(pending);
		for (Mod mod : changed) {
			if (mod.isFixed()) {
				continue;
			}
			if (mod.active() == on) {
				pending.remove(mod.id());
			} else {
				pending.put(mod.id(), on);
			}
		}
		try {
			save();
		} catch (IOException e) {
			pending.clear();
			pending.putAll(before);
			throw e;
		}
	}

	private void save() throws IOException {
		if (pending.isEmpty()) {
			Files.deleteIfExists(file());
			return;
		}
		JsonObject marks = new JsonObject();
		pending.forEach(marks::addProperty);
		JsonObject root = new JsonObject();
		root.add("pending", marks);
		Path temp = file().resolveSibling("vanta-mods.json.neu");
		Files.writeString(temp, GSON.toJson(root));
		try {
			Files.move(temp, file(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
		} catch (AtomicMoveNotSupportedException e) {
			Files.move(temp, file(), StandardCopyOption.REPLACE_EXISTING);
		}
	}

	// ---------------------------------------------------------------- Neustart

	/**
	 * Startet den Launcher mit dem Auftrag, das Spiel neu zu starten. Er wartet, bis Minecraft zu ist.
	 * @return false, wenn der Launcher nicht zu finden ist
	 */
	public static boolean startLauncher() {
		JsonObject launcher = readJson(gameDir().resolve("vanta-launcher.json"));
		try {
			List<String> command = new ArrayList<>();
			command.add(launcher.get("exe").getAsString());
			if (!new File(command.getFirst()).isFile()) {
				return false;
			}
			for (JsonElement arg : launcher.getAsJsonArray("args")) {
				command.add(arg.getAsString());
			}
			command.add("--restart-game");
			new ProcessBuilder(command).redirectOutput(ProcessBuilder.Redirect.DISCARD)
				.redirectError(ProcessBuilder.Redirect.DISCARD).start();
			return true;
		} catch (IOException | RuntimeException e) {
			VantaClient.LOGGER.warn("Launcher ließ sich nicht starten", e);
			return false;
		}
	}

	// ---------------------------------------------------------------- Lesen

	private static Path gameDir() {
		return FabricLoader.getInstance().getGameDir();
	}

	private static Path file() {
		return gameDir().resolve("vanta-mods.json");
	}

	private static JsonObject readJson(Path file) {
		try (Reader reader = Files.newBufferedReader(file)) {
			return JsonParser.parseReader(reader).getAsJsonObject();
		} catch (IOException | RuntimeException e) {
			return new JsonObject(); // fehlt oder beschädigt
		}
	}

	private static JsonObject object(JsonObject parent, String key) {
		return parent.get(key) instanceof JsonObject object ? object : new JsonObject();
	}

	private static Mod describe(ModContainer container) {
		Set<String> depends = new HashSet<>();
		for (ModDependency dependency : container.getMetadata().getDependencies()) {
			if (dependency.getKind() == ModDependency.Kind.DEPENDS) {
				depends.add(dependency.getModId());
			}
		}
		Set<String> provides = new HashSet<>();
		collect(container, provides);
		return new Mod(container.getMetadata().getId(), container.getMetadata().getName(),
			container.getMetadata().getVersion().getFriendlyString(), true, provides, depends);
	}

	private static void collect(ModContainer container, Set<String> ids) {
		ids.add(container.getMetadata().getId());
		ids.addAll(container.getMetadata().getProvides());
		container.getContainedMods().forEach(mod -> collect(mod, ids));
	}

	/** Ausgeschaltete Jar, null wenn sie kein lesbarer Fabric-Mod ist. */
	private static Mod read(Path file) {
		try (ZipFile zip = new ZipFile(file.toFile())) {
			ZipEntry entry = zip.getEntry("fabric.mod.json");
			if (entry == null) {
				return null;
			}
			JsonObject json;
			try (Reader reader = new InputStreamReader(zip.getInputStream(entry), StandardCharsets.UTF_8)) {
				json = JsonParser.parseReader(reader).getAsJsonObject();
			}
			String id = json.get("id").getAsString();
			Set<String> provides = new HashSet<>(Set.of(id));
			if (json.get("provides") instanceof JsonArray list) {
				list.forEach(other -> provides.add(other.getAsString()));
			}
			return new Mod(id, json.has("name") ? json.get("name").getAsString() : id, json.get("version").getAsString(),
				false, provides, Set.copyOf(object(json, "depends").keySet()));
		} catch (IOException | RuntimeException e) {
			VantaClient.LOGGER.warn("{} ist nicht lesbar", file, e);
			return null;
		}
	}
}
