package dev.phantom.client.util;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientChunkEvents;

import net.minecraft.core.BlockPos;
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

	public static void init() {
		ClientChunkEvents.CHUNK_LOAD.register((level, chunk) -> {
			for (Listener l : LISTENERS) {
				l.chunkLoaded(chunk.getPos().x(), chunk.getPos().z());
			}
		});
		ClientChunkEvents.CHUNK_UNLOAD.register((level, chunk) -> {
			for (Listener l : LISTENERS) {
				l.chunkUnloaded(chunk.getPos().x(), chunk.getPos().z());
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
			l.blockChanged(pos, before, after);
		}
	}

	/** Vom ClientPacketListenerMixin. */
	public static void blockDataChanged(BlockPos pos) {
		for (Listener l : LISTENERS) {
			l.blockDataChanged(pos);
		}
	}
}
