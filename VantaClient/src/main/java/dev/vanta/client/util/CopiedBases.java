package dev.vanta.client.util;

import java.io.BufferedReader;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;

import it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;

import net.fabricmc.loader.api.FabricLoader;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;

import dev.vanta.client.VantaClient;

/**
 * Erkennt vorgetäuschte Basen. Manche Server (z. B. HugoSMP) kopieren fertige Basen in viele Chunks und nehmen sie weg,
 * sobald man näher kommt. Die Kopien gleichen sich auf den Block genau: gleiche Höhe, gleiche Stelle im Chunk. Eine echte
 * Basis gibt es so nur einmal.
 *
 * Jeder Lager-Block bekommt einen Fingerabdruck aus seiner Stelle im Chunk und den Lager-Blöcken daneben. Taucht der
 * weit entfernt noch einmal auf, ist beides ein Köder. Das wird pro Server gemerkt. Bekannte Köder liegen in
 * assets/vantaclient/copied_bases.txt. Läuft im Spiel-Thread.
 */
public final class CopiedBases {
	private CopiedBases() {
	}

	private static final int RADIUS = 5;
	/** Mit weniger Nachbarn wäre eine zufällige Übereinstimmung möglich. */
	private static final int MIN_NEIGHBORS = 3;
	/** Näher beieinander können gleiche Muster zu einer großen, gleichmäßig gebauten Farm gehören. */
	private static final int MIN_CHUNKS_APART = 64;
	private static final int MAX_REMEMBERED = 200_000;
	private static final int SAVE_TICKS = 20 * 120;
	/** Statt eines Chunks gemerkt: steht an mehreren Orten. */
	private static final long COPIED = Long.MIN_VALUE;

	private static final LongOpenHashSet BUNDLED = loadBundled();
	/** Fingerabdruck zu dem Chunk, in dem er zuerst gesehen wurde. */
	private static Long2LongOpenHashMap seen = new Long2LongOpenHashMap();
	private static String server;
	private static boolean unsaved;
	private static int saveTimer;

	/** Ein Lager-Block. fingerprint = 0: zu wenige Nachbarn. */
	record Block(BlockPos pos, int kind, long fingerprint) {
	}

	private static LongOpenHashSet loadBundled() {
		LongOpenHashSet set = new LongOpenHashSet();
		try (InputStream in = CopiedBases.class.getResourceAsStream("/assets/vantaclient/copied_bases.txt")) {
			if (in != null) {
				new BufferedReader(new InputStreamReader(in, StandardCharsets.US_ASCII)).lines()
					.filter(line -> !line.isBlank()).forEach(line -> set.add(Long.parseUnsignedLong(line.trim(), 16)));
			}
		} catch (IOException | RuntimeException e) {
			VantaClient.LOGGER.warn("Konnte bekannte Köder-Basen nicht laden", e);
		}
		return set;
	}

	private static long mix(long value) {
		long h = (value ^ (value >>> 30)) * 0xBF58476D1CE4E5B9L;
		h = (h ^ (h >>> 27)) * 0x94D049BB133111EBL;
		return h ^ (h >>> 31);
	}

	/** Art und Stelle im Chunk. Die Höhe zählt mit, die Lage des Chunks nicht. */
	private static long place(BlockPos pos, int kind) {
		return mix(((long) kind << 32) ^ ((long) (pos.getY() + 2048) << 8) ^ ((pos.getX() & 15) << 4) ^ (pos.getZ() & 15));
	}

	/** Alle Blöcke müssen aus demselben Chunk stammen. */
	static List<Block> fingerprints(List<BlockPos> positions, List<String> ids) {
		int size = positions.size();
		List<Block> blocks = new ArrayList<>(size);
		for (int i = 0; i < size; i++) {
			BlockPos pos = positions.get(i);
			long sum = 0;
			int neighbors = 0;
			for (int j = 0; j < size; j++) {
				BlockPos other = positions.get(j);
				if (i != j && Math.abs(other.getX() - pos.getX()) <= RADIUS && Math.abs(other.getY() - pos.getY()) <= RADIUS
					&& Math.abs(other.getZ() - pos.getZ()) <= RADIUS) {
					sum += place(other, ids.get(j).hashCode());
					neighbors++;
				}
			}
			int kind = ids.get(i).hashCode();
			blocks.add(new Block(pos, kind, neighbors < MIN_NEIGHBORS ? 0 : mix(sum + 31 * place(pos, kind)) | 1));
		}
		return blocks;
	}

