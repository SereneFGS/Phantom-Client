package dev.phantom.client.modules.player;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import dev.phantom.client.gui.Draw;
import dev.phantom.client.gui.Theme;
import dev.phantom.client.module.Category;
import dev.phantom.client.module.Module;
import dev.phantom.client.setting.BoolSetting;
import dev.phantom.client.setting.ModeSetting;
import dev.phantom.client.setting.NumberSetting;
import dev.phantom.client.util.Blocks;
import dev.phantom.client.util.Placement;
import dev.phantom.client.util.Rotations;

/**
 * Baut beim Laufen Blöcke unter dich.
 *
 * Am Ende jedes Ticks wird geplant: Die nächsten Schritte werden vorausberechnet, und für die erste Stelle, an der ein
 * Block fehlt, wird ein Punkt auf der Seite eines Nachbarblocks gesucht, den man von dort aus wirklich sehen kann.
 * Dorthin dreht {@link Rotations} weich, bei geradem Laufen also nach hinten unten zur Kante. Am Anfang des nächsten
 * Ticks, genau dann, wenn auch ein echter Klick verarbeitet wird, wird nur gesetzt, wenn das Fadenkreuz wirklich auf
 * einer passenden Stelle liegt.
 */
public class Scaffold extends Module {
	private static final int PRIORITY = 50;
	private static final int LOOK_AHEAD = 8;

	public final ModeSetting mode = add(new ModeSetting("Modus",
		"Legit: deine Kamera dreht sich wirklich mit. Silent: nur der Server sieht die Drehung.", "Legit", "Legit",
		"Silent"));
	public final NumberSetting speed = add(
		new NumberSetting("Drehtempo", "So schnell dreht sich der Blick höchstens.", 600, 150, 2000, 50).suffix("°/s"));
	public final NumberSetting deviation = add(new NumberSetting("Abweichung",
		"Kleine zufällige Schwankung beim Zielen, damit die Drehung nicht wie ein Roboter aussieht.", 1.5, 0, 5, 0.5)
		.suffix("°"));
	public final NumberSetting delay = add(
		new NumberSetting("Verzögerung", "So viele Ticks Pause nach jedem gesetzten Block.", 0, 0, 10, 1));
	public final ModeSetting tower = add(new ModeSetting("Tower",
		"Leertaste halten, ohne zu laufen, baut senkrecht nach oben. Schnell: springt direkt weiter, sobald der Block sitzt.",
		"Schnell", "Aus", "Normal", "Schnell"));
	public final BoolSetting keepY = add(new BoolSetting("Keep Y",
		"Beim Springen im Laufen auf derselben Höhe weiterbauen. Aus = jeder Sprung baut eine Stufe nach oben.", true));
	public final BoolSetting sprint = add(new BoolSetting("Sprint",
		"Beim Bauen weiter sprinten, obwohl der Blick nach hinten geht. Schneller, aber für Server leicht zu erkennen.",
		false));
	public final NumberSetting expand = add(new NumberSetting("Expand",
		"So viele Blöcke zusätzlich vor dir setzen. Die Seiten sieht man nicht, deshalb nur im Modus Silent.", 0, 0, 4, 1))
		.visibleWhen(() -> mode.is("Silent"));
	public final BoolSetting safeWalk = add(new BoolSetting("SafeWalk", "Nie von der Kante fallen.", true));
	public final BoolSetting spoof = add(new BoolSetting("Spoof",
		"Nur der Server sieht den Block in der Hand, bei dir bleibt dein Slot gewählt.", false));
	public final BoolSetting swapBack = add(new BoolSetting("Slot zurück",
		"Nach dem Bauen wieder den vorherigen Hotbar-Slot auswählen.", true)).visibleWhen(() -> !spoof.isOn());
	public final BoolSetting counter = add(
		new BoolSetting("Block-Zähler", "Zeigt unter dem Fadenkreuz, wie viele Blöcke noch da sind.", true));

