package dev.phantom.client.modules.player;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

import net.minecraft.world.level.block.Blocks;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.NetherWartBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import dev.phantom.client.module.Category;
import dev.phantom.client.module.Module;
import dev.phantom.client.setting.BoolSetting;
import dev.phantom.client.setting.NumberSetting;

/** Erntet reife Pflanzen in Reichweite und pflanzt sie mit Samen aus der Hotbar neu. */
public class AutoFarm extends Module {
	public final NumberSetting range = add(new NumberSetting("Reichweite", "Wie weit geerntet wird.", 4.5, 2, 5, 0.5).suffix("m"));
	public final NumberSetting perTick = add(new NumberSetting("Tempo", "Aktionen pro Tick.", 2, 1, 6, 1));
	public final BoolSetting replant = add(new BoolSetting("Neu pflanzen", "Nach dem Ernten wieder einpflanzen.", true));
	public final BoolSetting emptyFields = add(new BoolSetting("Leere Felder",
		"Auch leeres Ackerland bepflanzen (mit dem ersten Samen in der Hotbar).", false));
	public final BoolSetting sugarCane = add(new BoolSetting("Zuckerrohr", "Zuckerrohr abernten, unterster Block bleibt.", true));
	public final BoolSetting netherWart = add(new BoolSetting("Netherwarzen", "Auch Netherwarzen ernten.", true));

	/** Ackerland/Seelensand-Position → Samen-Item (Pfad), das dort wieder hin soll. */
	private final Map<BlockPos, String> toReplant = new HashMap<>();

	private ClientLevel world;
	private int pause;

	public AutoFarm() {
		super("AutoFarm", "Erntet reife Pflanzen und pflanzt sie neu (Samen in der Hotbar).", Category.PLAYER);
	}

	@Override
	protected void onDisable() {
		toReplant.clear();
	}

	private static String path(BlockState state) {
		return BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath();
	}

	/** Samen für die Pflanze oder null. */
	private static String seedFor(String crop) {
		return switch (crop) {
			case "wheat" -> "wheat_seeds";
			case "carrots" -> "carrot";
			case "potatoes" -> "potato";
			case "beetroots" -> "beetroot_seeds";
			case "nether_wart" -> "nether_wart";
			default -> null;
		};
	}

	private boolean isMature(BlockPos pos, BlockState state) {
		if (state.getBlock() instanceof CropBlock crop) {
			return crop.isMaxAge(state) && seedFor(path(state)) != null;
		}
		if (netherWart.isOn() && state.is(Blocks.NETHER_WART)) {
			return state.getValue(NetherWartBlock.AGE) >= NetherWartBlock.MAX_AGE;
		}
		return sugarCane.isOn() && state.is(Blocks.SUGAR_CANE) && mc.level.getBlockState(pos.below()).is(Blocks.SUGAR_CANE);
	}

	private int findSeed(Inventory inv, String seed) {
		for (int i = 0; i < 9; i++) {
			var stack = inv.getItem(i);
			if (!stack.isEmpty() && BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath().equals(seed)) {
				return i;
			}
		}
		return -1;
	}

	private int findAnySeed(Inventory inv, boolean soulSand) {
		for (int i = 0; i < 9; i++) {
			var stack = inv.getItem(i);
			if (stack.isEmpty()) {
				continue;
			}
			String p = BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath();
			boolean wart = p.equals("nether_wart");
			if (soulSand ? wart : (!wart && (p.equals("wheat_seeds") || p.equals("carrot") || p.equals("potato")
				|| p.equals("beetroot_seeds")))) {
				return i;
			}
		}
		return -1;
	}

	private boolean inReach(BlockPos pos) {
		Vec3 eyes = mc.player.getEyePosition();
		double r = range.get();
		return eyes.distanceToSqr(Vec3.atCenterOf(pos)) <= r * r;
	}

	private boolean plant(BlockPos ground, int slot) {
		Inventory inv = mc.player.getInventory();
		int previous = inv.getSelectedSlot();
		inv.setSelectedSlot(slot);
		Vec3 hit = new Vec3(ground.getX() + 0.5, ground.getY() + 1.0, ground.getZ() + 0.5);
		mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND, new BlockHitResult(hit, Direction.UP, ground, false));
		mc.player.swing(InteractionHand.MAIN_HAND);
		inv.setSelectedSlot(previous);
		return true;
	}

	@Override
	public void onTick() {
		if (!inGame() || mc.gameMode == null || mc.screen != null) {
			return;
		}
		if (world != mc.level) {
			world = mc.level;
			toReplant.clear();
		}
		if (pause > 0) {
			pause--;
			return;
		}
		int actions = perTick.getInt();
		Inventory inv = mc.player.getInventory();

		// 1. Neu pflanzen, wo wir geerntet haben
		if (replant.isOn()) {
			Iterator<Map.Entry<BlockPos, String>> it = toReplant.entrySet().iterator();
			while (it.hasNext() && actions > 0) {
				Map.Entry<BlockPos, String> e = it.next();
				BlockPos ground = e.getKey();
				if (mc.player.distanceToSqr(ground.getX() + 0.5, ground.getY() + 0.5, ground.getZ() + 0.5) > 256) {
					it.remove();
					continue;
				}
				if (!inReach(ground) || !mc.level.getBlockState(ground.above()).isAir()) {
					if (!mc.level.getBlockState(ground.above()).isAir()) {
						it.remove();
					}
					continue;
				}
				int slot = findSeed(inv, e.getValue());
				if (slot < 0) {
					continue;
				}
				plant(ground, slot);
				it.remove();
				actions--;
			}
		}

		// 2. Ernten und leere Felder bepflanzen
		int before = actions;
		int r = (int) Math.ceil(range.get());
		BlockPos center = mc.player.blockPosition();
		for (int dx = -r; dx <= r && actions > 0; dx++) {
			for (int dy = -2; dy <= 3 && actions > 0; dy++) {
				for (int dz = -r; dz <= r && actions > 0; dz++) {
					BlockPos pos = center.offset(dx, dy, dz);
					if (!inReach(pos)) {
						continue;
					}
					BlockState state = mc.level.getBlockState(pos);
					if (isMature(pos, state)) {
						String seed = seedFor(path(state));
						mc.gameMode.startDestroyBlock(pos, Direction.UP);
						mc.player.swing(InteractionHand.MAIN_HAND);
						if (seed != null && replant.isOn()) {
							toReplant.put(pos.below(), seed);
						}
						actions--;
						continue;
					}
					if (emptyFields.isOn() && state.isAir()) {
						BlockState ground = mc.level.getBlockState(pos.below());
						boolean farmland = ground.is(Blocks.FARMLAND);
						boolean soulSand = ground.is(Blocks.SOUL_SAND) && netherWart.isOn();
						if (!farmland && !soulSand) {
							continue;
						}
						int slot = findAnySeed(inv, soulSand);
						if (slot >= 0) {
							plant(pos.below(), slot);
							actions--;
						}
					}
				}
			}
		}
		if (actions == before && toReplant.isEmpty()) {
			pause = 4; // nichts zu tun, nicht in jedem Tick alles durchsuchen
		}
	}
}
