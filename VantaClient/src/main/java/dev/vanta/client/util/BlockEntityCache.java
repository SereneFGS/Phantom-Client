package dev.vanta.client.util;

import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongIterator;
import it.unimi.dsi.fastutil.longs.LongLinkedOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Alle Blöcke mit eigenen Daten (Kisten, Spawner usw.) in den geladenen Chunks, vom tiefsten bis zum höchsten Block.
 * StorageESP, SpawnerFinder und Tracers lesen gemeinsam daraus.
 *
 * Ein Chunk wird einmal gelesen und danach nur wieder, wenn sich darin ein solcher Block ändert. Einstellungen der
 * Module spielen hier keine Rolle, wer sie ändert, löst also kein neues Lesen aus.
 */
public final class BlockEntityCache {
	private BlockEntityCache() {
	}

	/** Damit nach einem Weltwechsel nicht alle Chunks in einem Tick drankommen. */
	private static final int CHUNKS_PER_TICK = 48;

	private static final Set<Object> USERS = new HashSet<>();
	/** Jede Liste ist unveränderlich. Wird ein Chunk neu gelesen, kommt eine neue hinein. */
	private static final Long2ObjectOpenHashMap<List<BlockEntity>> CHUNKS = new Long2ObjectOpenHashMap<>();
	/** Köder pro Chunk, siehe {@link FakeStorage}. Nur Chunks, in denen es welche gibt. */
	private static final Long2ObjectOpenHashMap<LongOpenHashSet> FAKES = new Long2ObjectOpenHashMap<>();
	/** Davon die Blöcke kopierter Basen, siehe {@link CopiedBases}. */
	private static final Long2ObjectOpenHashMap<LongOpenHashSet> COPIES = new Long2ObjectOpenHashMap<>();
	/** Einzelne Kisten so nah an einer kopierten Basis gehören dazu. */
	private static final int COPY_DISTANCE = 8;
	private static final LongLinkedOpenHashSet DIRTY = new LongLinkedOpenHashSet();
	private static ClientLevel level;
	private static long tickedAt = Long.MIN_VALUE;
	private static int version;

	private static final ChunkWatcher.Listener WATCHER = new ChunkWatcher.Listener() {
		@Override
		public void chunkLoaded(int x, int z) {
			DIRTY.add(ChunkPos.pack(x, z));
			// Am Rand der Nachbarn ist erst jetzt klar, ob dort Platz ist
			recheck(x - 1, z);
			recheck(x + 1, z);
			recheck(x, z - 1);
			recheck(x, z + 1);
		}

		private void recheck(int x, int z) {
			if (FAKES.containsKey(ChunkPos.pack(x, z))) {
				DIRTY.add(ChunkPos.pack(x, z));
			}
		}

		@Override
		public void chunkUnloaded(int x, int z) {
			DIRTY.remove(ChunkPos.pack(x, z));
			FAKES.remove(ChunkPos.pack(x, z));
			COPIES.remove(ChunkPos.pack(x, z));
			if (CHUNKS.remove(ChunkPos.pack(x, z)) != null) {
				version++;
			}
		}

		@Override
		public void blockChanged(BlockPos pos, BlockState before, BlockState after) {
			if (before != after && (before.hasBlockEntity() || after.hasBlockEntity())) {
				DIRTY.add(ChunkPos.pack(pos.getX() >> 4, pos.getZ() >> 4));
			}
			if (!FAKES.isEmpty() && before != after && DecoyFilter.covers(before) != DecoyFilter.covers(after)) {
				// Jemand gräbt oder baut: Ein eingemauerter Fund kann jetzt frei sein
				int x = pos.getX() >> 4;
				int z = pos.getZ() >> 4;
				recheck(x, z);
				recheck(x - 1, z);
				recheck(x + 1, z);
				recheck(x, z - 1);
				recheck(x, z + 1);
			}
		}

		@Override
		public void blockDataChanged(BlockPos pos) {
			DIRTY.add(ChunkPos.pack(pos.getX() >> 4, pos.getZ() >> 4));
		}
	};

