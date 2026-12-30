package dev.vanta.client.util;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;

/**
 * Erkennt falsche Erze. Server mit Anti-Xray füllen den Stein mit zufälligen Erzen auf. Echt sind dort nur Blöcke, die
 * an Luft, Wasser oder andere nicht volle Blöcke grenzen, und solche, die der Server einzeln nachgeschickt hat.
 * Läuft im Such-Thread.
 */
final class DecoyFilter {
	/** So viele seltene Erze einer Art hat ein 16er-Würfel nie von Natur aus. */
	private static final int RARE_LIMIT = 60;
	private static final int DEBRIS_LIMIT = 20;
	/** Häufige Erze: verdächtig erst, wenn mehrere Arten zugleich so oft vorkommen. */
	private static final int COMMON_LIMIT = 120;
	private static final int COMMON_KINDS = 3;
	/** Ab so vielen Blöcken gilt eine Art in einem aufgefüllten Würfel als Köder. Einzelne Spawner usw. bleiben. */
	private static final int DECOY_LIMIT = 16;

	private static final Direction[] DIRECTIONS = Direction.values();

	private final LevelChunk chunk;
	/** Nachbarn in der Reihenfolge West, Ost, Nord, Süd. null = nicht geladen */
	private final LevelChunk[] neighbors;
	/** Kisten kopierter Basen in diesem Chunk, siehe {@link CopiedBases} */
	private final LongOpenHashSet copies;

	DecoyFilter(LevelChunk chunk, LevelChunk[] neighbors, LongOpenHashSet copies) {
		this.copies = copies;
		this.chunk = chunk;
		this.neighbors = neighbors;
	}

	/** Steht hier eine Kiste oder ein Spawner, den es in Wirklichkeit nicht gibt? pos in der Welt, x und z im Chunk */
	boolean isFakeStorage(BlockPos pos, int x, int z) {
		return copies.contains(pos.asLong()) || FakeStorage.isFake(this::stateAt, x, pos.getY(), z);
	}

	/** Arten, die in diesem Würfel als Köder verteilt sind. Leer, wenn er unverändert aussieht. */
	static Set<Block> decoys(LevelChunkSection section) {
		if (!section.maybeHas(state -> isOre(state.getBlock()))) {
			return Set.of();
		}
		Map<Block, Integer> counts = new HashMap<>();
		for (int y = 0; y < 16; y++) {
			for (int z = 0; z < 16; z++) {
				for (int x = 0; x < 16; x++) {
					counts.merge(section.getBlockState(x, y, z).getBlock(), 1, Integer::sum);
				}
			}
		}
		if (!isFilled(counts)) {
			return Set.of();
		}
		Set<Block> decoys = new HashSet<>();
		counts.forEach((block, count) -> {
			if (count >= DECOY_LIMIT) {
				decoys.add(block);
			}
		});
		return decoys;
	}

	private static boolean isFilled(Map<Block, Integer> counts) {
		int common = 0;
		for (Map.Entry<Block, Integer> e : counts.entrySet()) {
			Block block = e.getKey();
			int count = e.getValue();
			if (block == Blocks.ANCIENT_DEBRIS ? count >= DEBRIS_LIMIT : count >= RARE_LIMIT && isRareOre(block)) {
				return true;
			}
			if (count >= COMMON_LIMIT && isOre(block) && ++common >= COMMON_KINDS) {
				return true;
			}
		}
		return false;
	}

	private static String path(Block block) {
		return BuiltInRegistries.BLOCK.getKey(block).getPath();
	}

	private static boolean isOre(Block block) {
		return block == Blocks.ANCIENT_DEBRIS || path(block).endsWith("_ore");
	}

	private static boolean isRareOre(Block block) {
		String path = path(block);
		return path.endsWith("diamond_ore") || path.endsWith("emerald_ore") || path.endsWith("lapis_ore");
	}

	/** Voller Block, hinter dem Anti-Xray etwas versteckt. Die Ausnahmen sind dieselben wie bei Paper. */
	static boolean covers(BlockState state) {
		return state.isRedstoneConductor(EmptyBlockGetter.INSTANCE, BlockPos.ZERO) && !state.is(Blocks.SPAWNER)
			&& !state.is(Blocks.BARRIER) && !state.is(Blocks.SHULKER_BOX) && !state.is(Blocks.SLIME_BLOCK)
			&& !state.is(Blocks.MANGROVE_ROOTS);
	}

	/** Grenzt der Block an etwas, durch das man ihn sehen könnte? Nicht geladene Nachbarn zählen als verdeckt. */
	boolean isExposed(int x, int y, int z) {
		for (Direction d : DIRECTIONS) {
			BlockState state = stateAt(x + d.getStepX(), y + d.getStepY(), z + d.getStepZ());
			if (state != null && !covers(state)) {
				return true;
			}
		}
		return false;
	}

	/** x und z relativ zum Chunk. null = nicht bekannt, gelesen werden nur der Chunk und seine vier Nachbarn. */
	BlockState stateAt(int x, int y, int z) {
		int cx = x >> 4;
		int cz = z >> 4;
		LevelChunk source = cx == 0 && cz == 0 ? chunk : cz == 0 && cx == -1 ? neighbors[0] : cz == 0 && cx == 1 ? neighbors[1]
			: cx == 0 && cz == -1 ? neighbors[2] : cx == 0 && cz == 1 ? neighbors[3] : null;
		int index = (y - chunk.getMinY()) >> 4;
		if (source == null || index < 0 || index >= source.getSections().length) {
			return null;
		}
		return source.getSections()[index].getBlockState(x & 15, y & 15, z & 15);
	}
}
