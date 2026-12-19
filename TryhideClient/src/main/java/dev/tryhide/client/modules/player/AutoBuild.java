package dev.tryhide.client.modules.player;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import dev.tryhide.client.module.Category;
import dev.tryhide.client.module.Module;
import dev.tryhide.client.render.Render3D;
import dev.tryhide.client.setting.ModeSetting;
import dev.tryhide.client.setting.NumberSetting;
import dev.tryhide.client.util.Chat;

/** Baut einfache Formen aus dem Block in deiner Hand (oder dem ersten Block in der Hotbar). */
public class AutoBuild extends Module {
	/** Blöcke, die bei Rechtsklick ein Menü öffnen oder umschalten. Wird auch von Scaffold benutzt. */
	static final Set<String> INTERACTIVE = Set.of("crafting_table", "anvil", "chipped_anvil", "damaged_anvil",
		"enchanting_table", "note_block", "repeater", "comparator", "lever", "smithing_table", "loom", "cartography_table",
		"grindstone", "stonecutter", "beacon", "bell");

	public final ModeSetting template = add(new ModeSetting("Vorlage", "Was gebaut wird.", "Plattform 3x3",
		"Plattform 3x3", "Plattform 5x5", "Wand 5x3", "Säule", "Treppe", "Ring 7x7"));
	public final NumberSetting perTick = add(new NumberSetting("Tempo", "Blöcke pro Tick.", 1, 1, 4, 1));
	public final NumberSetting pillarHeight = add(new NumberSetting("Säulenhöhe", "", 5, 2, 20, 1))
		.visibleWhen(() -> template.is("Säule"));

	private final List<BlockPos> plan = new ArrayList<>();
	private int idleTicks;

	public AutoBuild() {
		super("AutoBuild", "Baut einfache Formen (Plattform, Wand, Säule, Treppe, Ring) aus dem Block in deiner Hand.",
			Category.PLAYER);
	}

	@Override
	public boolean savesState() {
		return false;
	}

	@Override
	public String getSuffix() {
		return template.get();
	}

	@Override
	protected void onEnable() {
		plan.clear();
		idleTicks = 0;
		if (!inGame()) {
			return;
		}
		BlockPos feet = mc.player.blockPosition();
		Direction facing = mc.player.getDirection();
		Direction right = facing.getClockWise();
		int fx = facing.getStepX();
		int fz = facing.getStepZ();
		int rx = right.getStepX();
		int rz = right.getStepZ();
		switch (template.get()) {
			case "Plattform 5x5" -> square(feet.below(), 2, false);
			case "Wand 5x3" -> {
				for (int h = 0; h < 3; h++) {
					for (int w = -2; w <= 2; w++) {
						plan.add(feet.offset(fx * 2 + rx * w, h, fz * 2 + rz * w));
					}
				}
			}
			case "Säule" -> {
				for (int h = 0; h < pillarHeight.getInt(); h++) {
					plan.add(feet.offset(fx * 2, h, fz * 2));
				}
			}
			case "Treppe" -> {
				for (int i = 1; i <= 5; i++) {
					plan.add(feet.offset(fx * i, i - 1, fz * i));
				}
			}
			case "Ring 7x7" -> square(feet.below(), 3, true);
			default -> square(feet.below(), 1, false);
		}
	}

	private void square(BlockPos center, int r, boolean ringOnly) {
		for (int dx = -r; dx <= r; dx++) {
			for (int dz = -r; dz <= r; dz++) {
				if (ringOnly && Math.abs(dx) != r && Math.abs(dz) != r) {
					continue;
				}
				plan.add(center.offset(dx, 0, dz));
			}
		}
	}

	private boolean isFree(BlockPos pos) {
		BlockState state = mc.level.getBlockState(pos);
		return state.isAir() || state.canBeReplaced();
	}

	private boolean selectBlock() {
		Inventory inv = mc.player.getInventory();
		if (mc.player.getMainHandItem().getItem() instanceof BlockItem) {
			return true;
		}
		for (int i = 0; i < 9; i++) {
			if (inv.getItem(i).getItem() instanceof BlockItem) {
				inv.setSelectedSlot(i);
				return true;
			}
		}
		return false;
	}

	/** Trefferpunkt auf einem festen Nachbarblock oder null. */
	private BlockHitResult hitFor(BlockPos pos) {
		Vec3 eyes = mc.player.getEyePosition();
		for (Direction dir : Direction.values()) {
			BlockPos neighbor = pos.relative(dir);
			BlockState state = mc.level.getBlockState(neighbor);
			if (state.isAir() || state.canBeReplaced() || state.getShape(mc.level, neighbor).isEmpty()) {
				continue;
			}
			if (mc.level.getBlockEntity(neighbor) != null
				|| INTERACTIVE.contains(BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath())) {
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

	private boolean blockedByEntity(BlockPos pos) {
		return mc.player.getBoundingBox().intersects(new AABB(pos));
	}

	@Override
	public void onTick() {
		if (!inGame() || mc.gameMode == null || mc.screen != null) {
			return;
		}
		plan.removeIf(pos -> !isFree(pos));
		if (plan.isEmpty()) {
			Chat.info("AutoBuild fertig.");
			setEnabled(false);
			return;
		}
		if (!selectBlock()) {
			Chat.info("AutoBuild: keine Blöcke in der Hotbar.");
			setEnabled(false);
			return;
		}
		int placed = 0;
		for (BlockPos pos : new ArrayList<>(plan)) {
			if (placed >= perTick.getInt()) {
				break;
			}
			if (blockedByEntity(pos)) {
				continue;
			}
			BlockHitResult hit = hitFor(pos);
			if (hit == null) {
				continue;
			}
			mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND, hit);
			mc.player.swing(InteractionHand.MAIN_HAND);
			placed++;
		}
		if (placed == 0) {
			if (++idleTicks > 40) {
				Chat.info("AutoBuild: Rest ist zu weit weg oder hat keinen Halt.");
				setEnabled(false);
			}
		} else {
			idleTicks = 0;
		}
	}

	@Override
	public void onRender3D(Render3D r) {
		for (BlockPos pos : plan) {
			r.outlineBox(new AABB(pos), 0x9000E5FF, 1.2f, false);
		}
	}
}
