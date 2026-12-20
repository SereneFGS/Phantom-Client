package dev.phantom.client.modules.combat;

import java.util.function.Predicate;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.VegetationBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import dev.phantom.client.module.Category;
import dev.phantom.client.module.Module;
import dev.phantom.client.setting.BoolSetting;

/**
 * Trifft Wesen, die in oder hinter Spinnweben stehen.
 *
 * Minecraft sucht beim Zielen den ersten Block auf der Blicklinie, und eine Spinnwebe ist zum Anvisieren ein voller
 * Block. Liegt so ein Block vor dem Fadenkreuz, wird hier noch einmal gesucht und er dabei übersprungen. Nur wenn
 * dahinter ein Wesen in Reichweite ist, ändert sich etwas. Abbauen kann man die Spinnwebe also weiterhin.
 *
 * Das Ergebnis landet im normalen Fadenkreuz, deshalb nutzen es auch TriggerBot und AutoClicker.
 */
public class HitThroughWebs extends Module {
	public final BoolSetting plants = add(
		new BoolSetting("Gras und Blumen", "Auch durch Gras, Blumen und andere Pflanzen treffen.", true));

	public HitThroughWebs() {
		super("HitThroughWebs", "Trifft Wesen in und hinter Spinnweben.", Category.COMBAT);
	}

	private boolean isIgnored(BlockState state) {
		return state.is(Blocks.COBWEB) || plants.isOn() && state.getBlock() instanceof VegetationBlock;
	}

	/** Für den Mixin: neues Ziel, falls vor dem Fadenkreuz ein Block liegt, der ignoriert werden soll. */
	public HitResult adjust(HitResult original, Entity camera, float partialTicks, double reach) {
		if (!isEnabled() || mc.level == null || !(original instanceof BlockHitResult block)
			|| block.getType() != HitResult.Type.BLOCK || !isIgnored(mc.level.getBlockState(block.getBlockPos()))) {
			return original;
		}
		Vec3 from = camera.getEyePosition(partialTicks);
		Vec3 ray = camera.getViewVector(partialTicks).scale(reach);
		BlockHitResult wall = mc.level.clip(new SkippingClip(from, from.add(ray), camera, this::isIgnored));
		double limit = wall.getType() == HitResult.Type.MISS ? reach * reach : wall.getLocation().distanceToSqr(from);
		AABB area = camera.getBoundingBox().expandTowards(ray).inflate(1.0);
		EntityHitResult entity = ProjectileUtil.getEntityHitResult(camera, from, from.add(ray), area,
			e -> e instanceof LivingEntity && !e.isSpectator() && e.isPickable(), limit);
		return entity != null ? entity : original;
	}

	/** Sichtlinie, für die bestimmte Blöcke nicht da sind. */
	private static final class SkippingClip extends ClipContext {
		private final Predicate<BlockState> skip;

		SkippingClip(Vec3 from, Vec3 to, Entity entity, Predicate<BlockState> skip) {
			super(from, to, Block.OUTLINE, Fluid.NONE, entity);
			this.skip = skip;
		}

		@Override
		public VoxelShape getBlockShape(BlockState state, BlockGetter level, BlockPos pos) {
			return skip.test(state) ? Shapes.empty() : super.getBlockShape(state, level, pos);
		}
	}
}
