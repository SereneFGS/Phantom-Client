package dev.vanta.client.util;

import dev.vanta.client.VantaClient;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Predicate;

/**
 * Sucht Blöcke in den Chunks rund um den Spieler, für Block-Suche und Xray. Jeder Chunk wird im Hintergrund einmal
 * gelesen und danach nur noch, wenn sich darin ein gesuchter Block ändert.
 *
 * @param <T> was zu einem Fund gemerkt wird
 */
public final class ChunkScanner<T> implements ChunkWatcher.Listener {
	/** Baut aus einem passenden Block den Fund. Läuft im Such-Thread. */
	public interface Factory<T> {
		T create(BlockPos pos, BlockState state);
	}

	/** So viele Chunks dürfen gleichzeitig auf den Such-Thread warten. */
	private static final int QUEUE = 3;

	/** Ein Thread für alle Such-Module. Niedrige Priorität, damit die Bildrate nicht leidet. */
	private static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor(r -> {
		Thread t = new Thread(r, "Vanta-Suche");
		t.setDaemon(true);
		t.setPriority(Thread.MIN_PRIORITY);
		return t;
	});

	private final Predicate<BlockState> wanted;
	private final Factory<T> factory;
	/** So viele Funde derselben Blockart gibt es höchstens pro 16er-Würfel. */
	private final int sameBlockLimit;

	private final Map<Long, List<T>> results = new HashMap<>();
	/** Gelesene und eingeplante Chunks. Was fehlt, wird als Nächstes gelesen. */
	private final Set<Long> known = new HashSet<>();
	private int queued;
	/** Steigt bei jedem Neuanfang, damit alte Suchen im Hintergrund nichts mehr eintragen. */
	private volatile int generation;
	private int changes;
	private Object level;
	private int centerX;
	private int centerZ;
	private int radius = -1;
	/** Alles in Reichweite ist gelesen. Gilt, bis ein Chunk dazukommt oder der Spieler weitergeht. */
	private boolean complete;

	public ChunkScanner(Predicate<BlockState> wanted, Factory<T> factory) {
		this(wanted, factory, Integer.MAX_VALUE);
	}

	/** @param sameBlockLimit begrenzt Massenblöcke wie Stein, die sonst den Speicher füllen: Funde pro Art und 16er-Würfel */
	public ChunkScanner(Predicate<BlockState> wanted, Factory<T> factory, int sameBlockLimit) {
		this.wanted = wanted;
		this.factory = factory;
		this.sameBlockLimit = sameBlockLimit;
	}

	/** Vergisst alles, z. B. wenn sich die Suchliste ändert. */
	public void clear() {
		generation++;
		results.clear();
		known.clear();
		complete = false;
		changes++;
	}

	public void stop() {
		ChunkWatcher.remove(this);
		clear();
		level = null;
	}

	/** Ändert sich mit jedem neuen Ergebnis. */
	public int changes() {
		return changes;
	}

	public Collection<List<T>> results() {
		return results.values();
	}

	/** Funde pro Chunk, Schlüssel wie bei {@link ChunkPos#pack(int, int)}. */
	public Map<Long, List<T>> byChunk() {
		return results;
	}

	@Override
	public void chunkLoaded(int x, int z) {
		known.remove(ChunkPos.pack(x, z));
		complete = false;
	}

	@Override
	public void chunkUnloaded(int x, int z) {
		known.remove(ChunkPos.pack(x, z));
		if (results.remove(ChunkPos.pack(x, z)) != null) {
			changes++;
		}
	}

	@Override
	public void blockChanged(BlockPos pos, BlockState before, BlockState after) {
		if (before != after && (wanted.test(before) || wanted.test(after))) {
			chunkLoaded(pos.getX() >> 4, pos.getZ() >> 4);
		}
	}

	/** Jeden Tick: startet die nächsten Suchen, nahe Chunks zuerst. */
	public void tick(int newRadius) {
		Minecraft mc = Minecraft.getInstance();
		if (level != mc.level) {
			level = mc.level;
			clear();
		}
		ChunkWatcher.add(this);
		ChunkPos center = mc.player.chunkPosition();
		if (center.x() != centerX || center.z() != centerZ || newRadius != radius) {
			centerX = center.x();
			centerZ = center.z();
			radius = newRadius;
			complete = false;
			known.removeIf(this::isFar);
			if (results.keySet().removeIf(this::isFar)) {
				changes++;
			}
		}
		while (!complete && queued < QUEUE) {
			complete = !startNearest(mc);
		}
	}

	private boolean isFar(long key) {
		return Math.abs(ChunkPos.getX(key) - centerX) > radius + 1 || Math.abs(ChunkPos.getZ(key) - centerZ) > radius + 1;
	}

	/** @return false, wenn es nichts mehr zu lesen gibt */
	private boolean startNearest(Minecraft mc) {
		int best = Integer.MAX_VALUE;
		int x = 0;
		int z = 0;
		for (int dx = -radius; dx <= radius; dx++) {
			for (int dz = -radius; dz <= radius; dz++) {
				int d = dx * dx + dz * dz;
				if (d < best && !known.contains(ChunkPos.pack(centerX + dx, centerZ + dz))
					&& mc.level.getChunkSource().hasChunk(centerX + dx, centerZ + dz)) {
					best = d;
					x = centerX + dx;
					z = centerZ + dz;
				}
			}
		}
		if (best == Integer.MAX_VALUE) {
			return false;
		}
		long key = ChunkPos.pack(x, z);
		known.add(key);
		queued++;
		LevelChunk chunk = mc.level.getChunk(x, z);
		int started = generation;
		EXECUTOR.execute(() -> {
			List<T> hits = null;
			try {
				hits = scan(chunk, started);
			} catch (RuntimeException e) {
				// Der Chunk wurde beim Lesen verändert, gleich noch einmal
				VantaClient.LOGGER.debug("Suche in einem Chunk wird wiederholt", e);
			}
			List<T> found = hits;
			mc.execute(() -> {
				queued--;
				if (started == generation) {
					store(key, found);
				}
			});
		});
		return true;
	}

	private void store(long key, List<T> found) {
		if (found == null) {
			known.remove(key);
			complete = false;
		} else if (!found.isEmpty()) {
			results.put(key, found);
			changes++;
		} else if (results.remove(key) != null) {
			changes++;
		}
	}

	private List<T> scan(LevelChunk chunk, int started) {
		List<T> hits = new ArrayList<>();
		LevelChunkSection[] sections = chunk.getSections();
		int baseX = chunk.getPos().getMinBlockX();
		int baseZ = chunk.getPos().getMinBlockZ();
		int minY = chunk.getMinY();
		Map<Block, Integer> counts = new HashMap<>();
		for (int i = 0; i < sections.length && started == generation; i++) {
			LevelChunkSection section = sections[i];
			if (section == null || section.hasOnlyAir() || !section.maybeHas(wanted)) {
				continue;
			}
			counts.clear();
			for (int y = 0; y < 16; y++) {
				for (int z = 0; z < 16; z++) {
					for (int x = 0; x < 16; x++) {
						BlockState state = section.getBlockState(x, y, z);
						if (wanted.test(state) && (sameBlockLimit == Integer.MAX_VALUE
							|| counts.merge(state.getBlock(), 1, Integer::sum) <= sameBlockLimit)) {
							hits.add(factory.create(new BlockPos(baseX + x, minY + i * 16 + y, baseZ + z), state));
						}
					}
				}
			}
		}
		return hits;
	}
}
