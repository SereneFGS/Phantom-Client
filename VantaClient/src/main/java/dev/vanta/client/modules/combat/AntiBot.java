package dev.vanta.client.modules.combat;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;

import dev.vanta.client.module.Category;
import dev.vanta.client.module.Module;
import dev.vanta.client.module.Modules;
import dev.vanta.client.setting.BoolSetting;
import dev.vanta.client.setting.ColorSetting;
import dev.vanta.client.setting.ModeSetting;

/**
 * Erkennt NPCs und Anti-Cheat-Bots. KillAura, SilentAura, AimAssist, TriggerBot, HitBoxes, ESP, Tracers und NameTags
 * ignorieren sie dann, siehe {@link #isBot(Player)}.
 *
 * Basic nimmt nur die sicheren Prüfungen (Tab-Liste, Namen, Präfixe), Advanced alle eingeschalteten. Die Prüfungen,
 * die Verlauf brauchen (bewegt sich nie, unsichtbar neben dir aufgetaucht), rechnet {@link #onTick} einmal pro Tick;
 * {@code isBot} selbst ist billig, weil es pro Bild für jedes Wesen gefragt wird.
 */
public class AntiBot extends Module {
	private static final Pattern VALID_NAME = Pattern.compile("[A-Za-z0-9_]{3,16}");
	private static final Pattern NPC_PREFIX = Pattern.compile("(?i)^\\s*[\\[(]\\s*(npc|bot)\\s*[\\])].*");
	/** Ab so vielen Ticks ohne Bewegung gilt ein Spieler als Bot (20 = 1 Sekunde). */
	private static final int STILL_TICKS = 20 * 20;
	/** So nah muss ein unsichtbarer Spieler beim ersten Sehen sein. */
	private static final double SPAWN_NEAR_SQ = 4 * 4;

	public final ModeSetting mode = add(new ModeSetting("Modus",
		"Basic: nur sichere Prüfungen (Tab-Liste, Namen, Präfixe). Advanced: alle eingeschalteten Prüfungen.", "Basic",
		"Basic", "Advanced"));
	public final BoolSetting tabList = add(new BoolSetting("Tab-Liste",
		"Spieler ignorieren, die nicht in der Tab-Liste stehen.", true));
	public final BoolSetting names = add(new BoolSetting("Ungültige Namen",
		"Spieler mit Namen ignorieren, die es in Minecraft nicht geben kann.", true));
	public final BoolSetting prefix = add(new BoolSetting("Farbcodes und Präfixe",
		"Namen mit Farbcodes oder Präfixen wie [NPC] ignorieren.", true));
	public final BoolSetting ping = add(new BoolSetting("Kein Ping",
		"Spieler mit Ping 0 oder ohne Ping ignorieren.", true)).visibleWhen(this::advanced);
	public final BoolSetting duplicate = add(new BoolSetting("Doppelte Namen",
		"Doppelte Namen oder ungültige UUIDs ignorieren.", true)).visibleWhen(this::advanced);
	public final BoolSetting spawnInvisible = add(new BoolSetting("Unsichtbar aufgetaucht",
		"Spieler ignorieren, die unsichtbar direkt neben dir erschienen sind.", true)).visibleWhen(this::advanced);
	public final BoolSetting neverMoves = add(new BoolSetting("Bewegt sich nie",
		"Spieler ignorieren, die sich seit 20 Sekunden nicht bewegt haben.", false)).visibleWhen(this::advanced);
	public final BoolSetting invisible = add(new BoolSetting("Unsichtbar ohne Rüstung",
		"Unsichtbare Spieler ohne Rüstung ignorieren.", false)).visibleWhen(this::advanced);
	public final ModeSetting esp = add(new ModeSetting("In ESP",
		"Ausblenden: Bots erscheinen nicht in ESP. Eigene Farbe: Bots bekommen dort eine eigene Farbe.", "Ausblenden",
		"Ausblenden", "Eigene Farbe"));
	public final ColorSetting botColor = add(new ColorSetting("Bot-Farbe", "Farbe für Bots in ESP.", 0xFF9E9E9E))
		.visibleWhen(() -> esp.is("Eigene Farbe"));

	/** Was über einen Spieler beobachtet wurde. */
	private static final class Seen {
		double x;
		double y;
		double z;
		int stillTicks;
		boolean spawnedInvisible;
	}

	private final Map<Integer, Seen> seen = new HashMap<>();
	private final Set<Integer> bots = new HashSet<>();
	private final Set<Integer> present = new HashSet<>();
	private ClientLevel lastLevel;

	public AntiBot() {
		super("AntiBot", "Erkennt NPCs und Anti-Cheat-Bots, Kampf- und Render-Module ignorieren sie.", Category.COMBAT);
	}

	private boolean advanced() {
		return mode.is("Advanced");
	}

	@Override
	protected void onDisable() {
		seen.clear();
		bots.clear();
	}

