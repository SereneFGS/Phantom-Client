package dev.phantom.client.modules.movement;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import dev.phantom.client.module.Category;
import dev.phantom.client.module.Module;
import dev.phantom.client.setting.ModeSetting;
import dev.phantom.client.setting.NumberSetting;
import dev.phantom.client.util.Chat;

/** Rettet dich, wenn unter dir nur noch Void ist. */
public class AntiVoid extends Module {
	public final ModeSetting mode = add(new ModeSetting("Modus",
		"Zurück: an die letzte sichere Stelle setzen. Hochspringen: wieder nach oben schleudern.", "Zurück", "Zurück",
		"Hochspringen"));
	public final NumberSetting fall = add(new NumberSetting("Nach Fall", "Erst eingreifen, wenn du so tief gefallen bist.", 4, 2, 20, 1)
		.suffix("m"));

	private Vec3 lastSafe;
	private int cooldown;
	private ClientLevel world;

	public AntiVoid() {
		super("AntiVoid", "Rettet dich, bevor du ins Void fällst (z. B. im End).", Category.MOVEMENT);
	}

	@Override
	protected void onEnable() {
		lastSafe = null;
	}

	/** Gibt es unter dem Spieler bis ganz nach unten noch einen festen Block? */
	private boolean voidBelow(LocalPlayer p) {
		int minY = mc.level.getMinY();
		int startY = (int) Math.floor(p.getY());
		var box = p.getBoundingBox();
		int[][] corners = {{(int) Math.floor(box.minX), (int) Math.floor(box.minZ)},
			{(int) Math.floor(box.maxX), (int) Math.floor(box.minZ)},
			{(int) Math.floor(box.minX), (int) Math.floor(box.maxZ)},
			{(int) Math.floor(box.maxX), (int) Math.floor(box.maxZ)}};
		for (int[] c : corners) {
			for (int y = startY; y >= minY; y--) {
				BlockPos pos = new BlockPos(c[0], y, c[1]);
				BlockState state = mc.level.getBlockState(pos);
				if (!state.getCollisionShape(mc.level, pos).isEmpty() || !state.getFluidState().isEmpty()) {
					return false;
				}
			}
		}
		return true;
	}

	@Override
	public void onTick() {
		if (!inGame()) {
			return;
		}
		LocalPlayer p = mc.player;
		if (world != mc.level) {
			world = mc.level;
			lastSafe = null; // gehört zu einer anderen Welt
		}
		if (cooldown > 0) {
			cooldown--;
		}
		if (p.onGround() && !p.isPassenger()) {
			lastSafe = p.position();
			return;
		}
		if (p.getAbilities().flying || p.isFallFlying() || p.getDeltaMovement().y >= 0 || cooldown > 0) {
			return;
		}
		if (lastSafe == null || lastSafe.y - p.getY() < fall.get() || !voidBelow(p)) {
			return;
		}
		if (mode.is("Hochspringen")) {
			Vec3 v = p.getDeltaMovement();
			p.setDeltaMovement(new Vec3(v.x, 1.2, v.z));
		} else {
			p.setPos(lastSafe.x, lastSafe.y, lastSafe.z);
			p.setDeltaMovement(Vec3.ZERO);
		}
		p.fallDistance = 0;
		cooldown = 10;
		Chat.info("AntiVoid hat dich gerettet.");
	}
}
