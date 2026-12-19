package dev.tryhide.client.modules.combat;

import java.util.regex.Pattern;

import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;

import dev.tryhide.client.module.Category;
import dev.tryhide.client.module.Module;
import dev.tryhide.client.module.Modules;
import dev.tryhide.client.setting.BoolSetting;

/**
 * Lässt KillAura, SilentAura, AimAssist, TriggerBot und HitBoxes NPCs und Bots ignorieren, z. B. Händler oder
 * Spielauswahl-Figuren in einer Lobby.
 *
 * Woran man sie erkennt:
 * - Echte Spieler stehen in der Tab-Liste, NPCs meistens nicht.
 * - Minecraft-Namen bestehen aus 3–16 Buchstaben, Ziffern oder Unterstrichen. NPCs haben oft Leerzeichen oder Farben.
 * - Optional: unsichtbare "Spieler" ohne Rüstung.
 *
 * Die Kampf-Module rufen dafür {@link #isBot(Player)} auf.
 */
public class AntiBot extends Module {
	private static final Pattern VALID_NAME = Pattern.compile("[A-Za-z0-9_]{3,16}");

	public final BoolSetting tabList = add(new BoolSetting("Tab-Liste",
		"Spieler ignorieren, die nicht in der Tab-Liste stehen.", true));
	public final BoolSetting names = add(new BoolSetting("Ungültige Namen",
		"Spieler mit Namen ignorieren, die es in Minecraft nicht geben kann.", true));
	public final BoolSetting invisible = add(new BoolSetting("Unsichtbar ohne Rüstung",
		"Unsichtbare Spieler ohne Rüstung ignorieren.", false));

	public AntiBot() {
		super("AntiBot", "Lässt Kampf-Module NPCs und Bots ignorieren.", Category.COMBAT);
	}

	/** Ist dieser Spieler wahrscheinlich ein NPC oder Bot? Bei ausgeschaltetem Modul immer false. */
	public static boolean isBot(Player player) {
		AntiBot module = Modules.ANTI_BOT;
		if (module == null || !module.isEnabled() || player == mc.player) {
			return false;
		}
		if (module.tabList.isOn() && mc.getConnection() != null
			&& mc.getConnection().getPlayerInfo(player.getUUID()) == null) {
			return true;
		}
		if (module.names.isOn() && !VALID_NAME.matcher(player.getName().getString()).matches()) {
			return true;
		}
		return module.invisible.isOn() && player.isInvisible() && hasNoArmor(player);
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