	/** Ist dieser Spieler wahrscheinlich ein NPC oder Bot? Bei ausgeschaltetem Modul immer false. */
	public static boolean isBot(Player player) {
		AntiBot module = Modules.ANTI_BOT;
		if (module == null || !module.isEnabled() || player == mc.player || mc.player == null) {
			return false;
		}
		if (module.bots.contains(player.getId())) {
			return true;
		}
		// Noch nicht im Tick geprüft (gerade erst aufgetaucht): die Prüfungen ohne Verlauf sofort.
		return !module.seen.containsKey(player.getId()) && module.check(player, null);
	}

	/** Für ESP: Bots mit eigener Farbe zeigen statt ausblenden? */
	public static boolean showsInEsp() {
		AntiBot module = Modules.ANTI_BOT;
		return module != null && module.esp.is("Eigene Farbe");
	}

	public static int espColor() {
		return Modules.ANTI_BOT.botColor.getArgb() | 0xFF000000;
	}

	@Override
	public void onTick() {
		if (!inGame()) {
			seen.clear();
			bots.clear();
			return;
		}
		if (mc.level != lastLevel) {
			lastLevel = mc.level;
			seen.clear();
		}
		bots.clear();
		present.clear();
		for (Player player : mc.level.players()) {
			if (player == mc.player) {
				continue;
			}
			int id = player.getId();
			present.add(id);
			Seen info = seen.get(id);
			if (info == null) {
				info = new Seen();
				info.x = player.getX();
				info.y = player.getY();
				info.z = player.getZ();
				info.spawnedInvisible = player.isInvisible() && player.distanceToSqr(mc.player) < SPAWN_NEAR_SQ;
				seen.put(id, info);
			} else if (Math.abs(player.getX() - info.x) + Math.abs(player.getY() - info.y)
				+ Math.abs(player.getZ() - info.z) > 0.05) {
				info.x = player.getX();
				info.y = player.getY();
				info.z = player.getZ();
				info.stillTicks = 0;
				if (!player.isInvisible()) {
					info.spawnedInvisible = false; // ist sichtbar geworden und läuft herum
				}
			} else {
				info.stillTicks++;
			}
			if (check(player, info)) {
				bots.add(id);
			}
		}
		seen.keySet().retainAll(present);
	}

	/** @param info Verlauf aus {@link #onTick}, null = nur die Prüfungen ohne Verlauf */
	private boolean check(Player player, Seen info) {
		PlayerInfo entry = mc.getConnection() == null ? null : mc.getConnection().getPlayerInfo(player.getUUID());
		if (tabList.isOn() && mc.getConnection() != null && entry == null) {
			return true;
		}
		String name = player.getName().getString();
		if (names.isOn() && !VALID_NAME.matcher(name).matches()) {
			return true;
		}
		if (prefix.isOn() && hasColorOrPrefix(player, name)) {
			return true;
		}
		if (!advanced()) {
			return false;
		}
		if (ping.isOn() && (entry == null || entry.getLatency() <= 0)) {
			return true;
		}
		if (duplicate.isOn() && (isDuplicate(player, name) || !validUuid(player.getUUID()))) {
			return true;
		}
		if (info != null && spawnInvisible.isOn() && info.spawnedInvisible) {
			return true;
		}
		if (info != null && neverMoves.isOn() && info.stillTicks >= STILL_TICKS) {
			return true;
		}
		return invisible.isOn() && player.isInvisible() && hasNoArmor(player);
	}

	private static boolean hasColorOrPrefix(Player player, String name) {
		if (name.indexOf('§') >= 0 || NPC_PREFIX.matcher(name).matches()) {
			return true;
		}
		String shown = player.getDisplayName().getString().toLowerCase(Locale.ROOT);
		return shown.startsWith("[npc]") || shown.startsWith("[bot]") || shown.startsWith("npc ");
	}

	/** Ein anderer Spieler in der Welt oder der Tab-Liste hat denselben Namen, aber eine andere UUID. */
	private static boolean isDuplicate(Player player, String name) {
		if (mc.getConnection() != null) {
			PlayerInfo byName = mc.getConnection().getPlayerInfo(name);
			if (byName != null && !byName.getProfile().id().equals(player.getUUID())) {
				return true;
			}
		}
		for (Player other : mc.level.players()) {
			if (other != player && other.getName().getString().equals(name)) {
				return true;
			}
		}
		return false;
	}

	/** Echte Konten haben UUID-Version 4, Offline-Server Version 3. NPC-Plugins nehmen oft Version 2. */
	private static boolean validUuid(UUID id) {
		int version = id.version();
		return version == 4 || version == 3;
	}

	private static boolean hasNoArmor(Player player) {
		for (EquipmentSlot slot : new EquipmentSlot[] {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS,
			EquipmentSlot.FEET}) {
			if (!player.getItemBySlot(slot).isEmpty()) {
				return false;
			}
		}
		return true;
	}
}