	private Placement.Spot plan;
	/** In so vielen Ticks soll der geplante Block gesetzt werden. */
	private int planIndex = -1;
	/** Plan zeigt auf eine Seite, die man nicht sieht (Expand). */
	private boolean hidden;
	/** Höhe, in der die Füße beim letzten Bodenkontakt waren. */
	private int floorY = Integer.MIN_VALUE;
	private int cellY;
	private int wait;
	private int sincePlace = 1000;
	private int oldSlot = -1;
	private boolean building;

	public Scaffold() {
		super("Scaffold", "Baut beim Laufen automatisch Blöcke unter dich.", Category.PLAYER);
	}

	@Override
	public String getSuffix() {
		return mode.get();
	}

	@Override
	protected void onEnable() {
		plan = null;
		floorY = Integer.MIN_VALUE;
		sincePlace = 1000;
		wait = 0;
	}

	@Override
	protected void onDisable() {
		release();
	}

	/** Blick und Slot wieder freigeben. */
	private void release() {
		plan = null;
		building = false;
		Placement.spoofSlot(-1);
		if (oldSlot >= 0 && mc.player != null && swapBack.isOn()) {
			mc.player.getInventory().setSelectedSlot(oldSlot);
		}
		oldSlot = -1;
	}

	/** Für den PlayerMixin: an Kanten stehen bleiben? */
	public boolean stopsAtEdges() {
		return isEnabled() && safeWalk.isOn();
	}

	private boolean canBuild() {
		return inGame() && mc.gameMode != null && mc.screen == null && !mc.player.getAbilities().flying
			&& !mc.player.isSpectator() && !mc.player.isPassenger() && !mc.player.isFallFlying() && mc.player.isAlive();
	}

	private boolean isTowering() {
		return !tower.is("Aus") && mc.options.keyJump.isDown() && !Rotations.isMoving();
	}

	// ------------------------------------------------------------------ Planen

	@Override
	public void onTick() {
		sincePlace++;
		if (!canBuild()) {
			release();
			return;
		}
		LocalPlayer player = mc.player;
		int slot = Placement.findSlot(Blocks::isBuildingBlock);
		int feet = Mth.floor(player.getY() + 0.001);
		if (player.onGround() || floorY == Integer.MIN_VALUE) {
			floorY = feet;
		}
		boolean holdHeight = keepY.isOn() && Rotations.isMoving() && mc.options.keyJump.isDown();
		cellY = (holdHeight ? Math.min(floorY, feet) : feet) - 1;
		if (slot < 0 || !isNeeded(player)) {
			release();
			return;
		}
		building = true;
		selectSlot(slot);

		float back = Rotations.moveYaw() + 180f;
		plan = null;
		hidden = false;
		Vec3[] path = path(player);
		float bestCost = Float.MAX_VALUE;
		// Beim einmal gewählten Zeitpunkt bleiben, sonst läuft die Drehung dem Ziel ständig hinterher
		int keep = planIndex - 1;
		planIndex = -1;
		for (int i = 0; i < path.length; i++) {
			Placement.Spot spot = planAt(player, path[i], back);
			if (spot == null) {
				continue;
			}
			// Je früher, desto besser, aber nur, wenn die Drehung bis dahin genau genug ankommt
			Vec3 eye = path[i].add(0, player.getEyeHeight(), 0);
			float cost = Math.max(0, remainingAngle(spot, i + 1) / tolerance(eye, spot) - 1) + i * 0.35f - (i == keep ? 0.8f : 0f);
			if (cost < bestCost) {
				bestCost = cost;
				plan = spot;
				planIndex = i;
			}
		}
		if (plan == null && mode.is("Silent") && expand.getInt() > 0) {
			plan = planAhead(player);
			hidden = plan != null;
		}

		float yaw = plan != null ? plan.yaw() : back;
		float pitch = plan != null ? plan.pitch() : 80f;
		if (plan != null && pitch > 87f) {
			// Fast senkrecht nach unten ist die Himmelsrichtung egal, dann nicht unnötig drehen
			yaw = back;
		}
		Rotations.aim(mode.is("Legit") ? Rotations.Mode.CAMERA_FREE : Rotations.Mode.SILENT, yaw, pitch, speed.getFloat(),
			deviation.getFloat(), PRIORITY);
		Rotations.setSprint(sprint.isOn());
		steerDiagonal(player);
		brakeInAir(player);
	}

