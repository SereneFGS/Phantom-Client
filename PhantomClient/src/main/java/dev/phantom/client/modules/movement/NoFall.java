package dev.phantom.client.modules.movement;

import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;

import dev.phantom.client.module.Category;
import dev.phantom.client.module.Module;
import dev.phantom.client.setting.BoolSetting;
import dev.phantom.client.setting.NumberSetting;

public class NoFall extends Module {
	public final NumberSetting minFall = add(
		new NumberSetting("Ab Fallhöhe", "Erst ab dieser Fallhöhe eingreifen.", 2.0, 0.5, 10.0, 0.5).suffix("m"));
	public final BoolSetting elytra = add(new BoolSetting("Mit Elytra", "Auch beim Gleiten mit Elytra.", false));

	/** Unter 3 Blöcken gibt es nie Fallschaden. */
	private static final double RESEND_AFTER = 1.5;
	private double sentAt;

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
			sentAt = 0;
			return;
		}
		// Der Server zählt nach jedem Paket wieder ab 0. Erst wieder senden, wenn neue Fallhöhe zusammenkommt
		if (p.fallDistance < sentAt) {
			sentAt = 0;
		}
		if (sentAt > 0 && p.fallDistance - sentAt < RESEND_AFTER) {
			return;
		}
		sentAt = p.fallDistance;
		p.connection.send(new ServerboundMovePlayerPacket.StatusOnly(true, p.horizontalCollision));
	}
}
