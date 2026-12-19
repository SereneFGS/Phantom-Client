package dev.tryhide.client.modules.render;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.ShulkerBoxBlock;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.DispenserBlockEntity;
import net.minecraft.world.level.block.entity.EnderChestBlockEntity;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraft.world.level.block.entity.ShulkerBoxBlockEntity;
import net.minecraft.world.level.block.entity.SpawnerBlockEntity;
import net.minecraft.world.level.block.entity.TrappedChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.VoxelShape;

import dev.tryhide.client.module.Category;
import dev.tryhide.client.module.Module;
import dev.tryhide.client.render.Render3D;
import dev.tryhide.client.setting.BoolSetting;
import dev.tryhide.client.setting.ColorSetting;
import dev.tryhide.client.setting.ModeSetting;
import dev.tryhide.client.setting.NumberSetting;

public class StorageESP extends Module {
	public final ModeSetting mode = add(
		new ModeSetting("Modus", "Wie die Blöcke markiert werden.", "Beides", "Umriss", "Füllung", "Beides"));
	public final NumberSetting outlineAlpha = add(
		new NumberSetting("Umriss-Deckkraft", "Deckkraft der Linien.", 255, 20, 255, 5))
		.visibleWhen(() -> !mode.is("Füllung"));
	public final NumberSetting fillAlpha = add(
		new NumberSetting("Füllungs-Deckkraft", "Deckkraft der Füllung.", 45, 5, 255, 5))
		.visibleWhen(() -> !mode.is("Umriss"));
	public final NumberSetting lineWidth = add(new NumberSetting("Linienbreite", "Dicke der Linien.", 2.0, 1.0, 6.0, 0.5))
		.visibleWhen(() -> !mode.is("Füllung"));
	public final BoolSetting throughWalls = add(new BoolSetting("Durch Wände", "Auch hinter Blöcken anzeigen.", true));
	public final BoolSetting tracers = add(new BoolSetting("Tracer", "Linien zu jedem markierten Block.", false));
	public final BoolSetting realShulkerColor = add(new BoolSetting("Shulker-Echtfarbe",
		"Shulkerkisten in ihrer eingefärbten Farbe statt einer festen Farbe.", true));
	public final NumberSetting range = add(
		new NumberSetting("Reichweite", "Maximale Entfernung (0 = alle geladenen Chunks).", 0, 0, 512, 16).suffix("m"));

	private final Entry chests = entry("Kisten", 0xFF66BB6A, true);
	private final Entry trapped = entry("Redstone-Kisten", 0xFFFF7043, true);
	private final Entry enderChests = entry("Endertruhen", 0xFF42A5F5, true);
	private final Entry shulkers = entry("Shulkerkisten", 0xFFAB47BC, true);
	private final Entry barrels = entry("Fässer", 0xFFD4A15A, true);
	private final Entry hoppers = entry("Trichter", 0xFF90A4AE, false);
	private final Entry dispensers = entry("Spender/Werfer", 0xFFBDBDBD, false);
	private final Entry furnaces = entry("Öfen", 0xFF8D6E63, false);
	private final Entry spawners = entry("Spawner", 0xFFFF1744, true);
	private final Entry trialSpawners = entry("Trial-Spawner", 0xFFFF9100, true);

	private record Hit(AABB box, Entry entry, int rgb) {
	}

	private final class Entry {
		final BoolSetting enabled;
		final ColorSetting color;

		Entry(String name, int argb, boolean on) {
			enabled = add(new BoolSetting(name, name + " markieren.", on));
			color = add(new ColorSetting(name + " Farbe", "", argb)).visibleWhen(enabled::isOn);
		}
	}

	private Entry entry(String name, int argb, boolean on) {
		return new Entry(name, argb, on);
	}

	private List<Hit> cache = new ArrayList<>();
	private int timer;

	public StorageESP() {
		super("StorageESP", "Markiert Kisten, Shulker, Spawner und andere Lager-Blöcke.", Category.RENDER);
	}

	@Override
	protected void onEnable() {
		timer = 0;
	}

	@Override
	protected void onDisable() {
		cache = new ArrayList<>();
	}

	@Override
	public String getSuffix() {
		return Integer.toString(cache.size());
	}