	/**
	 * Schräg laufen: Wer genau über die Ecken läuft, braucht dort zwei Blöcke auf einmal und bleibt kurz hängen. Etwas
	 * seitlich versetzt kommen die beiden Kanten abwechselnd, und es geht ohne Pause weiter.
	 */
	private void steerDiagonal(LocalPlayer player) {
		Vec3 dir = Rotations.direction(Rotations.moveYaw(), 0);
		if (!Rotations.isMoving() || Math.min(Math.abs(dir.x), Math.abs(dir.z)) < 0.55) {
			return;
		}
		double signX = Math.signum(dir.x);
		double signZ = Math.signum(dir.z);
		double offset = Mth.positiveModulo(player.getX() * signX - player.getZ() * signZ, 1.0) - 0.5;
		Vec3 right = Rotations.direction(Rotations.moveYaw() + 90f, 0);
		double rightward = right.x * signX - right.z * signZ;
		Rotations.setLane(offset / rightward);
	}

	/** So viel Drehung fehlt nach dieser Anzahl Ticks ungefähr noch (in Grad). */
	private float remainingAngle(Placement.Spot spot, int ticks) {
		float angle = Rotations.angleTo(spot.yaw(), spot.pitch());
		float soft = (float) Math.exp(-ticks * 0.05f * speed.getFloat() / 36f);
		return Math.max(angle * soft, angle - ticks * speed.getFloat() / 20f);
	}

	/** Um so viel Grad darf man daneben zielen und trifft die Fläche trotzdem noch. Je steiler, desto weniger. */
	private static float tolerance(Vec3 eye, Placement.Spot spot) {
		Vec3 point = spot.hit().getLocation();
		double distance = Math.max(0.5, point.distanceTo(eye));
		Vec3 normal = Vec3.atLowerCornerOf(spot.hit().getDirection().getUnitVec3i());
		double facing = Math.abs(point.subtract(eye).normalize().dot(normal));
		return (float) Math.max(0.3, Math.toDegrees(Math.atan(0.3 * facing / distance)));
	}

	/** Kantenschutz beim Landen: Ist unter dem nächsten Schritt noch nichts, kurz in der Luft anhalten. */
	private void brakeInAir(LocalPlayer player) {
		Vec3 v = player.getDeltaMovement();
		double height = player.getY() - (cellY + 1);
		if (!stopsAtEdges() || player.onGround() || v.y >= 0 || height < 0 || height > 1.1 || isTowering()) {
			return;
		}
		// Der fehlende Block kommt gleich im nächsten Tick, oder es ist noch Zeit für einen zweiten Versuch
		if (plan != null && (planIndex == 0 && Rotations.angleTo(plan.yaw(), plan.pitch()) < 2f
			|| planIndex == 1 && height > 0.7)) {
			return;
		}
		AABB below = player.getBoundingBox().expandTowards(0, -height - 0.5, 0);
		if (!mc.level.noCollision(player, below) && mc.level.noCollision(player, below.move(v.x, 0, v.z))) {
			// Früh nur bremsen, das lässt Zeit zum Setzen. Kurz vor der Landung ganz anhalten
			double keep = height > 0.6 ? 0.35 : 0;
			player.setDeltaMovement(v.x * keep, v.y, v.z * keep);
		}
	}

	/** Gibt es gerade etwas zu bauen? Auf festem Boden bleibt der Blick frei. */
	private boolean isNeeded(LocalPlayer player) {
		if (sincePlace < 25 || mc.options.keyJump.isDown() && isTowering() || !player.onGround()) {
			return true;
		}
		Vec3 dir = Rotations.direction(Rotations.moveYaw(), 0);
		for (double d = 0; d <= 2.5; d += 0.5) {
			if (Blocks.isFree(BlockPos.containing(player.getX() + dir.x * d, cellY, player.getZ() + dir.z * d))) {
				return true;
			}
		}
		return false;
	}

