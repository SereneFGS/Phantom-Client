package dev.phantom.client.modules.render;

import java.lang.reflect.Method;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;

import dev.phantom.client.module.Category;
import dev.phantom.client.module.Module;
import dev.phantom.client.setting.BoolSetting;
import dev.phantom.client.setting.ColorSetting;
import dev.phantom.client.setting.NumberSetting;
import dev.phantom.client.util.Targets;

/**
 * Chams: zeichnet die Körper von Wesen farbig, auch hinter Wänden.
 *
 * Der Körper wird zusätzlich zum normalen zweimal gezeichnet. Einmal noch vor allen Wesen und nur dort, wo schon ein
 * Block davor liegt (verdeckte Farbe), und einmal danach über den sichtbaren Teil. Das passiert im
 * LivingEntityRendererMixin.
 */
public class Wallhack extends Module {
	/** Farben eines Wesens, während es gezeichnet wird. Deckkraft 0 = diesen Teil nicht zeichnen. */
	public record Colors(int hidden, int visible) {
	}

	public static final RenderStateDataKey<Colors> KEY = RenderStateDataKey.create(() -> "phantomclient:chams");

	public final BoolSetting players = add(new BoolSetting("Spieler", "Andere Spieler zeigen.", true));
	public final BoolSetting monsters = add(new BoolSetting("Monster", "Feindliche Mobs zeigen.", false));
	public final BoolSetting animals = add(new BoolSetting("Tiere", "Tiere und andere friedliche Mobs zeigen.", false));
	public final ColorSetting hiddenColor = add(new ColorSetting("Farbe verdeckt", "Farbe hinter Wänden.", 0xFFFF4D6D));
	public final NumberSetting hiddenAlpha = add(
		new NumberSetting("Deckkraft verdeckt", "0 = verdeckte Teile nicht zeigen.", 200, 0, 255, 5));
	public final ColorSetting visibleColor = add(
		new ColorSetting("Farbe sichtbar", "Farbe, wenn nichts im Weg ist.", 0xFF4DD6FF));
	public final NumberSetting visibleAlpha = add(
		new NumberSetting("Deckkraft sichtbar", "0 = sichtbare Teile bleiben normal.", 110, 0, 255, 5));

	/** Der Mod EntityCulling zeichnet Wesen hinter Wänden gar nicht erst. Damit lässt er einzelne in Ruhe. */
	private static Method cullingTimeout;
	private static boolean cullingChecked;

	public Wallhack() {
		super("Wallhack", "Chams: Spieler und Mobs farbig durch Wände sehen.", Category.RENDER);
	}

	private boolean isWanted(Entity entity) {
		return entity instanceof LivingEntity living
			&& Targets.isWanted(living, players.isOn(), monsters.isOn(), animals.isOn());
	}

	/** Für den Mixin: Farben für dieses Wesen oder null. */
	public Colors colorsFor(Entity entity) {
		if (!isEnabled() || !isWanted(entity)) {
			return null;
		}
		return new Colors(hiddenAlpha.getInt() << 24 | hiddenColor.getRgb(),
			visibleAlpha.getInt() << 24 | visibleColor.getRgb());
	}

	@Override
	public void onTick() {
		if (inGame()) {
			keepRendered(mc.level.entitiesForRendering());
		}
	}

	private void keepRendered(Iterable<Entity> entities) {
		if (!cullingChecked) {
			cullingChecked = true;
			try {
				cullingTimeout = Class.forName("dev.tr7zw.entityculling.access.Cullable").getMethod("setTimeout");
			} catch (ReflectiveOperationException | LinkageError e) {
				cullingTimeout = null; // EntityCulling ist nicht installiert
			}
		}
		if (cullingTimeout == null) {
			return;
		}
		for (Entity entity : entities) {
			if (isWanted(entity)) {
				try {
					cullingTimeout.invoke(entity);
				} catch (ReflectiveOperationException | IllegalArgumentException e) {
					cullingTimeout = null;
					return;
				}
			}
		}
	}
}
