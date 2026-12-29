package dev.vanta.client.modules.render;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.vehicle.minecart.MinecartChest;
import net.minecraft.world.entity.vehicle.minecart.MinecartHopper;
import net.minecraft.world.level.block.ShulkerBoxBlock;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.DispenserBlockEntity;
import net.minecraft.world.level.block.entity.DropperBlockEntity;
import net.minecraft.world.level.block.entity.EnderChestBlockEntity;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraft.world.level.block.entity.ShulkerBoxBlockEntity;
import net.minecraft.world.level.block.entity.SpawnerBlockEntity;
import net.minecraft.world.level.block.entity.TrappedChestBlockEntity;

import dev.vanta.client.module.Modules;
import dev.vanta.client.setting.BoolSetting;

/** Markiert Kisten, Shulker und andere Lager-Blöcke, jede Art in ihrer Farbe. */
public class StorageESP extends BlockEntityFinder {
	public final BoolSetting realShulkerColor = add(new BoolSetting("Shulker-Echtfarbe",
		"Gefärbte Shulkerkisten in ihrer eigenen Farbe statt einer festen Farbe.", true));

	private final Entry chests = entry("Kisten", 0xFF66BB6A, true);
	private final Entry trapped = entry("Redstone-Kisten", 0xFFFF7043, true);
	private final Entry enderChests = entry("Endertruhen", 0xFF42A5F5, true);
	private final Entry shulkers = entry("Shulkerkisten", 0xFFAB47BC, true);
	private final Entry barrels = entry("Fässer", 0xFFD4A15A, true);
	private final Entry hoppers = entry("Trichter", 0xFF90A4AE, false);
	private final Entry dispensers = entry("Spender", 0xFFBDBDBD, false);
	private final Entry droppers = entry("Werfer", 0xFFBDBDBD, false);
	private final Entry furnaces = entry("Öfen", 0xFF8D6E63, false);
	private final Entry chestCarts = entry("Loren mit Kiste", 0xFFFFCA28, true);
	private final Entry hopperCarts = entry("Loren mit Trichter", 0xFF78909C, true);
	private final Entry spawners = entry("Spawner", 0xFFFF1744, true);
	private final Entry trialSpawners = entry("Trial-Spawner", 0xFFFF9100, true);

	private Entry entry(String name, int argb, boolean on) {
		return new Entry(name, argb, on);
	}

	public StorageESP() {
		super("StorageESP", "Markiert Kisten, Shulker, Spawner und andere Lager-Blöcke.", false);
		// Waren früher eine gemeinsame Art
		for (Entry entry : new Entry[] {dispensers, droppers}) {
			entry.enabled.formerly("Spender/Werfer");
			entry.color.formerly("Spender/Werfer Farbe");
		}
	}

	@Override
	protected Entry classify(BlockEntity be) {
		if (be instanceof TrappedChestBlockEntity) {
			return trapped;
		}
		if (be instanceof ChestBlockEntity) {
			return chests;
		}
		if (be instanceof EnderChestBlockEntity) {
			return enderChests;
		}
		if (be instanceof ShulkerBoxBlockEntity) {
			return shulkers;
		}
		if (be instanceof BarrelBlockEntity) {
			return barrels;
		}
		if (be instanceof HopperBlockEntity) {
			return hoppers;
		}
		if (be instanceof DropperBlockEntity) { // vor dem Spender, denn ein Werfer ist auch einer
			return droppers;
		}
		if (be instanceof DispenserBlockEntity) {
			return dispensers;
		}
		if (be instanceof AbstractFurnaceBlockEntity) {
			return furnaces;
		}
		if (be instanceof SpawnerBlockEntity) {
			return Modules.SPAWNER_FINDER.isEnabled() ? null : spawners; // sonst doppelt beschriftet
		}
		String path = BuiltInRegistries.BLOCK.getKey(be.getBlockState().getBlock()).getPath();
		if (path.equals("trial_spawner")) {
			return Modules.SPAWNER_FINDER.isEnabled() ? null : trialSpawners;
		}
		return null;
	}

	/** In Minenschächten liegt die Beute in Loren. Das sind Wesen, keine Blöcke. */
	@Override
	protected Entry classify(Entity entity) {
		return switch (entity) {
			case MinecartChest chest -> chestCarts;
			case MinecartHopper hopper -> hopperCarts;
			default -> null;
		};
	}

	/** Gehört der Block zu den Lager-Blöcken (ohne Spawner)? Für Tracers. */
	public static boolean isStorage(BlockEntity be) {
		return be instanceof ChestBlockEntity || be instanceof EnderChestBlockEntity || be instanceof ShulkerBoxBlockEntity
			|| be instanceof BarrelBlockEntity || be instanceof HopperBlockEntity || be instanceof DispenserBlockEntity
			|| be instanceof AbstractFurnaceBlockEntity;
	}

	@Override
	protected int colorFor(BlockEntity be, Entry entry) {
		if (entry == shulkers && realShulkerColor.isOn()
			&& be.getBlockState().getBlock() instanceof ShulkerBoxBlock shulkerBlock) {
			var dye = shulkerBlock.getColor();
			if (dye != null) {
				return dye.getTextureDiffuseColor() & 0xFFFFFF;
			}
		}
		return super.colorFor(be, entry);
	}
}