	/** Fußposition jetzt und in den nächsten Ticks, so wie Minecraft die Bewegung fortsetzen wird. */
	private Vec3[] path(LocalPlayer player) {
		double vx = player.getX() - player.xo;
		double vz = player.getZ() - player.zo;
		double vy = player.onGround() ? mc.options.keyJump.isDown() ? 0.42 : 0 : player.getDeltaMovement().y;
		if (Rotations.isMoving() && vx * vx + vz * vz < 0.01) {
			Vec3 dir = Rotations.direction(Rotations.moveYaw(), 0);
			vx = dir.x * 0.2;
			vz = dir.z * 0.2;
		}
		Vec3[] path = new Vec3[LOOK_AHEAD + 1];
		path[0] = player.position();
		AABB box = player.getBoundingBox();
		for (int i = 1; i < path.length; i++) {
			Vec3 pos = path[i - 1];
			Vec3 next = pos.add(vx, vy, vz);
			AABB moved = box.move(next.subtract(path[0]));
			if (vy <= 0) {
				if (stopsAtEdges() && player.onGround() && mc.level.noCollision(player, moved.expandTowards(0, -0.6, 0))) {
					next = pos; // SafeWalk hält hier an
				}
				double floor = cellY + 1;
				if (next.y < floor && pos.y >= floor && !player.onGround()) {
					next = new Vec3(next.x, floor, next.z);
					vy = 0;
				}
			}
			if (!player.onGround() || vy > 0) {
				vy = (vy - 0.08) * 0.98;
			}
			path[i] = next;
		}
		return path;
	}

	/** Anklickbare Stelle für den Block, der an dieser Fußposition fehlt, oder null. */
	private Placement.Spot planAt(LocalPlayer player, Vec3 feetPos, float back) {
		BlockPos cell = BlockPos.containing(feetPos.x, cellY, feetPos.z);
		if (feetPos.y < cellY + 1 && !player.onGround()) {
			cell = cell.atY(Mth.floor(feetPos.y + 0.001) - 1);
		}
		if (!Blocks.isFree(cell)) {
			return null;
		}
		Vec3 eye = feetPos.add(0, player.getEyeHeight(), 0);
		AABB body = player.getBoundingBox().move(feetPos.subtract(player.position())).deflate(1.0E-4);
		if (body.intersects(new AABB(cell))) {
			return null;
		}
		Placement.Spot spot = Placement.find(eye, cell, back, Placement.REACH);
		if (spot != null) {
			return spot;
		}
		// Schräg voraus gibt es noch keinen Nachbarn: erst die Ecke füllen, die dem Weg am nächsten liegt
		BlockPos[] corners = new BlockPos[4];
		int n = 0;
		for (Direction side : Direction.Plane.HORIZONTAL) {
			BlockPos corner = cell.relative(side);
			double dx = corner.getX() + 0.5 - feetPos.x;
			double dz = corner.getZ() + 0.5 - feetPos.z;
			if (dx * dx + dz * dz < 1.3 && Blocks.isFree(corner) && !body.intersects(new AABB(corner))) {
				corners[n++] = corner;
			}
		}
		Placement.Spot best = null;
		for (int i = 0; i < n; i++) {
			Placement.Spot corner = Placement.find(eye, corners[i], back, Placement.REACH);
			if (corner != null && (best == null
				|| Math.abs(Mth.wrapDegrees(corner.yaw() - back)) < Math.abs(Mth.wrapDegrees(best.yaw() - back)))) {
				best = corner;
			}
		}
		return best;
	}

	/** Expand: der erste fehlende Block in Laufrichtung, auch wenn man seine Seite nicht sehen kann. */
	private Placement.Spot planAhead(LocalPlayer player) {
		Vec3 dir = Rotations.direction(Rotations.moveYaw(), 0);
		BlockPos last = null;
		for (double d = 0; d <= expand.getInt(); d += 0.25) {
			BlockPos cell = BlockPos.containing(player.getX() + dir.x * d, cellY, player.getZ() + dir.z * d);
			if (cell.equals(last) || !Blocks.isFree(cell) || player.getBoundingBox().intersects(new AABB(cell))) {
				continue;
			}
			// Bei schrägem Weg zuerst die verbindende Ecke
			Placement.Spot spot = Placement.findHidden(player.getEyePosition(), cell, Placement.REACH);
			if (spot == null && last != null) {
				BlockPos corner = new BlockPos(cell.getX(), cellY, last.getZ());
				spot = Blocks.isFree(corner) ? Placement.findHidden(player.getEyePosition(), corner, Placement.REACH) : null;
			}
			if (spot != null) {
				return spot;
			}
			last = cell;
		}
		return null;
	}

