package dev.vanta.client.modules.combat;

import com.google.gson.JsonObject;

import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.EntityHitResult;

import dev.vanta.client.mixin.MinecraftAccessor;
import dev.vanta.client.module.Category;
import dev.vanta.client.module.Module;
import dev.vanta.client.module.Modules;
import dev.vanta.client.setting.BoolSetting;
import dev.vanta.client.setting.ModeSetting;
import dev.vanta.client.setting.NumberSetting;
import dev.vanta.client.util.ClickCounter;
import dev.vanta.client.util.ClickTimer;
import dev.vanta.client.util.Gear;
import dev.vanta.client.util.Smash;

/**
 * Klickt automatisch, solange du die Maustaste hältst.
 *
 * Wie oft geklickt wird, steht in {@link ClickTimer}. Links wird nur auf Wesen geklickt, Blöcke abbauen geht normal.
 */
public class AutoClicker extends Module {
	public final NumberSetting minCps = add(new NumberSetting("Min CPS", "Langsamste Klickrate.", 8, 1, 20, 1));
	public final NumberSetting maxCps = add(new NumberSetting("Max CPS", "Schnellste Klickrate.", 12, 1, 20, 1));
	public final BoolSetting left = add(new BoolSetting("Linksklick", "Auf Wesen schlagen, solange du links hältst.", true));
	public final BoolSetting right = add(new BoolSetting("Rechtsklick",
		"Rechtsklicks in dieser Rate, solange du rechts hältst.", false));
	public final ModeSetting weapon = add(new ModeSetting("Nur mit", "Nur schlagen, wenn du diese Waffe hältst.", "Allem",
		"Allem", "Schwert/Axt/Mace", "Schwert", "Axt", "Mace")).visibleWhen(left::isOn);
	public final BoolSetting waitCooldown = add(new BoolSetting("Cooldown abwarten",
		"Nur klicken, wenn der Schlag voll aufgeladen ist (mehr Schaden, weniger Klicks).", false));
	public final BoolSetting onlyLiving = add(new BoolSetting("Nur Lebewesen",
		"Keine Boote, Rahmen, Kristalle usw. anklicken.", true));

	private final ClickTimer leftClicks = new ClickTimer(minCps, maxCps);
	private final ClickTimer rightClicks = new ClickTimer(minCps, maxCps);

	public AutoClicker() {
		super("AutoClicker", "Klickt automatisch, solange du die Maustaste hältst.", Category.COMBAT);
	}

	/** Früher gab es nur den Schalter "Nur Schwert/Axt". */
	@Override
	public void migrate(JsonObject settings) {
		if (!settings.has(weapon.getName()) && settings.has("Nur Schwert/Axt")
			&& settings.get("Nur Schwert/Axt").getAsBoolean()) {
			weapon.set("Schwert/Axt/Mace");
		}
	}

	@Override
	public void onInteract() {
		if (!inGame() || mc.screen != null || mc.gameMode == null || mc.player.isUsingItem()) {
			leftClicks.reset();
			rightClicks.reset();
			return;
		}
		if (right.isOn() && mc.options.keyUse.isDown()) {
			// Minecraft klickt gleich selbst, sobald keine Wartezeit mehr übrig ist
			boolean click = rightClicks.tick();
			((MinecraftAccessor) mc).vanta$setRightClickDelay(click ? 0 : 2);
			if (click) {
				ClickCounter.click(1); // für die CPS-Anzeige, echte Tastendrücke zählt der MouseHandlerMixin
			}
		}
		if (left.isOn() && mc.options.keyAttack.isDown()
			&& Gear.matches(weapon.get(), mc.player.getMainHandItem())) {
			attack();
		} else {
			leftClicks.reset();
		}
	}

	private void attack() {
		if (!(mc.hitResult instanceof EntityHitResult hit)) {
			leftClicks.reset();
			return;
		}
		Entity target = hit.getEntity();
		if (onlyLiving.isOn() && !(target instanceof LivingEntity)) {
			return;
		}
		if (Modules.REACH.isTooFar(target)) {
			return;
		}
		if (waitCooldown.isOn() && !NoCooldown.isReady(mc.player)) {
			return;
		}
		if (!Smash.isReady(mc.player) && !leftClicks.tick()) {
			return;
		}
		mc.gameMode.attack(mc.player, target);
		mc.player.swing(InteractionHand.MAIN_HAND);
		ClickCounter.click(0);
	}
}
