package dev.vanta.client.util;

import dev.vanta.client.module.ModuleRunner;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientChunkEvents;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.state.BlockState;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Meldet, wenn ein Chunk geladen oder entladen wird oder sich darin etwas ändert. So müssen Such-Module nur das neu
 * lesen, was sich wirklich geändert hat. Ohne angemeldetes Modul passiert nichts. Alles läuft im Spiel-Thread.
 */
public final class ChunkWatcher {
	private ChunkWatcher() {
	}

	public interface Listener {
		void chunkLoaded(int x, int z);

		void chunkUnloaded(int x, int z);

		void blockChanged(BlockPos pos, BlockState before, BlockState after);

		/** Neue Daten für einen Block mit eigenen Daten, z. B. die Monsterart eines Spawners. */
		default void blockDataChanged(BlockPos pos) {
		}
	}

	private static final List<Listener> LISTENERS = new CopyOnWriteArrayList<>();

	/**
	 * Alle geladenen Chunks der Welt loadedLevel. Wird immer mitgeführt, damit ein Modul beim Einschalten auch die
	 * Chunks kennt, die weiter weg liegen als die eigene Sichtweite.
	 */
	private static final LongOpenHashSet LOADED = new LongOpenHashSet();
	private static ClientLevel loadedLevel;

	/** Kopie der Chunks, die in dieser Welt wirklich da sind. */
	public static LongOpenHashSet loadedChunks(ClientLevel level) {
		if (level != loadedLevel) {
			return new LongOpenHashSet();
		}
		// Beim Teleportieren meldet Minecraft alte Chunks nicht ab
		LOADED.removeIf(key -> !level.getChunkSource().hasChunk(ChunkPos.getX(key), ChunkPos.getZ(key)));
		return new LongOpenHashSet(LOADED);
	}

	/** Jeden Tick: ohne Welt die alte nicht im Speicher festhalten. */
	public static void tick(ClientLevel current) {
		CopiedBases.tick(current != null);
		ProvenStorage.tick();
		if (current == null && loadedLevel != null) {
			loadedLevel = null;
			LOADED.clear();
		}
	}

	public static void init() {
		ClientChunkEvents.CHUNK_LOAD.register((level, chunk) -> {
			if (level != loadedLevel) {
				loadedLevel = level;
				LOADED.clear();
			}
			LOADED.add(ChunkPos.pack(chunk.getPos().x(), chunk.getPos().z()));
			for (Listener l : LISTENERS) {
				try {
					l.chunkLoaded(chunk.getPos().x(), chunk.getPos().z());
				} catch (Exception | LinkageError | StackOverflowError | AssertionError e) {
					ModuleRunner.report(l.getClass().getName(), e);
				}
			}
		});
		ClientChunkEvents.CHUNK_UNLOAD.register((level, chunk) -> {
			if (level != loadedLevel) {
				return; // Rest einer Welt, die es nicht mehr gibt
			}
			LOADED.remove(ChunkPos.pack(chunk.getPos().x(), chunk.getPos().z()));
			for (Listener l : LISTENERS) {
				try {
					l.chunkUnloaded(chunk.getPos().x(), chunk.getPos().z());
				} catch (Exception | LinkageError | StackOverflowError | AssertionError e) {
					ModuleRunner.report(l.getClass().getName(), e);
				}
			}
		});
	}

	public static void add(Listener listener) {
		if (!LISTENERS.contains(listener)) {
			LISTENERS.add(listener);
		}
	}

	public static void remove(Listener listener) {
		LISTENERS.remove(listener);
	}

	/** Vom ClientLevelMixin. */
	public static void blockChanged(BlockPos pos, BlockState before, BlockState after) {
		for (Listener l : LISTENERS) {
			try {
				l.blockChanged(pos, before, after);
			} catch (Exception | LinkageError | StackOverflowError | AssertionError e) {
				ModuleRunner.report(l.getClass().getName(), e);
			}
		}
	}

	/** Vom ClientPacketListenerMixin. */
	public static void blockDataChanged(BlockPos pos) {
		for (Listener l : LISTENERS) {
			try {
				l.blockDataChanged(pos);
			} catch (Exception | LinkageError | StackOverflowError | AssertionError e) {
				ModuleRunner.report(l.getClass().getName(), e);
			}
		}
	}
}
