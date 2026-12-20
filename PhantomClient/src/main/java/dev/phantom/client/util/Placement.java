package dev.phantom.client.util;

import java.util.function.Predicate;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** Blöcke setzen: passende Stelle zum Anklicken suchen, Blickziel bestimmen, Slot wählen, klicken. */
public final class Placement {
	/** Etwas unter Minecrafts 4,5 Blöcken, damit der Server nie wegen Rundung ablehnt. */
	public static final double REACH = 4.45;
	private static final double[] ACROSS = {0.5, 0.3, 0.7, 0.12, 0.88};

	/** Stelle zum Anklicken: cell = neuer Block, support = angeklickter Nachbar. */
	public record Spot(BlockPos cell, BlockHitResult hit, float yaw, float pitch) {
	}

	/** Slot, den nur der Server sieht. -1 = kein Unterschied. */
	private static int spoofedSlot = -1;

	private Placement() {
	}

	/**
	 * Sucht eine von eye aus wirklich sichtbare Stelle, an die man klicken muss, damit in cell ein Block entsteht.
	 * Bevorzugt wird, was nahe an preferYaw liegt. null = keine.
	 */
	public static Spot find(Vec3 eye, BlockPos cell, float preferYaw, double reach) {
		Spot best = null;
		double bestScore = Double.MAX_VALUE;
		for (Direction side : Direction.values()) {
			BlockPos support = cell.relative(side);
			Direction face = side.getOpposite();
			Vec3 center = faceCenter(support, face);
			double front = (eye.x - center.x) * face.getStepX() + (eye.y - center.y) * face.getStepY()
				+ (eye.z - center.z) * face.getStepZ();
			if (front < 0.02 || !Blocks.isSupport(support)) {
				continue;
			}
			// Zusätzlich die Stelle der Fläche, die dem Auge am nächsten liegt
			double nearX = Mth.clamp(eye.x - support.getX(), 0.1, 0.9);
			double nearY = Mth.clamp(eye.y - support.getY(), 0.1, 0.9);
			double nearZ = Mth.clamp(eye.z - support.getZ(), 0.1, 0.9);
			// Und die Stelle, die man trifft, ohne sich zur Seite zu drehen
			Vec3 prefer = Rotations.direction(preferYaw, 0);
			double toward = -(prefer.x * face.getStepX() + prefer.z * face.getStepZ());
			double straight = toward < 0.1 ? 0.5 : Mth.clamp(face.getAxis() == Direction.Axis.X
				? eye.z + prefer.z * front / toward - support.getZ() : eye.x + prefer.x * front / toward - support.getX(),
				0.04, 0.96);
			for (int i = 0; i <= ACROSS.length + 1; i++) {
				for (int j = 0; j <= ACROSS.length; j++) {
					double u = i < ACROSS.length ? ACROSS[i] : i > ACROSS.length ? straight : face.getAxis() == Direction.Axis.X ? nearZ : nearX;
					double v = j < ACROSS.length ? ACROSS[j] : face.getAxis() == Direction.Axis.Y ? nearZ : nearY;
					Vec3 point = switch (face.getAxis()) {
						case X -> new Vec3(center.x, support.getY() + v, support.getZ() + u);
						case Y -> new Vec3(support.getX() + u, center.y, support.getZ() + v);
						case Z -> new Vec3(support.getX() + u, support.getY() + v, center.z);
					};
					float yaw = Rotations.yawTo(eye, point);
					float pitch = Rotations.pitchTo(eye, point);
					double turn = Math.abs(Mth.wrapDegrees(yaw - preferYaw)) * Math.cos(Math.toRadians(pitch));
					double edge = Math.max(Math.abs(u - 0.5), Math.abs(v - 0.5));
					double score = turn * 2 + Math.max(0, edge - 0.2) * 15;
					if (score >= bestScore) {
						continue;
					}
					BlockHitResult hit = clip(eye, point.add(point.subtract(eye).normalize().scale(0.05)));
					if (hit.getType() != HitResult.Type.BLOCK || !hit.getBlockPos().equals(support)
						|| hit.getDirection() != face || hit.getLocation().distanceToSqr(eye) > reach * reach) {
						continue;
					}
					bestScore = score;
					best = new Spot(cell.immutable(), hit, yaw, pitch);
				}
			}
		}
		return best;
	}

	/** Wie {@link #find}, aber auch Seiten, die man von hier aus nicht sehen kann. */
	public static Spot findHidden(Vec3 eye, BlockPos cell, double reach) {
		Spot best = null;
		double bestDistance = reach * reach;
		for (Direction side : Direction.values()) {
			BlockPos support = cell.relative(side);
			if (!Blocks.isSupport(support)) {
				continue;
			}
			Direction face = side.getOpposite();
			Vec3 point = faceCenter(support, face);
			double distance = point.distanceToSqr(eye);
			if (distance < bestDistance) {
				bestDistance = distance;
				best = new Spot(cell.immutable(), new BlockHitResult(point, face, support, false),
					Rotations.yawTo(eye, point), Rotations.pitchTo(eye, point));
			}
		}
		return best;
	}

