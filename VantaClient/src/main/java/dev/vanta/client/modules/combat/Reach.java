package dev.vanta.client.modules.combat;

import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.InterpolationHandler;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;

import dev.vanta.client.module.Category;
import dev.vanta.client.module.Module;
import dev.vanta.client.setting.NumberSetting;

/**
 * Vergrößert deine Reichweite.
 *
 * Minecraft fragt für das Fadenkreuz {@code Player.entityInteractionRange()} (Schläge, normal 3 Blöcke) und
 * {@code Player.blockInteractionRange()} (Abbauen/Bauen, normal 4,5 Blöcke) ab. {@code PlayerMixin} hängt sich an
 * beide Methoden und addiert die Werte von hier, aber nur für deinen eigenen Spieler.
 *
 * Der Server prüft selbst noch einmal und lässt nur {@link #ENTITY_TOLERANCE} und {@link #BLOCK_TOLERANCE} Blöcke mehr
 * zu als normal, viele Server mit eigenen Regeln deutlich weniger. Schläge, die sicher abgelehnt würden, macht
 * {@link #isTooFar} gar nicht erst, sonst wäre der Angriffs-Cooldown umsonst verbraucht.
 */
public class Reach extends Module {
	private static final double ENTITY_TOLERANCE = 3;
	private static final double BLOCK_TOLERANCE = 1;

	public final NumberSetting entityExtra = add(new NumberSetting("Wesen",
		"Zusätzliche Reichweite für Schläge (normal 3 Blöcke). Mehr als 3 zusätzlich lehnt jeder Server ab, viele schon deutlich weniger.",
		0.5, 0, ENTITY_TOLERANCE, 0.1).suffix(" Bl."));
	public final NumberSetting blockExtra = add(new NumberSetting("Blöcke",
		"Zusätzliche Reichweite zum Abbauen und Bauen (normal 4,5 Blöcke). Mehr als 1 zusätzlich lehnt der Server ab.",
		0, 0, BLOCK_TOLERANCE, 0.1).suffix(" Bl."));

	public Reach() {
		super("Reach", "Vergrößert deine Reichweite für Schläge und Blöcke, so weit der Server es zulässt. Gilt nicht für Speere.",
			Category.COMBAT);
	}

	/** Für den Mausklick: Zeigt das Fadenkreuz auf ein Wesen, das der Server nicht treffen lässt? */
	public boolean blocksClick() {
		return isEnabled() && mc.hitResult instanceof EntityHitResult hit && isTooFar(hit.getEntity());
	}

	/**
	 * Würde der Server einen Schlag auf dieses Wesen sicher ablehnen? Er misst vom Auge zur echten Hitbox. Auf dem
	 * Bildschirm hängt ein laufendes Wesen etwas hinterher, deshalb zählt die letzte Position vom Server.
	 */
	public boolean isTooFar(Entity target) {
		LocalPlayer player = mc.player;
		if (!isEnabled() || player == null || player.getMainHandItem().has(DataComponents.ATTACK_RANGE)) {
			return false;
		}
		AABB box = target.getBoundingBox();
		InterpolationHandler movement = target.getInterpolation();
		if (movement != null && movement.hasActiveInterpolation()) {
			box = box.move(movement.position().subtract(target.position()));
		}
		double limit = player.getAttributeValue(Attributes.ENTITY_INTERACTION_RANGE) + ENTITY_TOLERANCE;
		return box.distanceToSqr(player.getEyePosition()) >= limit * limit;
	}
}
