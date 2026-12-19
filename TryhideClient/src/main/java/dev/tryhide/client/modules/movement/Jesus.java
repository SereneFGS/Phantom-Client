package dev.tryhide.client.modules.movement;

import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.phys.Vec3;

import dev.tryhide.client.module.Category;
import dev.tryhide.client.module.Module;
import dev.tryhide.client.setting.BoolSetting;

public class Jesus extends Module {
	public final BoolSetting lava = add(new BoolSetting("Lava", "Auch auf Lava laufen.", true));

	public Jesus() {
		super("Jesus", "Auf Wasser laufen. Schleichen = untertauchen.", Category.MOVEMENT);
	}

	/** Flüssigkeiten fest machen, solange du nicht schleichst oder schon drin bist. */
	public boolean shouldBeSolid(boolean isLava) {
		if (!isEnabled() || mc.player == null) {
			return false;
		}
		if (isLava && !lava.isOn()) {
			return false;
		}
		LocalPlayer p = mc.player;
		return p.fallDistance <= 3 && !mc.options.keyShift.isDown() && !p.isInWater() && !p.isInLava();
	}

	@Override
	public void onTick() {
		if (!inGame() || mc.options.keyShift.isDown()) {
			return;
		}
		LocalPlayer p = mc.player;
		// Wer schon im Wasser ist, wird an die Oberfläche gedrückt.
		if (p.isInWater() || (lava.isOn() && p.isInLava())) {
			Vec3 v = p.getDeltaMovement();
			p.setDeltaMovement(v.x, 0.11, v.z);
		}
	}
}
