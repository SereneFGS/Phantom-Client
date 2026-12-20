package dev.phantom.client.util;

import java.util.Set;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.state.BlockState;

/** Gemeinsame Regeln für alle Module, die Blöcke setzen. */
public final class Blocks {
	/** Blöcke, die bei Rechtsklick ein Menü öffnen oder umschalten. */
	public static final Set<String> INTERACTIVE = Set.of("crafting_table", "anvil", "chipped_anvil", "damaged_anvil",
		"enchanting_table", "note_block", "repeater", "comparator", "lever", "smithing_table", "loom", "cartography_table",
		"grindstone", "stonecutter", "beacon", "bell");
	/** Volle Blöcke, die man trotzdem nicht unter den Füßen haben oder verschwenden will. */
	private static final Set<String> UNSUITABLE = Set.of("tnt", "slime_block", "magma_block", "bedrock", "sponge",
		"wet_sponge", "ancient_debris", "netherite_block", "diamond_block", "emerald_block", "gold_block", "budding_amethyst",
		"carved_pumpkin", "jack_o_lantern", "redstone_block", "fletching_table");

	private Blocks() {
	}

	private static String path(Block block) {
		return BuiltInRegistries.BLOCK.getKey(block).getPath();
	}

	/** Voller, fester Block zum Bauen: kein Sand oder Kies, kein TNT, keine Kisten, nichts zum Anklicken. */
	public static boolean isBuildingBlock(ItemStack stack) {
		if (stack.isEmpty() || !(stack.getItem() instanceof BlockItem item)) {
			return false;
		}
		Block block = item.getBlock();
		if (block instanceof FallingBlock || block instanceof EntityBlock) {
			return false;
		}
		String path = path(block);
		if (INTERACTIVE.contains(path) || UNSUITABLE.contains(path)) {
			return false;
		}
		BlockState state = block.defaultBlockState();
		return Block.isShapeFullBlock(state.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO));
	}

	/** Kann hier ein Block hin (Luft, Wasser, Gras ...)? */
	public static boolean isFree(BlockPos pos) {
		ClientLevel level = Minecraft.getInstance().level;
		return level != null && level.isInWorldBounds(pos) && level.getBlockState(pos).canBeReplaced();
	}

	/** Kann man an diesen Block einen anderen setzen, ohne etwas zu öffnen? */
	public static boolean isSupport(BlockPos pos) {
		ClientLevel level = Minecraft.getInstance().level;
		if (level == null) {
			return false;
		}
		BlockState state = level.getBlockState(pos);
		return !state.canBeReplaced() && !state.getShape(level, pos).isEmpty() && level.getBlockEntity(pos) == null
			&& !INTERACTIVE.contains(path(state.getBlock()));
	}
}
