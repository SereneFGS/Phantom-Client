package dev.phantom.client.modules.movement;

import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;

import dev.phantom.client.module.Category;
import dev.phantom.client.module.Module;
import dev.phantom.client.module.Modules;
import dev.phantom.client.setting.BoolSetting;
import dev.phantom.client.setting.NumberSetting;
import dev.phantom.client.util.Smash;

public class NoFall extends Module {
	public final NumberSetting minFall = add(
		new NumberSetting("Ab Fallhöhe", "Erst ab dieser Fallhöhe eingreifen.", 2.0, 0.5, 10.0, 0.5).suffix("m"));
	public final BoolSetting elytra = add(new BoolSetting("Mit Elytra", "Auch beim Gleiten mit Elytra.", false));
	public final BoolSetting offWithMace = add(new BoolSetting("Bei Mace deaktivieren",
		"Hältst du einen Mace, bleibt die Fallhöhe erhalten. Ohne sie gibt es keinen Smash-Schaden, dafür aber Fallschaden, "
			+ "wenn du nicht triffst.", true));

	/** Unter 3 Blöcken gibt es nie Fallschaden. */
	private static final double RESEND_AFTER = 1.5;
	private double sentAt;

	public NoFall() {
		super("NoFall", "Kein Fallschaden.", Category.MOVEMENT);
	}

	/** Verzichtet NoFall gerade zugunsten des Mace? */
	public boolean sparesMace() {
		return isEnabled() && offWithMace.isOn();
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
		if (offWithMace.isOn() && (Smash.isHolding(p) || Modules.MACE.isPlanned())) {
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
