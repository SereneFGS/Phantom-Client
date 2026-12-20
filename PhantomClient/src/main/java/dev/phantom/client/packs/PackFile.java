package dev.phantom.client.packs;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Was der Client über eine Pack-Datei (ZIP oder Ordner) wissen muss, aber nicht von Minecraft bekommt: die Art und das
 * Vorschaubild. Die Regeln sind dieselben wie im Launcher (packinfo.js), damit ein Pack überall im selben Tab steht.
 */
public record PackFile(Kind kind, byte[] icon) {
	public enum Kind {
		TEXTURE, RESOURCE, DATA, SHADER, NONE
	}

	private record Known(long size, long modified, PackFile file) {
	}

	/** Sounds, Modelle oder Sprachen: mehr als ein reines Texture Pack. */
	private static final Pattern RESOURCE_CONTENT = Pattern.compile(
		"(?:[^/]+/)?assets/[^/]+/(?:(?:sounds|models|blockstates|items|lang|optifine/cem)/.+|sounds\\.json)");
	private static final int MAX_FILES = 100_000;
	private static final int MAX_ICON = 2 * 1024 * 1024;
	private static final Map<Path, Known> CACHE = new HashMap<>();

	/** Unveränderte Packs werden nur einmal gelesen. Unlesbare sind vom Typ NONE. */
	public static PackFile read(Path path) {
		try {
			long size = Files.size(path);
			long modified = Files.getLastModifiedTime(path).toMillis();
			Known known = CACHE.get(path);
			if (known != null && known.size == size && known.modified == modified) {
				return known.file;
			}
			PackFile file = Files.isDirectory(path) ? readFolder(path) : readZip(path);
			CACHE.put(path, new Known(size, modified, file));
			return file;
		} catch (IOException | RuntimeException e) {
			return new PackFile(Kind.NONE, null);
		}
	}

	private static PackFile readZip(Path path) throws IOException {
		try (ZipFile zip = new ZipFile(path.toFile())) {
			Kind kind = kindOf(zip.stream().map(ZipEntry::getName).filter(name -> !name.endsWith("/")).limit(MAX_FILES).toList());
			ZipEntry icon = zip.getEntry("pack.png");
			if (icon == null || icon.getSize() > MAX_ICON) {
				return new PackFile(kind, null);
			}
			try (InputStream in = zip.getInputStream(icon)) {
				return new PackFile(kind, in.readNBytes(MAX_ICON));
			}
		}
	}

	private static PackFile readFolder(Path path) throws IOException {
		try (Stream<Path> files = Files.walk(path)) {
			Kind kind = kindOf(files.filter(Files::isRegularFile).limit(MAX_FILES)
				.map(file -> path.relativize(file).toString().replace('\\', '/')).toList());
			Path icon = path.resolve("pack.png");
			boolean usable = Files.isRegularFile(icon) && Files.size(icon) <= MAX_ICON;
			return new PackFile(kind, usable ? Files.readAllBytes(icon) : null);
		}
	}

	private static Kind kindOf(List<String> names) {
		// Manche Shader haben auch eine pack.mcmeta, aber nie assets oder data
		if (names.stream().noneMatch(name -> name.startsWith("assets/") || name.startsWith("data/"))
				&& names.stream().anyMatch(name -> name.startsWith("shaders/") || name.contains("/shaders/"))) {
			return Kind.SHADER;
		}
		if (!names.contains("pack.mcmeta")) {
			return Kind.NONE;
		}
		if (names.stream().anyMatch(name -> name.startsWith("assets/"))) {
			return names.stream().anyMatch(name -> RESOURCE_CONTENT.matcher(name).matches()) ? Kind.RESOURCE : Kind.TEXTURE;
		}
		return names.stream().anyMatch(name -> name.startsWith("data/")) ? Kind.DATA : Kind.NONE;
	}
}