	@Override
	public void onTick() {
		if (!inGame()) {
			cache = new ArrayList<>();
			return;
		}
		if (timer-- > 0) {
			return;
		}
		timer = 10;
		scan();
	}

	private void scan() {
		List<Hit> hits = new ArrayList<>();
		int radius = Math.max(2, mc.options.getEffectiveRenderDistance()) + 1;
		double maxDist = range.get();
		double maxDistSq = maxDist * maxDist;

		ChunkPos.rangeClosed(mc.player.chunkPosition(), radius)
			.filter(c -> mc.level.hasChunk(c.x(), c.z()))
			.map(c -> mc.level.getChunk(c.x(), c.z()))
			.filter(Objects::nonNull)
			.forEach((LevelChunk chunk) -> {
				for (BlockEntity be : chunk.getBlockEntities().values()) {
					Entry entry = classify(be);
					if (entry == null || !entry.enabled.isOn()) {
						continue;
					}
					BlockPos pos = be.getBlockPos();
					if (maxDist > 0 && mc.player.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5,
						pos.getZ() + 0.5) > maxDistSq) {
						continue;
					}
					AABB box = boxFor(be);
					if (box != null) {
						hits.add(new Hit(box, entry, colorFor(be, entry)));
					}
				}
			});
		cache = hits;
	}

	private Entry classify(BlockEntity be) {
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
		if (be instanceof DispenserBlockEntity) {
			return dispensers;
		}
		if (be instanceof AbstractFurnaceBlockEntity) {
			return furnaces;
		}
		if (be instanceof SpawnerBlockEntity) {
			return spawners;
		}
		String path = BuiltInRegistries.BLOCK.getKey(be.getBlockState().getBlock()).getPath();
		if (path.equals("trial_spawner")) {
			return trialSpawners;
		}
		return null;
	}

	private int colorFor(BlockEntity be, Entry entry) {
		if (entry == shulkers && realShulkerColor.isOn()
			&& be.getBlockState().getBlock() instanceof ShulkerBoxBlock shulkerBlock) {
			var dye = shulkerBlock.getColor();
			if (dye != null) {
				return dye.getTextureDiffuseColor() & 0xFFFFFF;
			}
		}
		return entry.color.getRgb();
	}

	private AABB boxFor(BlockEntity be) {
		BlockPos pos = be.getBlockPos();
		BlockState state = be.getBlockState();

		if (be instanceof ChestBlockEntity && state.hasProperty(ChestBlock.TYPE)) {
			ChestType type = state.getValue(ChestBlock.TYPE);
			if (type == ChestType.LEFT) {
				// Die zweite Hälfte einer Doppelkiste wird von der rechten Hälfte mitgezeichnet.
				return null;
			}
			AABB box = shapeBox(pos, state);
			if (type != ChestType.SINGLE) {
				BlockPos other = pos.relative(ChestBlock.getConnectedDirection(state));
				box = box.minmax(shapeBox(other, mc.level.getBlockState(other)));
			}
			return box;
		}
		return shapeBox(pos, state);
	}

	private AABB shapeBox(BlockPos pos, BlockState state) {
		VoxelShape shape = state.getShape(mc.level, pos);
		if (shape.isEmpty()) {
			return new AABB(pos);
		}
		return shape.bounds().move(pos);
	}

	@Override
	public void onRender3D(Render3D r) {
		if (cache.isEmpty()) {
			return;
		}
		boolean outline = !mode.is("Füllung");
		boolean fill = !mode.is("Umriss");
		boolean seeThrough = throughWalls.isOn();
		float width = lineWidth.getFloat();
		int oa = outlineAlpha.getInt();
		int fa = fillAlpha.getInt();

		for (Hit hit : cache) {
			int rgb = hit.rgb();
			if (fill) {
				r.fillBox(hit.box(), (fa << 24) | rgb, seeThrough);
			}
			if (outline) {
				r.outlineBox(hit.box(), (oa << 24) | rgb, width, seeThrough);
			}
			if (tracers.isOn()) {
				r.tracer(hit.box().getCenter(), (oa << 24) | rgb, 1.5f);
			}
		}
	}
}