	private void selectSlot(int slot) {
		Inventory inv = mc.player.getInventory();
		if (spoof.isOn()) {
			Placement.spoofSlot(slot);
			return;
		}
		Placement.spoofSlot(-1);
		if (slot != inv.getSelectedSlot()) {
			if (oldSlot < 0) {
				oldSlot = inv.getSelectedSlot();
			}
			inv.setSelectedSlot(slot);
		}
	}

	// ------------------------------------------------------------------ Setzen

	@Override
	public void onInteract() {
		if (wait > 0) {
			wait--;
			return;
		}
		if (!building || !canBuild()) {
			return;
		}
		int slot = Placement.findSlot(Blocks::isBuildingBlock);
		BlockHitResult hit = slot < 0 ? null : target();
		if (hit == null || !Placement.click(slot, hit)) {
			return;
		}
		sincePlace = 0;
		wait = delay.getInt();
		LocalPlayer player = mc.player;
		double above = player.getY() - (Placement.cellOf(hit).getY() + 1);
		if (isTowering() && tower.is("Schnell") && Math.abs(above) < 0.3) {
			player.setDeltaMovement(0, 0.42, 0);
		}
	}

	/** Worauf das Fadenkreuz gerade zeigt, wenn dort ein Block hingehört, sonst null. */
	private BlockHitResult target() {
		if (hidden && plan != null) {
			return Blocks.isFree(plan.cell()) && Rotations.angleTo(plan.yaw(), plan.pitch()) < 8f ? plan.hit() : null;
		}
		HitResult look = mode.is("Legit") ? mc.hitResult : Placement.look(Placement.REACH);
		if (!(look instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK
			|| !Blocks.isSupport(hit.getBlockPos())) {
			return null;
		}
		BlockPos cell = Placement.cellOf(hit);
		if (!Blocks.isFree(cell) || mc.player.getBoundingBox().deflate(1.0E-4).intersects(new AABB(cell))) {
			return null;
		}
		if (plan != null && cell.equals(plan.cell())) {
			return hit;
		}
		// Auch ein anderer Block direkt unter dem Weg ist recht, aber nichts daneben
		List<Vec3> near = new ArrayList<>(List.of(mc.player.position()));
		Vec3 pos = mc.player.position();
		near.add(pos.add(pos.x - mc.player.xo, 0, pos.z - mc.player.zo));
		AABB area = new AABB(cell).inflate(0.15, 0, 0.15);
		for (Vec3 p : near) {
			if (cell.getY() == cellY && area.contains(p.x, cellY + 0.5, p.z)) {
				return hit;
			}
		}
		return null;
	}

	// ------------------------------------------------------------------ Block-Zähler

	@Override
	public void onRender2D(GuiGraphicsExtractor g, float partialTicks) {
		if (!counter.isOn() || !inGame() || mc.options.hideGui) {
			return;
		}
		Inventory inv = mc.player.getInventory();
		int count = 0;
		for (int slot = 0; slot < 9; slot++) {
			ItemStack stack = inv.getItem(slot);
			if (Blocks.isBuildingBlock(stack)) {
				count += stack.getCount();
			}
		}
		Font font = mc.font;
		int slot = Placement.findSlot(Blocks::isBuildingBlock);
		String text = slot < 0 ? "Keine Blöcke" : Integer.toString(count);
		int w = font.width(text) + (slot < 0 ? 10 : 26);
		int x = g.guiWidth() / 2 - w / 2;
		int y = g.guiHeight() / 2 + 12;
		Draw.box(g, x, y, w, 18);
		int color = count > 32 ? Theme.TEXT : count > 8 ? 0xFFFFD54F : 0xFFFF5252;
		if (slot >= 0) {
			g.item(inv.getItem(slot), x + 3, y + 1);
		}
		g.text(font, text, x + (slot < 0 ? 5 : 21), y + 5, color, true);
	}
}
