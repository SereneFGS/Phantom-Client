package dev.phantom.client.modules.combat;

import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundEntityPositionSyncPacket;
import net.minecraft.network.protocol.game.ClientboundMoveEntityPacket;
import net.minecraft.network.protocol.game.ClientboundTeleportEntityPacket;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;

import dev.phantom.client.module.Category;
import dev.phantom.client.module.Module;
import dev.phantom.client.setting.BoolSetting;
import dev.phantom.client.setting.NumberSetting;

/**
 * Zeigt Gegner ein paar Millisekunden "in der Vergangenheit", damit du sie dort noch treffen kannst.
 *
 * Bewegungs-Pakete anderer Wesen (Move/Teleport/PositionSync) werden beim Empfang zurückgehalten ({@code ConnectionMixin}) und
 * erst nach der eingestellten Zeit angewendet. Solange steht der Gegner bei dir noch an seiner alten Position,
 * und deine Schläge zielen dorthin.
 *
 * Wichtig für die Reihenfolge: Sobald etwas in der Warteschlange liegt, kommen auch alle neuen Pakete hinten an,
 * sonst würde eine alte Position eine neuere überschreiben. Nach dem Kampf werden sie sofort der Reihe nach
 * abgespielt.
 */
public class BackTrack extends Module {
	private static final long COMBAT_MILLIS = 3000;

	public final NumberSetting delay = add(new NumberSetting("Verzögerung",
		"Um so viele Millisekunden siehst du Gegner in der Vergangenheit.", 150, 50, 500, 10).suffix(" ms"));
	public final BoolSetting onlyCombat = add(new BoolSetting("Nur im Kampf",
		"Nur in den 3 Sekunden nach einem Schlag auf einen Spieler verzögern.", true));

	private record Delayed(Packet<?> packet, long releaseAt) {
	}

	private final Queue<Delayed> queue = new ConcurrentLinkedQueue<>();
	private volatile long combatUntil;
	/** Dein Boot oder Pferd. Das darf nie verzögert werden. */
	private volatile int ownVehicle = -1;
	private ClientLevel lastLevel;

	public BackTrack() {
		super("BackTrack", "Zeigt Gegner kurz in der Vergangenheit, damit du sie dort triffst.", Category.COMBAT);
	}

	@Override
	public String getSuffix() {
		return delay.getDisplay();
	}

	@Override
	protected void onDisable() {
		flush(true);
	}

	/** Vom Mixin, im Netzwerk-Thread: true = Paket wird zurückgehalten. */
	public boolean intercept(Packet<?> packet) {
		if (!isEnabled() || !isMovement(packet)) {
			return false;
		}
		long now = System.currentTimeMillis();
		boolean fighting = !onlyCombat.isOn() || now < combatUntil;
		if (!fighting && queue.isEmpty()) {
			return false;
		}
		queue.add(new Delayed(packet, fighting ? now + delay.getInt() : now));
		return true;
	}

	private boolean isMovement(Packet<?> packet) {
		return switch (packet) {
			case ClientboundMoveEntityPacket move -> true;
			case ClientboundTeleportEntityPacket teleport -> teleport.id() != ownVehicle;
			case ClientboundEntityPositionSyncPacket sync -> sync.id() != ownVehicle;
			default -> false;
		};
	}

	/** Vom Mixin nach jedem Schlag. */
	public void onAttack(Entity target) {
		if (target instanceof Player) {
			combatUntil = System.currentTimeMillis() + COMBAT_MILLIS;
		}
	}

	@Override
	public void onTick() {
		if (mc.level != lastLevel) {
			// Welt gewechselt: alte Pakete gehören zu Wesen, die es nicht mehr gibt.
			queue.clear();
			lastLevel = mc.level;
		}
		ownVehicle = inGame() && mc.player.getVehicle() != null ? mc.player.getVehicle().getId() : -1;
		flush(false);
	}

	private void flush(boolean all) {
		ClientPacketListener listener = mc.getConnection();
		if (listener == null) {
			queue.clear();
			return;
		}
		long now = System.currentTimeMillis();
		Delayed next;
		while ((next = queue.peek()) != null && (all || next.releaseAt() <= now)) {
			queue.poll();
			try {
				apply(next.packet(), listener);
			} catch (RuntimeException e) {
				// Wesen gibt es nicht mehr o. Ä.: Paket einfach verwerfen.
			}
		}
	}

	/** Spielt ein zurückgehaltenes Paket ab, genau wie Minecraft es beim Empfang getan hätte. */
	@SuppressWarnings("unchecked")
	private static void apply(Packet<?> packet, ClientGamePacketListener listener) {
		((Packet<ClientGamePacketListener>) packet).handle(listener);
	}
}
