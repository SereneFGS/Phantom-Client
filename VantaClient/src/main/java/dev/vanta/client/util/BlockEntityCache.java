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
	private static final LongLinkedOpenHashSet DIRTY = new LongLinkedOpenHashSet();
	private static ClientLevel level;
	private static long tickedAt = Long.MIN_VALUE;
	private static int version;

	private static final ChunkWatcher.Listener WATCHER = new ChunkWatcher.Listener() {
		@Override
		public void chunkLoaded(int x, int z) {
			DIRTY.add(ChunkPos.pack(x, z));
		}

		@Override
		public void chunkUnloaded(int x, int z) {
			DIRTY.remove(ChunkPos.pack(x, z));
			if (CHUNKS.remove(ChunkPos.pack(x, z)) != null) {
				version++;
			}
		}

		@Override
		public void blockChanged(BlockPos pos, BlockState before, BlockState after) {
			if (before != after && (before.hasBlockEntity() || after.hasBlockEntity())) {
				chunkLoaded(pos.getX() >> 4, pos.getZ() >> 4);
			}
		}

		@Override
		public void blockDataChanged(BlockPos pos) {
			chunkLoaded(pos.getX() >> 4, pos.getZ() >> 4);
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
		for (int i = 0; i < CHUNKS_PER_TICK && it.hasNext(); i++) {
			read(it.nextLong());
			it.remove();
		}
		if (now % 20 == 0 && CHUNKS.keySet().removeIf(key -> !isLoaded(key))) {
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
		DIRTY.clear();
		version++;
	}

	private static boolean isLoaded(long key) {
		return level.getChunkSource().hasChunk(ChunkPos.getX(key), ChunkPos.getZ(key));
	}

	private static void read(long key) {
		Collection<BlockEntity> all = isLoaded(key)
			? level.getChunk(ChunkPos.getX(key), ChunkPos.getZ(key)).getBlockEntities().values() : List.of();
		if (!all.isEmpty()) {
			CHUNKS.put(key, List.copyOf(all));
			version++;
		} else if (CHUNKS.remove(key) != null) {
			version++;
		}
	}

	/** Ändert sich, sobald ein Chunk neu gelesen wurde oder wegfällt. */
	public static int version() {
		return version;
	}

	public static Long2ObjectMap<List<BlockEntity>> chunks() {
		return CHUNKS;
	}
}
