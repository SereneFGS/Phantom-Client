package dev.phantom.client.modules.player;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import dev.phantom.client.module.Category;
import dev.phantom.client.module.Module;
import dev.phantom.client.module.Modules;
import dev.phantom.client.setting.BoolSetting;
import dev.phantom.client.setting.ModeSetting;
import dev.phantom.client.setting.NumberSetting;
import dev.phantom.client.util.Blocks;
import dev.phantom.client.util.Placement;
import dev.phantom.client.util.Rotations;
import dev.phantom.client.util.SlotSwap;

/**
 * Rettet dich beim Fallen mit einem Block unter den Füßen.
 *
 * In jedem Tick wird die Flugbahn vorausberechnet. Geht es weiter als eingestellt nach unten, sucht Clutch Stellen, an
 * denen sich ein Block an die Umgebung bauen lässt, und nimmt die, die dem Landepunkt am nächsten kommt. Ist die
 * Lücke zu groß für einen Block, entsteht so nacheinander eine kleine Brücke bis unter dich.
 */
public class Clutch extends Module {
	private static final int PRIORITY = 70;
	private static final int TICKS = 16;
	/** So früh vor einer Kante geht es los. */
	private static final int EDGE_TICKS = 5;

	public final ModeSetting mode = add(new ModeSetting("Modus",
		"Legit: deine Kamera dreht sich mit. Silent: nur der Server sieht die Drehung.", "Legit", "Legit", "Silent"));
	public final NumberSetting minFall = add(new NumberSetting("Ab Falltiefe",
		"Nur retten, wenn es mindestens so tief nach unten geht.", 4, 2, 30, 1).suffix(" Bl."));
	public final NumberSetting speed = add(new NumberSetting("Drehtempo",
		"So schnell dreht sich der Blick höchstens. Beim Retten zählt jede Zehntelsekunde.", 1800, 300, 3000, 100)
		.suffix("°/s"));
	public final BoolSetting spoof = add(new BoolSetting("Spoof",
		"Nur der Server sieht den Block in der Hand, bei dir bleibt dein Slot gewählt.", false));

	public final BoolSetting edge = add(new BoolSetting("Schon an der Kante",
		"Den ersten Block schon setzen, kurz bevor du über eine Kante läufst. Von dünnen Brücken ist man sonst nicht zu retten.",
		true));

	private final SlotSwap slots = new SlotSwap();
	private Placement.Spot plan;
	private int slot = -1;

	public Clutch() {
		super("Clutch", "Setzt beim Fallen automatisch einen Block unter dich. Beim Schleichen nicht.", Category.PLAYER);
	}

	@Override
	public String getSuffix() {
		return mode.get();
	}

	@Override
	protected void onDisable() {
		release();
	}

	private void release() {
		plan = null;
		slots.release(true);
	}

	@Override
	public void onTick() {
		plan = null;
		Vec3[] path = inGame() && mc.gameMode != null && mc.screen == null ? fallPath(mc.player) : null;
		slot = path == null ? -1 : Placement.findSlot(Blocks::isBuildingBlock);
		if (slot < 0) {
			release();
			return;
		}
		plan = findSpot(mc.player, path);
		if (plan == null) {
			release();
			return;
		}
		slots.select(slot, spoof.isOn());
		Rotations.aim(mode.is("Legit") ? Rotations.Mode.CAMERA_FREE : Rotations.Mode.SILENT, plan.yaw(), plan.pitch(),
			speed.getFloat(), 0.5f, PRIORITY);
		Rotations.follow();
	}

	/** Fußpositionen der nächsten Ticks oder null, wenn keine Rettung nötig ist. */
	private Vec3[] fallPath(LocalPlayer player) {
		if (player.getAbilities().flying || player.isSpectator() || player.isFallFlying() || player.isPassenger()
			|| player.onClimbable() || player.isInWater() || player.isShiftKeyDown() || !player.isAlive()
			|| Modules.SCAFFOLD.isHoldingHeight()) {
			return null;
		}
		Vec3 feet = player.position();
		double vx = player.getX() - player.xo;
		double vz = player.getZ() - player.zo;
		if (player.onGround()) {
			int ticks = 0;
			while (!isFree(feet.add(0, -0.1, 0))) {
				if (!edge.isOn() || ++ticks > EDGE_TICKS || vx * vx + vz * vz < 0.0004) {
					return null;
				}
				feet = feet.add(vx, 0, vz);
			}
		}
		double top = feet.y;
		double vy = player.onGround() ? 0 : player.getDeltaMovement().y;
		Vec3[] path = new Vec3[TICKS];
		for (int i = 0; i < TICKS; i++) {
			path[i] = feet;
			Vec3 next = feet.add(vx, vy, vz);
			if (!isFree(next)) {
				if (isFree(feet.add(0, vy, 0))) {
					vx = 0; // gegen eine Wand
					vz = 0;
					next = feet.add(0, vy, 0);
				} else if (vy > 0) {
					vy = 0; // Decke
					next = feet;
				} else if (top - next.y <= minFall.get()) {
					return null; // landet von selbst
				} else {
					next = feet;
				}
			}
			if (!mc.level.getFluidState(BlockPos.containing(next)).isEmpty()) {
				return null; // Wasser fängt den Sturz ab
			}
			feet = next;
			vx *= 0.91;
			vz *= 0.91;
			vy = (vy - 0.08) * 0.98;
		}
		int depth = (int) Math.ceil(minFall.get() - (top - feet.y));
		return depth > 0 && isGroundBelow(feet, depth) ? null : path;
	}

