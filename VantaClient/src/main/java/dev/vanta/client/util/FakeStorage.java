package dev.vanta.client.util;

import java.util.ArrayDeque;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.AbstractFurnaceBlock;
import net.minecraft.world.level.block.BarrelBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.DispenserBlock;
import net.minecraft.world.level.block.EnderChestBlock;
import net.minecraft.world.level.block.HopperBlock;
import net.minecraft.world.level.block.ShulkerBoxBlock;
import net.minecraft.world.level.block.SpawnerBlock;
import net.minecraft.world.level.block.TrialSpawnerBlock;
import net.minecraft.world.level.block.VaultBlock;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Erkennt Kisten und Spawner, die ein Server als Köder in den Stein setzt. Zu einem echten Lager gehört Platz, von dem
 * aus man es erreicht. Köder sind ganz eingemauert oder stecken in einem winzigen Loch.
 */
public final class FakeStorage {
	private FakeStorage() {
	}

	/** So viele freie Blöcke müssen an das Lager anschließen (ein Raum von 2x2x2). */
	private static final int MIN_OPEN = 8;
	/** Ein so großes Lager ist kein Köder. Begrenzt auch die Suche. */
	private static final int MAX_STORAGE = 256;
	private static final Direction[] DIRECTIONS = Direction.values();

	/** null = Block nicht bekannt, z. B. weil der Chunk nicht geladen ist. */
	public interface Lookup {
		BlockState at(int x, int y, int z);
	}

	public static boolean isStorage(Block block) {
		return block instanceof ChestBlock || block instanceof EnderChestBlock || block instanceof ShulkerBoxBlock
			|| block instanceof BarrelBlock || block instanceof HopperBlock || block instanceof DispenserBlock
			|| block instanceof AbstractFurnaceBlock || block instanceof SpawnerBlock || block instanceof TrialSpawnerBlock
			|| block instanceof VaultBlock;
	}

	/**
	 * Läuft vom Block aus durch freie Blöcke und angrenzende Lager-Blöcke. Unbekannte Blöcke zählen als Wand, am Rand
	 * der geladenen Chunks muss deshalb neu geprüft werden, sobald der Nachbar da ist.
	 */
	public static boolean isFake(Lookup world, int x, int y, int z) {
		LongOpenHashSet seen = new LongOpenHashSet();
		ArrayDeque<BlockPos> queue = new ArrayDeque<>();
		BlockPos start = new BlockPos(x, y, z);
		seen.add(start.asLong());
		queue.add(start);
		int open = 0;
		int storage = 1;
		while (!queue.isEmpty()) {
			BlockPos pos = queue.poll();
			for (Direction d : DIRECTIONS) {
				BlockPos next = pos.relative(d);
				if (!seen.add(next.asLong())) {
					continue;
				}
				BlockState state = world.at(next.getX(), next.getY(), next.getZ());
				if (state == null) {
					continue;
				}
				if (isStorage(state.getBlock())) {
					if (++storage >= MAX_STORAGE) {
						return false;
					}
				} else if (DecoyFilter.covers(state)) {
					continue;
				} else if (++open >= MIN_OPEN) {
					return false;
				}
				queue.add(next);
			}
		}
		return true;
	}
}
