package dev.phantom.client.modules.movement;

import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.world.phys.AABB;

import dev.phantom.client.module.Category;
import dev.phantom.client.module.Module;
import dev.phantom.client.render.Render3D;
import dev.phantom.client.setting.BoolSetting;
import dev.phantom.client.setting.NumberSetting;

/**
 * Hält deine Bewegungs-Pakete zurück: Für den Server stehst du still, bis du Blink ausschaltest. Dann werden alle
 * Pakete auf einmal geschickt und du "springst" an deine neue Position.
 *
 * Alles, was Minecraft an den Server schickt, läuft durch {@code send()}. Der Mixin
 * {@code ClientCommonPacketListenerImplMixin} fragt dort {@link #intercept} und hält Bewegungs-Pakete fest.
 * Beim Ausschalten werden sie in der richtigen Reihenfolge nachgeschickt.
 */
public class Blink extends Module {
	public final NumberSetting autoSend = add(new NumberSetting("Auto-Senden",
		"Nach so vielen Sekunden automatisch alles senden und neu starten (0 = nie).", 0, 0, 10, 1).suffix(" s"));
	public final BoolSetting showStart = add(new BoolSetting("Startpunkt",
		"Box an der Stelle zeigen, an der dich der Server gerade sieht.", true));

	private final Queue<Packet<?>> queue = new ConcurrentLinkedQueue<>();
	private volatile boolean releasing;
	private AABB startBox;
	private long startMillis;
	private ClientLevel world;

	public Blink() {
		super("Blink", "Für den Server stehst du still, bis du Blink ausschaltest.", Category.MOVEMENT);
	}

	@Override
	public boolean savesState() {
		return false; // nach einem Neustart nie mit festgehaltenen Paketen beginnen
	}

	@Override
	public String getSuffix() {
		return Integer.toString(queue.size());
	}

	@Override
	protected void onEnable() {
		queue.clear();
		world = mc.level;
		startBox = inGame() ? mc.player.getBoundingBox() : null;
		startMillis = System.currentTimeMillis();
	}

	@Override
	protected void onDisable() {
		flush();
		startBox = null;
	}

	/** Vom Mixin: true = Paket wird zurückgehalten. */
	public boolean intercept(Packet<?> packet) {
		if (!isEnabled() || releasing || !(packet instanceof ServerboundMovePlayerPacket)) {
			return false;
		}
		queue.add(packet);
		return true;
	}

	@Override
	public void onTick() {
		if (!inGame() || world != mc.level) {
			// Alte Positionen gehören nicht in die neue Welt
			queue.clear();
			world = mc.level;
			startBox = inGame() ? mc.player.getBoundingBox() : null;
			startMillis = System.currentTimeMillis();
			return;
		}
		if (autoSend.getInt() > 0 && System.currentTimeMillis() - startMillis >= autoSend.getInt() * 1000L) {
			flush();
			startBox = mc.player.getBoundingBox();
			startMillis = System.currentTimeMillis();
		}
	}

	@Override
	public void onRender3D(Render3D render) {
		if (showStart.isOn() && startBox != null && inGame()) {
			render.outlineBox(startBox, 0xFF7C4DFF, 2f, true);
		}
	}

	private void flush() {
		ClientPacketListener connection = mc.getConnection();
		if (connection == null) {
			queue.clear();
			return;
		}
		releasing = true;
		try {
			Packet<?> packet;
			while ((packet = queue.poll()) != null) {
				connection.send(packet);
			}
		} finally {
			releasing = false;
		}
	}
}
