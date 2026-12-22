package dev.vanta.client.modules.ghost;

import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.atomic.AtomicLong;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundDamageEventPacket;
import net.minecraft.network.protocol.game.ClientboundExplodePacket;
import net.minecraft.network.protocol.game.ClientboundLoginPacket;
import net.minecraft.network.protocol.game.ClientboundPlayerCombatKillPacket;
import net.minecraft.network.protocol.game.ClientboundPlayerPositionPacket;
import net.minecraft.network.protocol.game.ClientboundRespawnPacket;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.network.protocol.game.ClientboundStartConfigurationPacket;
import net.minecraft.world.entity.player.Player;

import dev.vanta.client.module.Category;
import dev.vanta.client.module.Module;
import dev.vanta.client.modules.combat.AntiBot;
import dev.vanta.client.setting.BoolSetting;
import dev.vanta.client.setting.NumberSetting;

/**
 * Hält Rückstoß für den eigenen Spieler kurz zurück und wendet ihn dann verspätet an.
 *
 * Der {@code ConnectionMixin} fragt im Netzwerk-Thread {@link #intercept}. Rückstoß-Pakete (Bewegung des eigenen
 * Spielers, Explosionen mit Rückstoß) kommen in eine Warteschlange und werden im Spiel-Thread über den normalen Handler
 * abgespielt. Velocity greift dort wie immer: Der Rückstoß kommt erst später und dann so schwach, wie Velocity es will.
 *
 * Sofort abgespielt wird alles bei einem neuen Treffer, einem Teleport, dem Tod und beim Ausschalten. Solche Pakete
 * stellen sich dann hinten an, damit die Reihenfolge stimmt. Bei einem Weltwechsel wird der alte Rückstoß verworfen,
 * denn den Spieler, zu dem er gehört, gibt es dann nicht mehr.
 */
public class KnockbackDelay extends Module {
	public final NumberSetting delay = add(new NumberSetting("Verzögerung",
		"So lange wird der Rückstoß zurückgehalten.", 200, 50, 500, 10).suffix(" ms"));
	public final NumberSetting random = add(new NumberSetting("Zufall",
		"Bis zu so viel kommt jedes Mal zufällig dazu.", 60, 0, 200, 10).suffix(" ms"));
	public final NumberSetting chance = add(new NumberSetting("Chance",
		"So oft wird ein Rückstoß verzögert.", 100, 0, 100, 5).suffix("%"));
	public final BoolSetting onlyCombat = add(new BoolSetting("Nur im Kampf",
		"Nur verzögern, wenn ein Gegner in der Nähe ist.", true));
	public final NumberSetting combatRange = add(new NumberSetting("Kampf-Reichweite",
		"So nah muss ein Gegner sein.", 6, 3, 12, 0.5).suffix("m")).visibleWhen(onlyCombat::isOn);
	public final BoolSetting onlyGround = add(new BoolSetting("Nur auf dem Boden",
		"Nur verzögern, wenn du auf dem Boden stehst.", false));

	private record Held(Packet<?> packet, long releaseAt, long seq) {
	}

	private final Queue<Held> queue = new ConcurrentLinkedQueue<>();
	private final AtomicLong sequence = new AtomicLong();
	/** Alles bis zu dieser Nummer sofort abspielen. */
	private volatile long releaseUpTo = -1;
	/** Für den Netzwerk-Thread, im Spiel-Thread jeden Tick neu gesetzt. */
	private volatile int ownId = Integer.MIN_VALUE;
	private volatile boolean allowed;
	private ClientLevel lastLevel;

	public KnockbackDelay() {
		super("Knockback Delay", "Rückstoß kommt bei dir ein paar Millisekunden später an.", Category.GHOST);
	}

	@Override
	protected void onDisable() {
		allowed = false;
		ownId = Integer.MIN_VALUE;
		// Ausschalten kann auch aus einem anderen Thread kommen, abgespielt wird nur im Spiel-Thread.
		mc.execute(() -> flush(true));
	}

