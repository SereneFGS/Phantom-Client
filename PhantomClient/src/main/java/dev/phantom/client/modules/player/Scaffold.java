package dev.phantom.client.modules.player;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import dev.phantom.client.module.Category;
import dev.phantom.client.module.Module;
import dev.phantom.client.setting.BoolSetting;
import dev.phantom.client.setting.NumberSetting;

/**
 * Setzt automatisch Blöcke unter dich, während du läufst (Brücken bauen).
 *
 * Ablauf pro Tick:
 * 1. Position unter deinen Füßen bestimmen (optional ein paar Blöcke in Blickrichtung voraus)
 * 2. Ist dort Luft? Dann einen festen Nachbarblock suchen, an dessen Seite man klicken kann
 * 3. Einen passenden Block aus der Hotbar nehmen und mit useItemOn an diese Seite klicken
 *    (genau wie ein normaler Rechtsklick, nur automatisch)
 *
 * Nach oben bauen (Tower) klappt von selbst: Spring einfach, sobald unter dir Platz ist, kommt ein Block hin.
 */
public class Scaffold extends Module {
	public final NumberSetting extend = add(new NumberSetting("Vorausbauen",
		"So viele Blöcke in Blickrichtung zusätzlich vorausbauen (0 = nur direkt unter dir).", 0, 0, 3, 1));
	public final NumberSetting perTick = add(new NumberSetting("Tempo", "Höchstens so viele Blöcke pro Tick.", 2, 1, 4, 1));
	public final BoolSetting swapBack = add(new BoolSetting("Slot zurück",
		"Nach dem Setzen wieder den vorherigen Hotbar-Slot auswählen.", true));

	public Scaffold() {
		super("Scaffold", "Setzt automatisch Blöcke unter dich, während du läufst.", Category.PLAYER);
	}

	@Override
	public String getSuffix() {
		if (!inGame()) {
			return null;
		}
		int count = 0;
		Inventory inv = mc.player.getInventory();
		for (int slot = 0; slot < 9; slot++) {
			ItemStack stack = inv.getItem(slot);
			if (isScaffoldBlock(stack)) {
				count += stack.getCount();
			}
		}
		return Integer.toString(count);
	}

	@Override
	public void onTick() {
		if (!inGame() || mc.gameMode == null || mc.screen != null) {
			return;
		}
		LocalPlayer player = mc.player;
		if (player.getAbilities().flying || player.isSpectator()) {
			return;
		}

		List<BlockPos> targets = positionsToFill(player);
		if (targets.isEmpty()) {
			return;
		}

		Inventory inv = player.getInventory();
		int blockSlot = findBlockSlot(inv);
		if (blockSlot < 0) {
			return;
		}
		int originalSlot = inv.getSelectedSlot();

		int placed = 0;
		for (BlockPos pos : targets) {
			if (placed >= perTick.getInt()) {
				break;
			}
			BlockHitResult hit = hitFor(pos, player.getEyePosition());
			if (hit == null) {
				continue;
			}
			inv.setSelectedSlot(blockSlot);
			mc.gameMode.useItemOn(player, InteractionHand.MAIN_HAND, hit);
			player.swing(InteractionHand.MAIN_HAND);
			placed++;
		}

		if (placed > 0 && swapBack.isOn()) {
			inv.setSelectedSlot(originalSlot);
		}
	}

	/** Luft-Positionen unter dir (und voraus), die gefüllt werden sollen. */
	private List<BlockPos> positionsToFill(LocalPlayer player) {
		List<BlockPos> list = new ArrayList<>();
		BlockPos below = player.blockPosition().below();
		Direction facing = player.getDirection();
		for (int i = 0; i <= extend.getInt(); i++) {
			BlockPos pos = below.relative(facing, i);
			if (isFree(pos) && !player.getBoundingBox().intersects(new AABB(pos))) {
				list.add(pos);
			}
		}
		return list;
	}

	private boolean isFree(BlockPos pos) {
		BlockState state = mc.level.getBlockState(pos);
		return state.isAir() || state.canBeReplaced();
	}

	/** Am liebsten der aktuelle Slot, sonst der erste Hotbar-Slot mit einem passenden Block. */
	private static int findBlockSlot(Inventory inv) {
		int selected = inv.getSelectedSlot();
		if (isScaffoldBlock(inv.getItem(selected))) {
			return selected;
		}
		for (int slot = 0; slot < 9; slot++) {
			if (isScaffoldBlock(inv.getItem(slot))) {
				return slot;
			}
		}
		return -1;
	}

	/** Fester Block ohne Schwerkraft (kein Sand/Kies) und ohne Inventar (keine Kisten, Shulker usw.). */
	private static boolean isScaffoldBlock(ItemStack stack) {
		if (stack.isEmpty() || !(stack.getItem() instanceof BlockItem blockItem)) {
			return false;
		}
		Block block = blockItem.getBlock();
		if (block instanceof FallingBlock || block instanceof EntityBlock) {
			return false;
		}
		return !block.defaultBlockState().getCollisionShape(mc.level, BlockPos.ZERO).isEmpty();
	}

	/** Trefferpunkt auf der Seite eines festen Nachbarblocks (wie bei AutoBuild) oder null. */
	private BlockHitResult hitFor(BlockPos pos, Vec3 eyes) {
		for (Direction dir : Direction.values()) {
			if (dir == Direction.UP) {
				continue; // von oben kann man unter sich nicht anklicken
			}
			BlockPos neighbor = pos.relative(dir);
			BlockState state = mc.level.getBlockState(neighbor);
			if (state.isAir() || state.canBeReplaced() || state.getShape(mc.level, neighbor).isEmpty()) {
				continue;
			}
			// Klick auf Kisten, Werkbänke usw. würde sie öffnen statt einen Block zu setzen.
			if (mc.level.getBlockEntity(neighbor) != null
				|| AutoBuild.INTERACTIVE.contains(BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath())) {
				continue;
			}
			Direction face = dir.getOpposite();
			Vec3 hit = Vec3.atCenterOf(neighbor).add(face.getStepX() * 0.5, face.getStepY() * 0.5, face.getStepZ() * 0.5);
			if (eyes.distanceToSqr(hit) > 4.4 * 4.4) {
				continue;
			}
			return new BlockHitResult(hit, face, neighbor, false);
		}
		return null;
	}
}
