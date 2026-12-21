package dev.vanta.client.modules.utility;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffectInstance;

import dev.vanta.client.gui.ClientFont;
import dev.vanta.client.module.Category;
import dev.vanta.client.module.Module;
import dev.vanta.client.setting.BoolSetting;
import dev.vanta.client.setting.NumberSetting;
import dev.vanta.client.util.Chat;
import dev.vanta.client.gui.Draw;
import dev.vanta.client.util.Lang;

/** Warnt, kurz bevor ein Trank-Effekt abläuft und wenn er abgelaufen ist. Trinken musst du selbst. */
public class EffectWarning extends Module {
	public final BoolSetting strength = add(new BoolSetting("Stärke", "Vor dem Ende von Stärke warnen.", true));
	public final BoolSetting speed = add(new BoolSetting("Schnelligkeit", "Vor dem Ende von Schnelligkeit warnen.", true));
	public final BoolSetting fireRes = add(new BoolSetting("Feuerresistenz", "Vor dem Ende von Feuerresistenz warnen.", true));
	public final BoolSetting others = add(new BoolSetting("Andere Effekte", "Auch alle anderen Effekte melden.", false));
	public final NumberSetting lead = add(new NumberSetting("Vorwarnung", "So viele Sekunden vorher warnen (0 = aus).", 10, 0, 60, 1)
		.suffix("s"));
	public final BoolSetting onExpire = add(new BoolSetting("Beim Ablauf", "Auch melden, wenn der Effekt weg ist.", true));
	public final BoolSetting sound = add(new BoolSetting("Ton", "Warnton abspielen.", true));
	public final BoolSetting screen = add(new BoolSetting("Auf dem Bildschirm", "Meldung in der Bildschirmmitte.", true));
	public final BoolSetting chat = add(new BoolSetting("Im Chat", "Warnung auch im Chat.", false));

	private final Set<String> warned = new HashSet<>();
	private Map<String, String> lastActive = new HashMap<>();
	private String message;
	private long messageTime;
	private LocalPlayer owner;

	public EffectWarning() {
		super("Effekt-Warnung", "Warnt, kurz bevor Stärke, Speed oder Feuerresistenz abläuft.", Category.UTILITY);
	}

	@Override
	public boolean showsInArrayList() {
		return false;
	}

	@Override
	protected void onEnable() {
		warned.clear();
		lastActive = new HashMap<>();
	}

	private boolean tracked(String path) {
		return switch (path) {
			case "strength" -> strength.isOn();
			case "speed" -> speed.isOn();
			case "fire_resistance" -> fireRes.isOn();
			default -> others.isOn();
		};
	}

	private void warn(String text) {
		if (chat.isOn()) {
			Chat.info("\u00a7e" + text);
		}
		if (sound.isOn()) {
			mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_CHIME.value(), 1.4f, 1f));
		}
		message = text;
		messageTime = System.currentTimeMillis();
	}

	@Override
	public void onTick() {
		if (!inGame() || !mc.player.isAlive() || owner != mc.player) {
			// Beim Tod verschwinden alle Effekte, das ist kein Ablaufen
			owner = inGame() ? mc.player : null;
			lastActive = new HashMap<>();
			warned.clear();
			return;
		}
		Map<String, String> active = new HashMap<>();
		int leadTicks = lead.getInt() * 20;
		for (MobEffectInstance effect : mc.player.getActiveEffects()) {
			var key = BuiltInRegistries.MOB_EFFECT.getKey(effect.getEffect().value());
			if (key == null) {
				continue;
			}
			String path = key.getPath();
			if (!tracked(path)) {
				continue;
			}
			String name = I18n.get(effect.getEffect().value().getDescriptionId());
			active.put(path, name);
			if (effect.isInfiniteDuration()) {
				continue;
			}
			int left = effect.getDuration();
			if (leadTicks > 0 && left <= leadTicks) {
				if (warned.add(path)) {
					warn(Lang.tr("%s läuft in %s s ab!", name, Math.max(1, (left + 19) / 20)));
				}
			} else {
				warned.remove(path);
			}
		}
		if (onExpire.isOn()) {
			for (Map.Entry<String, String> e : lastActive.entrySet()) {
				if (!active.containsKey(e.getKey())) {
					warn(Lang.tr("%s ist abgelaufen!", e.getValue()));
				}
			}
		}
		for (String path : lastActive.keySet()) {
			if (!active.containsKey(path)) {
				warned.remove(path);
			}
		}
		lastActive = active;
	}

	@Override
	public void onRender2D(GuiGraphicsExtractor g, float partialTicks) {
		if (!screen.isOn() || message == null || System.currentTimeMillis() - messageTime > 2500) {
			return;
		}
		Font font = ClientFont.get();
		int w = font.width(message) + 12;
		int x = g.guiWidth() / 2 - w / 2;
		int y = g.guiHeight() / 2 - 60;
		Draw.box(g, x, y, w, 16);
		g.text(font, message, x + 6, y + 4, 0xFFFFE082, true);
	}
}
