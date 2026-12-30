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
import java.util.concurrent.ConcurrentHashMap;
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
	/** Beim Graben schickt der Server die echten Blöcke in der Nähe. Weiter weg können es Köder sein. */
	private static final double CONFIRM_DISTANCE = 10;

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
	/** Falsche Erze und Kisten weglassen, siehe {@link DecoyFilter} und {@link FakeStorage}. */
	private boolean hideDecoys;
	/** Chunks, in denen Köder gefunden wurden. Nur dort zählt, ob ein Block freiliegt. */
	private final Set<Long> decoyChunks = new HashSet<>();
	/** Nahe am Spieler einzeln geschickte Blöcke pro Chunk. Sie sind echt, auch wenn sie verdeckt sind. */
	private final Map<Long, Set<Long>> confirmed = new ConcurrentHashMap<>();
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

	/** Jeden Tick vor {@link #tick(int)} erlaubt, sucht nur bei einer Änderung neu. */
	public void setHideDecoys(boolean hide) {
		if (hideDecoys != hide) {
			hideDecoys = hide;
			clear();
		}
	}

	/** Vergisst alles, z. B. wenn sich die Suchliste ändert. */
	public void clear() {
		generation++;
		results.clear();
		known.clear();
		decoyChunks.clear();
		complete = false;
		changes++;
	}

	public void stop() {
		ChunkWatcher.remove(this);
		clear();
		confirmed.clear();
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
		confirmed.remove(ChunkPos.pack(x, z));
		rescan(x, z);
		// Am Rand der Nachbarn ist erst jetzt klar, was freiliegt
		rescanDecoys(x - 1, z);
		rescanDecoys(x + 1, z);
		rescanDecoys(x, z - 1);
		rescanDecoys(x, z + 1);
	}

	private void rescan(int x, int z) {
		known.remove(ChunkPos.pack(x, z));
		complete = false;
	}

	private void rescanDecoys(int x, int z) {
		if (decoyChunks.contains(ChunkPos.pack(x, z))) {
			rescan(x, z);
		}
	}

	@Override
	public void chunkUnloaded(int x, int z) {
		known.remove(ChunkPos.pack(x, z));
		decoyChunks.remove(ChunkPos.pack(x, z));
		confirmed.remove(ChunkPos.pack(x, z));
		if (results.remove(ChunkPos.pack(x, z)) != null) {
			changes++;
		}
	}

	@Override
	public void blockChanged(BlockPos pos, BlockState before, BlockState after) {
		if (before == after) {
			return;
		}
		int x = pos.getX() >> 4;
		int z = pos.getZ() >> 4;
		boolean found = wanted.test(after);
		var player = Minecraft.getInstance().player;
		if (found && player != null && player.blockPosition().closerThan(pos, CONFIRM_DISTANCE)) {
			confirmed.computeIfAbsent(ChunkPos.pack(x, z), k -> ConcurrentHashMap.newKeySet()).add(pos.asLong());
		}
		if (found || wanted.test(before)) {
			rescan(x, z);
		}
		if (!decoyChunks.isEmpty() && DecoyFilter.covers(before) != DecoyFilter.covers(after)) {
			// Nachbarblöcke liegen jetzt frei oder sind verdeckt, am Rand auch im nächsten Chunk
			rescanDecoys(x, z);
			rescanDecoys((pos.getX() - 1) >> 4, z);
			rescanDecoys((pos.getX() + 1) >> 4, z);
			rescanDecoys(x, (pos.getZ() - 1) >> 4);
			rescanDecoys(x, (pos.getZ() + 1) >> 4);
		}
	}

	/** Jeden Tick: startet die nächsten Suchen, nahe Chunks zuerst. */
	public void tick(int newRadius) {
		Minecraft mc = Minecraft.getInstance();
		if (level != mc.level) {
			level = mc.level;
			clear();
			confirmed.clear();
		}
		ChunkWatcher.add(this);
		ChunkPos center = mc.player.chunkPosition();
		if (center.x() != centerX || center.z() != centerZ || newRadius != radius) {
			centerX = center.x();
			centerZ = center.z();
			radius = newRadius;
			complete = false;
			known.removeIf(this::isFar);
			decoyChunks.removeIf(this::isFar);
			confirmed.keySet().removeIf(key -> !mc.level.getChunkSource().hasChunk(ChunkPos.getX(key), ChunkPos.getZ(key)));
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
		DecoyFilter filter = !hideDecoys ? null : new DecoyFilter(chunk, new LevelChunk[] {
			loaded(mc, x - 1, z), loaded(mc, x + 1, z), loaded(mc, x, z - 1), loaded(mc, x, z + 1)},
			CopiedBases.find(chunk));
		int x0 = x;
		int z0 = z;
		int missing = missingNeighbors(mc, x, z);
		EXECUTOR.execute(() -> {
			Scan<T> hits = null;
			try {
				hits = scan(chunk, filter, started);
			} catch (RuntimeException e) {
				// Der Chunk wurde beim Lesen verändert, gleich noch einmal
				VantaClient.LOGGER.debug("Suche in einem Chunk wird wiederholt", e);
			}
			Scan<T> found = hits;
			mc.execute(() -> {
				queued--;
				if (started == generation) {
					store(key, found);
					if (found != null && found.decoys() && missing != missingNeighbors(mc, x0, z0)) {
						rescan(x0, z0); // Ein Nachbar kam während der Suche dazu
					}
				}
			});
		});
		return true;
	}

	private static int missingNeighbors(Minecraft mc, int x, int z) {
		return (loaded(mc, x - 1, z) == null ? 1 : 0) + (loaded(mc, x + 1, z) == null ? 1 : 0)
			+ (loaded(mc, x, z - 1) == null ? 1 : 0) + (loaded(mc, x, z + 1) == null ? 1 : 0);
	}

	private static LevelChunk loaded(Minecraft mc, int x, int z) {
		return mc.level.getChunkSource().hasChunk(x, z) ? mc.level.getChunk(x, z) : null;
	}

	/** decoys: Im Chunk stecken falsche Erze. */
	private record Scan<T>(List<T> hits, boolean decoys) {
	}

	private void store(long key, Scan<T> scan) {
		if (scan == null) {
			known.remove(key);
			complete = false;
			return;
		}
		if (scan.decoys()) {
			decoyChunks.add(key);
		} else {
			decoyChunks.remove(key);
		}
		List<T> found = scan.hits();
		if (!found.isEmpty()) {
			results.put(key, found);
			changes++;
		} else if (results.remove(key) != null) {
			changes++;
		}
	}

	private Scan<T> scan(LevelChunk chunk, DecoyFilter filter, int started) {
		boolean anyDecoys = false;
		Set<Long> real = confirmed.getOrDefault(ChunkPos.pack(chunk.getPos().x(), chunk.getPos().z()), Set.of());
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
			Set<Block> decoys = filter == null ? Set.of() : DecoyFilter.decoys(section);
			anyDecoys |= !decoys.isEmpty();
			for (int y = 0; y < 16; y++) {
				for (int z = 0; z < 16; z++) {
					for (int x = 0; x < 16; x++) {
						BlockState state = section.getBlockState(x, y, z);
						if (!wanted.test(state)) {
							continue;
						}
						BlockPos pos = new BlockPos(baseX + x, minY + i * 16 + y, baseZ + z);
						if (decoys.contains(state.getBlock()) && !real.contains(pos.asLong())
							&& !filter.isExposed(x, pos.getY(), z)) {
							continue;
						}
						if (filter != null && FakeStorage.isStorage(state.getBlock())
							&& filter.isFakeStorage(pos, x, z)) {
							anyDecoys = true;
							continue;
						}
						if (sameBlockLimit == Integer.MAX_VALUE
							|| counts.merge(state.getBlock(), 1, Integer::sum) <= sameBlockLimit) {
							hits.add(factory.create(pos, state));
						}
					}
				}
			}
		}
		return new Scan<>(hits, anyDecoys);
	}
}