	private boolean isFree(Vec3 feet) {
		return mc.level.noCollision(mc.player, mc.player.getBoundingBox().move(feet.subtract(mc.player.position())));
	}

	private boolean isGroundBelow(Vec3 feet, int depth) {
		AABB body = mc.player.getBoundingBox().move(feet.subtract(mc.player.position()));
		if (!mc.level.noCollision(mc.player, body.expandTowards(0, -depth, 0))) {
			return true;
		}
		for (int d = 0; d <= depth; d++) {
			if (!mc.level.getFluidState(BlockPos.containing(feet.x, feet.y - d, feet.z)).isEmpty()) {
				return true; // Wasser fängt den Sturz ab
			}
		}
		return false;
	}

	private record Candidate(BlockPos cell, double score) {
	}

	private Placement.Spot findSpot(LocalPlayer player, Vec3[] path) {
		Vec3 now = player.position();
		BlockPos base = BlockPos.containing(now);
		AABB body = player.getBoundingBox();
		List<Candidate> list = new ArrayList<>();
		for (int dy = -1; dy >= -4; dy--) {
			Vec3 landing = landingAt(path, base.getY() + dy + 1);
			if (landing == null) {
				continue; // dort sind die Füße schon vorbei
			}
			for (int dx = -4; dx <= 4; dx++) {
				for (int dz = -4; dz <= 4; dz++) {
					BlockPos cell = base.offset(dx, dy, dz);
					if (!Blocks.isFree(cell) || body.intersects(new AABB(cell))) {
						continue;
					}
					double gapX = Math.max(0, Math.abs(cell.getX() + 0.5 - landing.x) - 0.5);
					double gapZ = Math.max(0, Math.abs(cell.getZ() + 0.5 - landing.z) - 0.5);
					// Höher gelegene Blöcke bevorzugen: weniger Fallschaden
					list.add(new Candidate(cell, Math.hypot(gapX, gapZ) - dy * 0.15));
				}
			}
		}
		list.sort(Comparator.comparingDouble(Candidate::score));
		Vec3 eye = player.getEyePosition();
		if (mode.is("Silent")) {
			// Diese Drehung kennt der Server erst nach der nächsten Bewegung
			eye = eye.add(player.onGround() ? new Vec3(now.x - player.xo, 0, now.z - player.zo) : path[1].subtract(now));
		}
		// Von hier aus noch nicht zu sehen, aber gleich: schon einmal dorthin drehen
		Vec3 soon = player.getEyePosition().add(path[player.onGround() ? 0 : 1].subtract(now));
		for (Candidate c : list) {
			Placement.Spot spot = Placement.find(eye, c.cell(), Rotations.serverYaw(), Placement.REACH);
			if (spot == null) {
				spot = Placement.find(soon, c.cell(), Rotations.serverYaw(), Placement.REACH);
			}
			if (spot != null) {
				return spot;
			}
		}
		return null;
	}

	/** Wo ist man, wenn die Füße diese Höhe erreichen? null, wenn das schon vorbei ist. */
	private static Vec3 landingAt(Vec3[] path, double top) {
		if (path[0].y < top) {
			return null;
		}
		for (int i = 1; i < path.length; i++) {
			if (path[i].y < top) {
				double t = (path[i - 1].y - top) / (path[i - 1].y - path[i].y);
				return path[i - 1].lerp(path[i], Mth.clamp(t, 0, 1));
			}
		}
		return path[path.length - 1];
	}

	@Override
	public void onInteract() {
		if (plan == null || slot < 0 || !inGame() || mc.gameMode == null) {
			return;
		}
		HitResult look = mode.is("Legit") ? mc.hitResult : Placement.look(Placement.REACH);
		if (look instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK
			&& Blocks.isSupport(hit.getBlockPos()) && Placement.cellOf(hit).equals(plan.cell())
			&& Blocks.isFree(plan.cell())) {
			Placement.click(slot, hit);
		}
	}
}
