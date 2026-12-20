package dev.phantom.client.modules.player;

import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.Set;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import dev.phantom.client.module.Category;
import dev.phantom.client.module.Module;
import dev.phantom.client.render.Render3D;
import dev.phantom.client.setting.BoolSetting;
import dev.phantom.client.setting.NumberSetting;
import dev.phantom.client.util.Keys;
import dev.phantom.client.util.Placement;
import dev.phantom.client.util.Rotations;

/**
 * Baut nach dem ersten Erz den Rest der Ader mit ab.
 *
 * Sobald ein Erz, das du abbaust, verschwindet, werden alle gleichen Erze gesucht, die direkt oder über Eck
 * zusammenhängen. Dann dreht sich der Blick weich zum nächsten sichtbaren Erz, und die linke Maustaste wird für dich
 * gehalten. Abgebaut wird ganz normal mit dem Fadenkreuz, also auch mit der normalen Dauer.
 */
public class VeinMiner extends Module {
	private static final int PRIORITY = 30;

	public final NumberSetting max = add(
		new NumberSetting("Max. Blöcke", "So viele Erze höchstens pro Ader.", 32, 2, 128, 1));
	public final NumberSetting range = add(new NumberSetting("Reichweite",
		"So weit dürfen die Erze von dir entfernt sein. Weiter als 4,5 Blöcke kommt man nicht an sie heran.", 4.5, 2, 4.5,
		0.1).suffix(" Bl."));
	public final NumberSetting speed = add(
		new NumberSetting("Drehtempo", "So schnell dreht sich der Blick höchstens.", 400, 100, 1500, 50).suffix("°/s"));
	public final BoolSetting logs = add(
		new BoolSetting("Baumstämme", "Auch zusammenhängende Baumstämme abbauen.", false));
	public final BoolSetting onlyHeld = add(new BoolSetting("Nur beim Halten",
		"Nur weitermachen, solange du die linke Maustaste selbst hältst.", false));
	public final BoolSetting preview = add(new BoolSetting("Vorschau", "Die restlichen Erze umranden.", true));

	private final Set<BlockPos> vein = new LinkedHashSet<>();
	private BlockPos current;
	private Vec3 aimPoint;
	private boolean holding;
	/** Erz, das du gerade selbst abbaust. */
	private BlockPos watched;
	private String watchedKind;
	private ClientLevel world;
	private int stuck;

	public VeinMiner() {
		super("VeinMiner", "Baut beim Abbauen eines Erzes die ganze Ader mit ab. Schleichen bricht ab.", Category.PLAYER);
	}

	@Override
	public String getSuffix() {
		return vein.isEmpty() ? null : Integer.toString(vein.size());
	}

	@Override
	protected void onDisable() {
		stop();
	}

	private void stop() {
		vein.clear();
		current = null;
		watched = null;
		releaseKey();
	}

	private void releaseKey() {
		if (holding) {
			holding = false;
			Keys.reset(mc.options.keyAttack);
		}
	}

	/** Art des Erzes, bei normalem Stein und Tiefenschiefer gleich. null = wird nicht mit abgebaut. */
	private String kind(BlockState state) {
		String path = BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath();
		if (path.endsWith("_ore") || path.equals("ancient_debris")) {
			return path.replace("deepslate_", "");
		}
		return logs.isOn() && (path.endsWith("_log") || path.endsWith("_stem")) ? path : null;
	}

	@Override
	public void onTick() {
		if (!inGame() || mc.screen != null || !mc.player.isAlive() || mc.player.isSpectator() || world != mc.level) {
			stop();
			world = mc.level;
			return;
		}
		if (vein.isEmpty()) {
			releaseKey();
			watch();
			return;
		}
		if (mc.player.isShiftKeyDown() || onlyHeld.isOn() && !Keys.isPhysicallyDown(mc.options.keyAttack)) {
			stop();
			return;
		}
		mineNext();
	}

	/** Merkt sich das Erz, das du abbaust, und startet, sobald es weg ist. */
	private void watch() {
		if (watched != null && mc.level.getBlockState(watched).isAir()) {
			collect(watched, watchedKind);
			watched = null;
			if (!vein.isEmpty()) {
				mineNext();
			}
			return;
		}
		watched = null;
		if (mc.options.keyAttack.isDown() && mc.hitResult instanceof BlockHitResult hit
			&& hit.getType() == HitResult.Type.BLOCK) {
			watchedKind = kind(mc.level.getBlockState(hit.getBlockPos()));
			watched = watchedKind == null ? null : hit.getBlockPos();
		}
	}

	private void collect(BlockPos start, String kind) {
		Set<BlockPos> seen = new HashSet<>();
		ArrayDeque<BlockPos> open = new ArrayDeque<>();
		open.add(start);
		seen.add(start);
		while (!open.isEmpty()) {
			BlockPos pos = open.poll();
			for (BlockPos next : BlockPos.betweenClosed(pos.offset(-1, -1, -1), pos.offset(1, 1, 1))) {
				if (vein.size() >= max.getInt() - 1) {
					return;
				}
				if (seen.contains(next) || next.distSqr(start) > 16 * 16) {
					continue;
				}
				BlockPos fixed = next.immutable();
				seen.add(fixed);
				if (kind.equals(kind(mc.level.getBlockState(fixed)))) {
					vein.add(fixed);
					open.add(fixed);
				}
			}
		}
	}

	private void mineNext() {
		vein.removeIf(pos -> kind(mc.level.getBlockState(pos)) == null);
		Vec3 eye = mc.player.getEyePosition();
		// Beim angefangenen Block bleiben, solange er sichtbar ist. Sonst ginge der Fortschritt verloren
		Vec3 same = current != null && vein.contains(current) ? Placement.visiblePoint(eye, current, range.get()) : null;
		if (same != null) {
			aimPoint = same;
		} else {
			current = null;
			stuck = 0;
			double best = Double.MAX_VALUE;
			for (BlockPos pos : vein) {
				Vec3 point = Placement.visiblePoint(eye, pos, range.get());
				if (point == null) {
					continue;
				}
				double angle = Rotations.angleTo(Rotations.yawTo(eye, point), Rotations.pitchTo(eye, point));
				if (angle < best) {
					best = angle;
					current = pos;
					aimPoint = point;
				}
			}
		}
		if (current == null || ++stuck > 400) {
			stop(); // Rest ist verdeckt, zu weit weg oder zu hart
			return;
		}
		Rotations.aim(Rotations.Mode.CAMERA_FREE, Rotations.yawTo(eye, aimPoint), Rotations.pitchTo(eye, aimPoint),
			speed.getFloat(), 0.5f, PRIORITY);
	}

	/** Maustaste nur halten, solange das Fadenkreuz wirklich auf dem gewünschten Erz liegt. */
	@Override
	public void onInteract() {
		if (current == null) {
			return;
		}
		boolean onTarget = mc.hitResult instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK
			&& hit.getBlockPos().equals(current);
		Keys.hold(mc.options.keyAttack, onTarget);
		holding = true;
	}

	@Override
	public void onRender3D(Render3D r) {
		if (!preview.isOn()) {
			return;
		}
		for (BlockPos pos : vein) {
			r.outlineBox(new AABB(pos), pos.equals(current) ? 0xFFFFD54F : 0x90FFFFFF, 1f, true);
		}
	}
}
