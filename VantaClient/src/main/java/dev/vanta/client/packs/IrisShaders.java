package dev.vanta.client.packs;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

import net.fabricmc.loader.api.FabricLoader;

import dev.vanta.client.VantaClient;

/** Shader Packs über Iris wechseln. Iris ist ein eigener Mod und kann fehlen, deshalb geht alles über Reflection. */
public final class IrisShaders {
	private IrisShaders() {
	}

	private static final String IRIS = "net.irisshaders.iris.Iris";

	public static boolean isLoaded() {
		return FabricLoader.getInstance().isModLoaded("iris");
	}

	public static Path folder() {
		return FabricLoader.getInstance().getGameDir().resolve("shaderpacks");
	}

	/** Namen aller Shader Packs im Ordner. */
	public static List<String> available() {
		List<String> names = new ArrayList<>();
		try (Stream<Path> files = Files.list(folder())) {
			files.filter(file -> Files.isDirectory(file) || file.toString().endsWith(".zip"))
				.filter(file -> PackFile.read(file).kind() == PackFile.Kind.SHADER)
				.forEach(file -> names.add(file.getFileName().toString()));
		} catch (IOException e) {
			// Der Ordner fehlt noch, also gibt es keine
		}
		names.sort(String.CASE_INSENSITIVE_ORDER);
		return names;
	}

	/** Das Shader Pack, das gerade an ist, sonst "". */
	public static String active() {
		try {
			Object config = config();
			boolean enabled = (boolean) config.getClass().getMethod("areShadersEnabled").invoke(config);
			Optional<?> name = (Optional<?>) config.getClass().getMethod("getShaderPackName").invoke(config);
			return enabled && name.isPresent() ? name.get().toString() : "";
		} catch (ReflectiveOperationException | LinkageError e) {
			return "";
		}
	}

	/** Das zuletzt gewählte Shader Pack, auch wenn Shader gerade aus sind, sonst "". */
	public static String chosen() {
		try {
			Object config = config();
			Optional<?> name = (Optional<?>) config.getClass().getMethod("getShaderPackName").invoke(config);
			return name.isPresent() && Files.exists(folder().resolve(name.get().toString())) ? name.get().toString() : "";
		} catch (ReflectiveOperationException | LinkageError e) {
			return "";
		}
	}

	/**
	 * Schaltet ein Shader Pack ein und lädt es sofort, "" schaltet Shader aus.
	 * @return false, wenn Iris das nicht konnte
	 */
	public static boolean activate(String name) {
		try {
			Object config = config();
			if (!name.isEmpty()) {
				config.getClass().getMethod("setShaderPackName", String.class).invoke(config, name);
			}
			config.getClass().getMethod("setShadersEnabled", boolean.class).invoke(config, !name.isEmpty());
			config.getClass().getMethod("save").invoke(config);
			Class.forName(IRIS).getMethod("reload").invoke(null);
			return true;
		} catch (ReflectiveOperationException | LinkageError e) {
			VantaClient.LOGGER.error("Shader Pack konnte nicht gewechselt werden", e);
			return false;
		}
	}

	private static Object config() throws ReflectiveOperationException {
		return Class.forName(IRIS).getMethod("getIrisConfig").invoke(null);
	}
}
