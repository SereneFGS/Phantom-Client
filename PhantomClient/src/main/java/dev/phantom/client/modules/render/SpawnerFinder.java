package dev.phantom.client.modules.render;

import java.util.HashSet;
import java.util.Set;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.SpawnerBlockEntity;
import net.minecraft.world.level.block.entity.TrialSpawnerBlockEntity;
import net.minecraft.world.level.block.entity.vault.VaultBlockEntity;

import dev.phantom.client.setting.BoolSetting;
import dev.phantom.client.util.Chat;

/** Findet Spawner, Trial-Spawner und Tresore und zeigt an, welches Monster herauskommt. */
public class SpawnerFinder extends BlockEntityFinder {
	private final Entry spawners = new Entry("Spawner", 0xFFFF1744, true);
	private final Entry trialSpawners = new Entry("Trial-Spawner", 0xFFFF9100, true);
	private final Entry vaults = new Entry("Tresore", 0xFF26C6DA, false);
	public final BoolSetting message = add(new BoolSetting("Chat-Nachricht",
		"Neu gefundene Spawner mit Koordinaten in den Chat schreiben (nur für dich).", true));

	private final Set<BlockPos> reported = new HashSet<>();
	private ClientLevel level;

	public SpawnerFinder() {
		super("SpawnerFinder", "Findet Spawner und zeigt, welches Monster herauskommt.", true);
	}

	@Override
	protected Entry classify(BlockEntity be) {
		return switch (be) {
			case SpawnerBlockEntity spawner -> spawners;
			case TrialSpawnerBlockEntity trial -> trialSpawners;
			case VaultBlockEntity vault -> vaults;
			default -> null;
		};
	}

	@Override
	protected String nameOf(BlockEntity be) {
		if (be instanceof SpawnerBlockEntity spawner) {
			Entity mob = spawner.getSpawner().getOrCreateDisplayEntity(mc.level, be.getBlockPos());
			if (mob != null) {
				return "Spawner: " + mob.getType().getDescription().getString();
			}
		}
		return super.nameOf(be);
	}

	@Override
	protected void onFound(BlockEntity be, Entry entry) {
		if (level != mc.level) {
			level = mc.level; // andere Welt oder Dimension, andere Koordinaten
			reported.clear();
		}
		BlockPos pos = be.getBlockPos();
		if (entry == spawners && message.isOn() && reported.add(pos.immutable())) {
			Chat.info(nameOf(be) + " bei " + pos.getX() + " " + pos.getY() + " " + pos.getZ());
		}
	}
}
