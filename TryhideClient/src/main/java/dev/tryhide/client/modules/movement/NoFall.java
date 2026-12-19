package dev.tryhide.client.modules.movement;

import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;

import dev.tryhide.client.module.Category;
import dev.tryhide.client.module.Module;
import dev.tryhide.client.setting.BoolSetting;
import dev.tryhide.client.setting.NumberSetting;

public class NoFall extends Module {
	public final NumberSetting minFall = add(
		new NumberSetting("Ab Fallhöhe", "Erst ab dieser Fallhöhe eingreifen.", 2.0, 0.5, 10.0, 0.5).suffix("m"));
	public final BoolSetting elytra = add(new BoolSetting("Mit Elytra", "Auch beim Gleiten mit Elytra.", false));

	public NoFall() {
		super("NoFall", "Kein Fallschaden.", Category.MOVEMENT);
	}

	@Override
	public void onTick() {
		if (!inGame()) {
			return;
		}
		LocalPlayer p = mc.player;
		if (p.getAbilities().invulnerable) {
			return;
		}
		if (p.isFallFlying() && !elytra.isOn()) {
			return;
		}
		if (p.fallDistance <= minFall.get()) {
			return;
		}
		p.connection.send(new ServerboundMovePlayerPacket.StatusOnly(true, p.horizontalCollision));
	}
}
