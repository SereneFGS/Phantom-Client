package dev.phantom.client.modules.combat;

import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.world.entity.LivingEntity;

/**
 * Wie KillAura, nur bleibt deine Kamera, wo sie ist.
 *
 * Statt den Spieler zu drehen, wird vor dem Schlag nur ein Dreh-Paket (Rot) an den Server geschickt. Der Server
 * denkt, du schaust zum Ziel. Im nächsten Tick schickt Minecraft von selbst wieder deine echte Blickrichtung,
 * weil es die geschickte Drehung nicht kennt.
 *
 * Alles andere (Ziele suchen, Cooldown, Einstellungen) erbt SilentAura von KillAura.
 */
public class SilentAura extends KillAura {
	public SilentAura() {
		super("SilentAura", "Wie KillAura, aber deine Kamera dreht sich nicht mit.");
	}

	@Override
	protected void rotateTowards(LocalPlayer player, LivingEntity target) {
		float[] rot = rotationsTo(player, target);
		player.connection.send(new ServerboundMovePlayerPacket.Rot(rot[0], rot[1], player.onGround(),
			player.horizontalCollision));
	}
}