	/** Jeden Tick von jedem Modul, das den Cache braucht. Gearbeitet wird nur beim ersten Aufruf im Tick. */
	public static void tick(Object user) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.level == null) {
			if (level != null) {
				clear(); // alte Welt nicht im Speicher festhalten
				level = null;
			}
			return;
		}
		USERS.add(user);
		long now = Rotations.ticks();
		if (now == tickedAt) {
			return;
		}
		tickedAt = now;
		if (level != mc.level) {
			// Eingeschaltet, neue Welt oder andere Dimension: alles lesen, was schon geladen ist
			clear();
			level = mc.level;
			LongOpenHashSet loaded = ChunkWatcher.loadedChunks(level);
			DIRTY.addAll(loaded);
			ChunkWatcher.add(WATCHER);
		}
		LongIterator it = DIRTY.iterator();
		LongOpenHashSet again = new LongOpenHashSet();
		for (int i = 0; i < CHUNKS_PER_TICK && it.hasNext(); i++) {
			read(it.nextLong(), again);
			it.remove();
		}
		DIRTY.addAll(again);
		if (now % 20 == 0 && CHUNKS.keySet().removeIf(key -> !isLoaded(key))) {
			FAKES.keySet().removeIf(key -> !isLoaded(key));
			COPIES.keySet().removeIf(key -> !isLoaded(key));
			version++; // beim Teleportieren meldet Minecraft alte Chunks nicht ab
		}
	}

	/** Das Modul braucht den Cache nicht mehr. Ohne Nutzer wird nichts gemerkt. */
	public static void release(Object user) {
		USERS.remove(user);
		if (USERS.isEmpty()) {
			ChunkWatcher.remove(WATCHER);
			clear();
			level = null;
		}
	}

	private static void clear() {
		CHUNKS.clear();
		FAKES.clear();
		COPIES.clear();
		DIRTY.clear();
		version++;
	}

	private static boolean isLoaded(long key) {
		return level.getChunkSource().hasChunk(ChunkPos.getX(key), ChunkPos.getZ(key));
	}

	/** @param again bekommt Chunks, die danach noch einmal gelesen werden müssen */
	private static void read(long key, LongOpenHashSet again) {
		Collection<BlockEntity> all = isLoaded(key)
			? level.getChunk(ChunkPos.getX(key), ChunkPos.getZ(key)).getBlockEntities().values() : List.of();
		LongOpenHashSet copies = all.isEmpty() ? new LongOpenHashSet()
			: CopiedBases.find(level.getChunk(ChunkPos.getX(key), ChunkPos.getZ(key)));
		LongOpenHashSet copiesBefore = copies.isEmpty() ? COPIES.remove(key) : COPIES.put(key, copies);
		if (!copies.isEmpty() && !copies.equals(copiesBefore)) {
			// Einzelne Kisten nebenan gehören jetzt vielleicht zu dieser Kopie
			for (int dx = -1; dx <= 1; dx++) {
				for (int dz = -1; dz <= 1; dz++) {
					long near = ChunkPos.pack(ChunkPos.getX(key) + dx, ChunkPos.getZ(key) + dz);
					if (near != key && CHUNKS.containsKey(near)) {
						again.add(near);
					}
				}
			}
		}
		LongOpenHashSet fakes = new LongOpenHashSet(copies);
		for (BlockEntity be : all) {
			BlockPos pos = be.getBlockPos();
			if (FakeStorage.isStorage(be.getBlockState().getBlock())
				&& !copies.contains(pos.asLong())
				&& (isNearCopy(pos) || FakeStorage.isFake(BlockEntityCache::stateAt, pos.getX(), pos.getY(), pos.getZ()))) {
				fakes.add(pos.asLong());
			}
		}
		if (fakes.isEmpty()) {
			FAKES.remove(key);
		} else {
			FAKES.put(key, fakes);
		}
		if (!all.isEmpty()) {
			CHUNKS.put(key, List.copyOf(all));
			version++;
		} else if (CHUNKS.remove(key) != null) {
			version++;
		}
	}

	private static boolean isNearCopy(BlockPos pos) {
		if (COPIES.isEmpty()) {
			return false;
		}
		for (int x = (pos.getX() - COPY_DISTANCE) >> 4; x <= (pos.getX() + COPY_DISTANCE) >> 4; x++) {
			for (int z = (pos.getZ() - COPY_DISTANCE) >> 4; z <= (pos.getZ() + COPY_DISTANCE) >> 4; z++) {
				LongOpenHashSet copies = COPIES.get(ChunkPos.pack(x, z));
				if (copies == null) {
					continue;
				}
				for (LongIterator it = copies.iterator(); it.hasNext();) {
					long copy = it.nextLong();
					if (Math.abs(BlockPos.getX(copy) - pos.getX()) <= COPY_DISTANCE
						&& Math.abs(BlockPos.getY(copy) - pos.getY()) <= COPY_DISTANCE
						&& Math.abs(BlockPos.getZ(copy) - pos.getZ()) <= COPY_DISTANCE) {
						return true;
					}
				}
			}
		}
		return false;
	}

	private static BlockState stateAt(int x, int y, int z) {
		return level.isOutsideBuildHeight(y) || !level.getChunkSource().hasChunk(x >> 4, z >> 4) ? null
			: level.getChunk(x >> 4, z >> 4).getBlockState(new BlockPos(x, y, z));
	}

	/** Ist der Block vermutlich ein Köder des Servers? Gilt für den Stand, mit dem der Chunk zuletzt gelesen wurde. */
	public static boolean isFake(BlockEntity be) {
		LongOpenHashSet fakes = FAKES.get(ChunkPos.pack(be.getBlockPos().getX() >> 4, be.getBlockPos().getZ() >> 4));
		return fakes != null && fakes.contains(be.getBlockPos().asLong()) && !ProvenStorage.isProven(be.getBlockPos());
	}

	/** Ändert sich, sobald ein Chunk neu gelesen wurde, wegfällt oder ein Block als geprüft gilt. */
	public static int version() {
		return version + ProvenStorage.version();
	}

	public static Long2ObjectMap<List<BlockEntity>> chunks() {
		return CHUNKS;
	}
}