	/** Kopierte Lager-Blöcke in diesem Chunk. Merkt sich auch die anderen, um Kopien später zu erkennen. */
	static LongOpenHashSet find(LevelChunk chunk) {
		LongOpenHashSet copies = new LongOpenHashSet();
		Minecraft mc = Minecraft.getInstance();
		if (mc.hasSingleplayerServer() || mc.getCurrentServer() == null) {
			return copies;
		}
		List<BlockPos> positions = new ArrayList<>();
		List<String> ids = new ArrayList<>();
		for (BlockEntity be : chunk.getBlockEntities().values()) {
			if (FakeStorage.isStorage(be.getBlockState().getBlock())) {
				positions.add(be.getBlockPos());
				ids.add(BuiltInRegistries.BLOCK.getKey(be.getBlockState().getBlock()).getPath());
			}
		}
		if (positions.size() <= MIN_NEIGHBORS) {
			return copies;
		}
		useServer(mc.getCurrentServer().ip);
		for (Block block : fingerprints(positions, ids)) {
			if (block.fingerprint() != 0 && isCopied(block.fingerprint(), chunk.getPos().x(), chunk.getPos().z())) {
				copies.add(block.pos().asLong());
				ProvenStorage.copyFound(block.pos());
			}
		}
		return copies;
	}

	private static boolean isCopied(long fingerprint, int x, int z) {
		if (BUNDLED.contains(fingerprint)) {
			return true;
		}
		if (!seen.containsKey(fingerprint)) {
			if (seen.size() < MAX_REMEMBERED) {
				seen.put(fingerprint, ChunkPos.pack(x, z));
				unsaved = true;
			}
			return false;
		}
		long first = seen.get(fingerprint);
		if (first == COPIED) {
			return true;
		}
		if (Math.max(Math.abs(ChunkPos.getX(first) - x), Math.abs(ChunkPos.getZ(first) - z)) < MIN_CHUNKS_APART) {
			return false;
		}
		seen.put(fingerprint, COPIED);
		unsaved = true;
		return true;
	}

	/** Jeden Tick vom {@link ChunkWatcher}. Gespeichert wird im Hintergrund, beim Verlassen und alle zwei Minuten. */
	static void tick(boolean inWorld) {
		if (unsaved && (!inWorld || ++saveTimer >= SAVE_TICKS)) {
			save();
		}
	}

	private static Path file(String ip) {
		return FabricLoader.getInstance().getConfigDir().resolve(VantaClient.MOD_ID + "-koeder")
			.resolve(ip.toLowerCase().replaceAll("[^a-z0-9.-]", "_") + ".dat");
	}

	private static void useServer(String ip) {
		if (ip.equals(server)) {
			return;
		}
		if (unsaved) {
			save();
		}
		server = ip;
		seen = new Long2LongOpenHashMap();
		Path path = file(ip);
		if (!Files.exists(path)) {
			return;
		}
		try (DataInputStream in = new DataInputStream(new java.io.BufferedInputStream(Files.newInputStream(path)))) {
			int size = Math.min(in.readInt(), MAX_REMEMBERED);
			for (int i = 0; i < size; i++) {
				seen.put(in.readLong(), in.readLong());
			}
		} catch (IOException e) {
			VantaClient.LOGGER.warn("Konnte gemerkte Köder-Basen nicht laden", e);
		}
	}

	private static CompletableFuture<Void> saving = CompletableFuture.completedFuture(null);

	private static void save() {
		unsaved = false;
		saveTimer = 0;
		Long2LongOpenHashMap copy = seen.clone();
		Path path = file(server);
		saving = saving.thenRunAsync(() -> write(path, copy));
	}

	private static void write(Path path, Long2LongOpenHashMap entries) {
		Path temp = path.resolveSibling(path.getFileName() + ".tmp");
		try {
			Files.createDirectories(path.getParent());
			try (DataOutputStream out = new DataOutputStream(new java.io.BufferedOutputStream(Files.newOutputStream(temp)))) {
				out.writeInt(entries.size());
				for (var e : entries.long2LongEntrySet()) {
					out.writeLong(e.getLongKey());
					out.writeLong(e.getLongValue());
				}
			}
			Files.move(temp, path, StandardCopyOption.REPLACE_EXISTING);
		} catch (IOException e) {
			VantaClient.LOGGER.warn("Konnte gemerkte Köder-Basen nicht speichern", e);
		}
	}
}