	/** Vom Mixin, im Netzwerk-Thread: true = Paket wird zurückgehalten. */
	public boolean intercept(Packet<?> packet) {
		if (!isEnabled()) {
			return false;
		}
		int id = ownId;
		boolean knockback = switch (packet) {
			case ClientboundSetEntityMotionPacket motion -> motion.id() == id;
			case ClientboundExplodePacket explode -> id != Integer.MIN_VALUE && explode.playerKnockback().isPresent();
			default -> false;
		};
		if (!knockback) {
			if (queue.isEmpty()) {
				return false;
			}
			if (isWorldChange(packet)) {
				queue.clear();
				return false;
			}
			if (releasesQueue(packet, id)) {
				releaseUpTo = hold(packet, 0);
				mc.execute(() -> flush(false));
				return true;
			}
			return false;
		}
		if (!queue.isEmpty()) {
			// Neuer Treffer: der alte Rückstoß kommt sofort, der neue wartet.
			releaseUpTo = sequence.get() - 1;
			mc.execute(() -> flush(false));
		}
		if (!allowed || ThreadLocalRandom.current().nextDouble(100) >= chance.get()) {
			if (queue.isEmpty()) {
				return false;
			}
			releaseUpTo = hold(packet, 0); // nicht verzögern, aber hinter den alten bleiben
			return true;
		}
		int extra = random.getInt();
		long wait = delay.getInt() + (extra > 0 ? ThreadLocalRandom.current().nextLong(extra + 1) : 0);
		hold(packet, System.currentTimeMillis() + wait);
		return true;
	}

	private long hold(Packet<?> packet, long releaseAt) {
		long seq = sequence.getAndIncrement();
		queue.add(new Held(packet, releaseAt, seq));
		return seq;
	}

	private static boolean isWorldChange(Packet<?> packet) {
		return packet instanceof ClientboundRespawnPacket || packet instanceof ClientboundLoginPacket
			|| packet instanceof ClientboundStartConfigurationPacket;
	}

	/** Pakete, vor denen der zurückgehaltene Rückstoß ankommen muss. */
	private static boolean releasesQueue(Packet<?> packet, int ownId) {
		return switch (packet) {
			case ClientboundDamageEventPacket damage -> damage.entityId() == ownId;
			case ClientboundPlayerPositionPacket teleport -> true;
			case ClientboundPlayerCombatKillPacket death -> death.playerId() == ownId;
			default -> false;
		};
	}

	@Override
	public void onTick() {
		boolean everything = false;
		if (mc.level != lastLevel) {
			lastLevel = mc.level;
			everything = true;
		}
		if (!inGame()) {
			allowed = false;
			ownId = Integer.MIN_VALUE;
			flush(true);
			return;
		}
		ownId = mc.player.getId();
		allowed = mc.player.isAlive() && (!onlyGround.isOn() || mc.player.onGround())
			&& (!onlyCombat.isOn() || enemyNear());
		flush(everything || !mc.player.isAlive());
	}

	private boolean enemyNear() {
		double max = combatRange.get() * combatRange.get();
		for (Player other : mc.level.players()) {
			if (other != mc.player && other.isAlive() && !other.isSpectator() && !AntiBot.isBot(other)
				&& other.distanceToSqr(mc.player) <= max) {
				return true;
			}
		}
		return false;
	}

	/** Im Spiel-Thread: fällige Pakete der Reihe nach über den normalen Handler abspielen. */
	private void flush(boolean all) {
		ClientPacketListener listener = mc.getConnection();
		if (listener == null) {
			queue.clear();
			return;
		}
		long now = System.currentTimeMillis();
		Held next;
		while ((next = queue.peek()) != null && (all || next.seq() <= releaseUpTo || next.releaseAt() <= now)) {
			queue.poll();
			try {
				apply(next.packet(), listener);
			} catch (RuntimeException e) {
				// Wesen oder Welt gibt es nicht mehr: Paket verwerfen.
			}
		}
	}

	@SuppressWarnings("unchecked")
	private static void apply(Packet<?> packet, ClientGamePacketListener listener) {
		((Packet<ClientGamePacketListener>) packet).handle(listener);
	}
}