	/** Sichtbare Stelle auf diesem Block, am liebsten nahe der jetzigen Blickrichtung. null = verdeckt oder zu weit. */
	public static Vec3 visiblePoint(Vec3 eye, BlockPos pos, double reach) {
		double[] offsets = {0, -0.3, 0.3};
		Vec3 best = null;
		float bestAngle = Float.MAX_VALUE;
		for (Direction face : Direction.values()) {
			Vec3 center = faceCenter(pos, face);
			if (eye.subtract(center).dot(Vec3.atLowerCornerOf(face.getUnitVec3i())) < 0.02) {
				continue;
			}
			for (double u : offsets) {
				for (double v : offsets) {
					Vec3 point = switch (face.getAxis()) {
						case X -> center.add(0, u, v);
						case Y -> center.add(u, 0, v);
						case Z -> center.add(u, v, 0);
					};
					float angle = Rotations.angleTo(Rotations.yawTo(eye, point), Rotations.pitchTo(eye, point));
					if (angle >= bestAngle || point.distanceToSqr(eye) > reach * reach) {
						continue;
					}
					BlockHitResult hit = clip(eye, point.add(point.subtract(eye).normalize().scale(0.05)));
					if (hit.getType() == HitResult.Type.BLOCK && hit.getBlockPos().equals(pos)) {
						bestAngle = angle;
						best = hit.getLocation();
					}
				}
			}
		}
		return best;
	}

	private static Vec3 faceCenter(BlockPos pos, Direction face) {
		return Vec3.atCenterOf(pos).add(face.getStepX() * 0.5, face.getStepY() * 0.5, face.getStepZ() * 0.5);
	}

	private static BlockHitResult clip(Vec3 from, Vec3 to) {
		Minecraft mc = Minecraft.getInstance();
		return mc.level.clip(new ClipContext(from, to, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, mc.player));
	}

	/** Was trifft der Blick, den der Server kennt? */
	public static BlockHitResult look(double reach) {
		Vec3 eye = Minecraft.getInstance().player.getEyePosition();
		return clip(eye, eye.add(Rotations.direction(Rotations.serverYaw(), Rotations.serverPitch()).scale(reach)));
	}

	/** Wo entsteht der neue Block bei einem Klick auf diese Stelle? */
	public static BlockPos cellOf(BlockHitResult hit) {
		return Blocks.isFree(hit.getBlockPos()) ? hit.getBlockPos() : hit.getBlockPos().relative(hit.getDirection());
	}

	// ------------------------------------------------------------------ Slot

	/** Hotbar-Slot zum Bauen: der aktuelle, wenn er passt, sonst der mit den meisten passenden Blöcken. */
	public static int findSlot(Predicate<ItemStack> filter) {
		Inventory inv = Minecraft.getInstance().player.getInventory();
		if (filter.test(inv.getItem(inv.getSelectedSlot()))) {
			return inv.getSelectedSlot();
		}
		if (spoofedSlot >= 0 && filter.test(inv.getItem(spoofedSlot))) {
			return spoofedSlot;
		}
		int best = -1;
		for (int slot = 0; slot < 9; slot++) {
			if (filter.test(inv.getItem(slot))
				&& (best < 0 || inv.getItem(slot).getCount() > inv.getItem(best).getCount())) {
				best = slot;
			}
		}
		return best;
	}

	/** Der Server glaubt ab jetzt, dieser Slot sei gewählt. -1 = wieder der echte. */
	public static void spoofSlot(int slot) {
		spoofedSlot = slot;
	}

	/** Für den Mixin: Slot, der an den Server geht. */
	public static int serverSlot(int selected) {
		return spoofedSlot >= 0 ? spoofedSlot : selected;
	}

	/** Klickt mit dem Block aus diesem Slot. Danach ist wieder der vorherige Slot gewählt. */
	public static boolean click(int slot, BlockHitResult hit) {
		Minecraft mc = Minecraft.getInstance();
		LocalPlayer player = mc.player;
		Inventory inv = player.getInventory();
		int old = inv.getSelectedSlot();
		inv.setSelectedSlot(slot);
		InteractionResult result = mc.gameMode.useItemOn(player, InteractionHand.MAIN_HAND, hit);
		boolean placed = result.consumesAction();
		if (placed) {
			player.swing(InteractionHand.MAIN_HAND);
		}
		inv.setSelectedSlot(old);
		return placed;
	}
}
