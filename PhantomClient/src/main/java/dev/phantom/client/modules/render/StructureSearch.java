package dev.phantom.client.modules.render;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.TickTask;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureCheckResult;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.placement.ConcentricRingsStructurePlacement;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;
import net.minecraft.world.level.levelgen.structure.placement.StructurePlacement;

import dev.phantom.client.PhantomClient;

/**
 * Sucht die nächsten Strukturen im eingebauten Server. Minecrafts eigene Suche (/locate) findet immer nur eine und
 * hält den Server dabei an. Hier läuft die Suche in kleinen Stücken, verteilt auf viele Ticks.
 *
 * Strukturen liegen in einem Raster: Pro Feld gibt es genau einen Chunk, in dem eine entstehen könnte. Die Felder
 * werden ringförmig von innen nach außen geprüft, bis kein näherer Fund mehr möglich ist.
 */
final class StructureSearch {
	/** Rechenzeit pro Server-Tick. */
	private static final long SLICE_NANOS = 8_000_000L;

	record Result(StructureSearch search, List<BlockPos> positions) {
	}

	/** Ein Raster samt der gesuchten Strukturen darin und dem nächsten zu prüfenden Feld. */
	private static final class Grid {
		final RandomSpreadStructurePlacement placement;
		final Set<Holder<Structure>> structures;
		int ring;
		int index;

		Grid(RandomSpreadStructurePlacement placement, Set<Holder<Structure>> structures) {
			this.placement = placement;
			this.structures = structures;
		}

		int ringSize() {
			return ring == 0 ? 1 : ring * 8;
		}

		/** So weit (in Blöcken) sind alle Felder dieses Rings mindestens entfernt. */
		double minDistance() {
			return Math.max(0, ring - 1) * (double) placement.spacing() * 16;
		}
	}

	private final MinecraftServer server;
	private final ResourceKey<Level> dimension;
	private final String[] ids;
	private final BlockPos origin;
	private final double range;
	private final int count;
	private final Consumer<Result> callback;
	private volatile boolean cancelled;

	private ServerLevel level;
	private final List<Grid> grids = new ArrayList<>();
	/** Nach Entfernung sortiert. */
	private final List<BlockPos> found = new ArrayList<>();

	StructureSearch(MinecraftServer server, ResourceKey<Level> dimension, String[] ids, BlockPos origin, double range,
		int count, Consumer<Result> callback) {
		this.server = server;
		this.dimension = dimension;
		this.ids = ids;
		this.origin = origin;
		this.range = range;
		this.count = count;
		this.callback = callback;
	}

	void start() {
		server.execute(() -> guarded(this::prepare));
	}

	void cancel() {
		cancelled = true;
	}

	private void guarded(Runnable step) {
		if (cancelled) {
			return;
		}
		try {
			step.run();
		} catch (RuntimeException e) {
			PhantomClient.LOGGER.warn("Struktur-Suche fehlgeschlagen", e);
			callback.accept(new Result(this, List.copyOf(found)));
		}
	}

	private double distance(BlockPos pos) {
		double dx = pos.getX() - origin.getX();
		double dz = pos.getZ() - origin.getZ();
		return Math.sqrt(dx * dx + dz * dz);
	}

	private void prepare() {
		level = server.getLevel(dimension);
		if (level == null) {
			callback.accept(new Result(this, List.of()));
			return;
		}
		ChunkGeneratorStructureState state = level.getChunkSource().getGeneratorState();
		Registry<Structure> registry = level.registryAccess().lookupOrThrow(Registries.STRUCTURE);
		Map<StructurePlacement, Set<Holder<Structure>>> placements = new LinkedHashMap<>();
		for (String id : ids) {
			registry.get(ResourceKey.create(Registries.STRUCTURE, Identifier.withDefaultNamespace(id))).ifPresent(holder -> {
				for (StructurePlacement placement : state.getPlacementsForStructure(holder)) {
					placements.computeIfAbsent(placement, p -> new LinkedHashSet<>()).add(holder);
				}
			});
		}
		placements.forEach((placement, structures) -> {
			if (placement instanceof RandomSpreadStructurePlacement spread) {
				grids.add(new Grid(spread, structures));
			} else if (placement instanceof ConcentricRingsStructurePlacement rings) {
				// Festungen: Die Welt kennt alle Positionen schon
				List<ChunkPos> positions = state.getRingPositionsFor(rings);
				if (positions != null) {
					positions.stream().filter(p -> distance(center(p)) <= range)
						.sorted(Comparator.comparingDouble(p -> distance(center(p)))).limit(count)
						.forEach(p -> check(rings, structures, p));
				}
			}
		});
		step();
	}

	private static BlockPos center(ChunkPos pos) {
		return new BlockPos(pos.getMinBlockX() + 8, 0, pos.getMinBlockZ() + 8);
	}

	private void step() {
		long end = System.nanoTime() + SLICE_NANOS;
		while (System.nanoTime() < end) {
			Grid next = null;
			for (Grid grid : grids) {
				if (next == null || grid.minDistance() < next.minDistance()) {
					next = grid;
				}
			}
			double limit = found.size() >= count ? distance(found.get(count - 1)) : range;
			if (next == null || next.minDistance() > limit) {
				callback.accept(new Result(this, List.copyOf(found.subList(0, Math.min(count, found.size())))));
				return;
			}
			checkNext(next);
		}
		server.schedule(new TickTask(server.getTickCount() + 1, () -> guarded(this::step)));
	}

	/** Prüft ein Feld und rückt weiter, im Kreis um den Ring und dann zum nächsten Ring. */
	private void checkNext(Grid grid) {
		int r = grid.ring;
		int x = 0;
		int z = 0;
		if (r > 0) {
			int offset = grid.index % (2 * r);
			switch (grid.index / (2 * r)) {
				case 0 -> {
					x = -r + offset;
					z = -r;
				}
				case 1 -> {
					x = r;
					z = -r + offset;
				}
				case 2 -> {
					x = r - offset;
					z = r;
				}
				default -> {
					x = -r;
					z = r - offset;
				}
			}
		}
		if (++grid.index >= grid.ringSize()) {
			grid.index = 0;
			grid.ring++;
		}
		int spacing = grid.placement.spacing();
		ChunkPos target = grid.placement.getPotentialStructureChunk(
			level.getChunkSource().getGeneratorState().getLevelSeed(),
			SectionPos.blockToSectionCoord(origin.getX()) + spacing * x,
			SectionPos.blockToSectionCoord(origin.getZ()) + spacing * z);
		double distance = distance(center(target));
		if (distance <= range && (found.size() < count || distance < distance(found.get(count - 1)))) {
			check(grid.placement, grid.structures, target);
		}
	}

	private void check(StructurePlacement placement, Set<Holder<Structure>> structures, ChunkPos target) {
		StructureManager manager = level.structureManager();
		for (Holder<Structure> structure : structures) {
			StructureCheckResult result = manager.checkStructurePresence(target, structure.value(), placement, false);
			if (result == StructureCheckResult.START_NOT_PRESENT) {
				continue;
			}
			if (result != StructureCheckResult.START_PRESENT) {
				ChunkAccess chunk = level.getChunk(target.x(), target.z(), ChunkStatus.STRUCTURE_STARTS);
				StructureStart start = manager.getStartForStructure(SectionPos.bottomOf(chunk), structure.value(), chunk);
				if (start == null || !start.isValid()) {
					continue;
				}
			}
			found.add(placement.getLocatePos(target));
			found.sort(Comparator.comparingDouble(this::distance));
			return;
		}
	}
}
