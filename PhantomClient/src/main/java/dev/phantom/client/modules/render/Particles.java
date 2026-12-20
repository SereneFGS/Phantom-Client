package dev.phantom.client.modules.render;

import java.util.HashMap;
import java.util.Map;
import java.util.Random;
import java.util.Set;

import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;

import dev.phantom.client.module.Category;
import dev.phantom.client.module.Module;
import dev.phantom.client.setting.BoolSetting;
import dev.phantom.client.setting.ModeSetting;
import dev.phantom.client.setting.NumberSetting;
import dev.phantom.client.modules.client.Performance;

/** Partikel anpassen: mehr Treffer-Partikel, eine Spur hinter dir und Partikelarten ausblenden. Nur bei dir sichtbar. */
public class Particles extends Module {
	private static final Map<String, String> TRAILS = new HashMap<>();

	static {
		TRAILS.put("Flammen", "flame");
		TRAILS.put("Seelenfeuer", "soul_fire_flame");
		TRAILS.put("Herzen", "heart");
		TRAILS.put("Noten", "note");
		TRAILS.put("Endstab", "end_rod");
		TRAILS.put("Wolken", "cloud");
		TRAILS.put("Glitzer", "happy_villager");
		TRAILS.put("Kirschblüten", "cherry_leaves");
		TRAILS.put("Funken", "electric_spark");
		TRAILS.put("Portal", "portal");
		TRAILS.put("Schnee", "snowflake");
		TRAILS.put("Totem", "totem_of_undying");
	}

	private static final Set<String> HIDE_EXPLOSION = Set.of("explosion", "explosion_emitter", "gust", "gust_emitter_large",
		"gust_emitter_small", "small_gust");
	private static final Set<String> HIDE_SMOKE = Set.of("smoke", "large_smoke", "campfire_cosy_smoke",
		"campfire_signal_smoke", "white_smoke");
	private static final Set<String> HIDE_COMBAT = Set.of("crit", "enchanted_hit", "sweep_attack", "damage_indicator");

	// Treffer
	public final BoolSetting hitParticles = add(new BoolSetting("Treffer-Partikel", "Mehr Partikel, wenn du triffst.", true));
	public final ModeSetting hitType = add(new ModeSetting("Treffer-Art", "Welche Partikel beim Treffen.", "Beides",
		"Krit", "Schärfe", "Beides")).visibleWhen(hitParticles::isOn);
	public final NumberSetting hitAmount = add(new NumberSetting("Treffer-Menge", "Wie viele Partikel pro Treffer.", 3, 1, 10, 1)
		.suffix("x")).visibleWhen(hitParticles::isOn);

	// Spur
	public final BoolSetting trail = add(new BoolSetting("Spur", "Partikel-Spur hinter dir.", false));
	public final ModeSetting trailType = add(new ModeSetting("Spur-Art", "Welche Partikel die Spur hat.", "Flammen",
		"Flammen", "Seelenfeuer", "Herzen", "Noten", "Endstab", "Wolken", "Glitzer", "Kirschblüten", "Funken", "Portal",
		"Schnee", "Totem")).visibleWhen(trail::isOn);
	public final NumberSetting trailDensity = add(new NumberSetting("Spur-Dichte", "Partikel pro Tick.", 1, 1, 5, 1))
		.visibleWhen(trail::isOn);
	public final BoolSetting onlyMoving = add(new BoolSetting("Nur beim Laufen", "Keine Spur, wenn du stehst.", true))
		.visibleWhen(trail::isOn);

	// Ausblenden
	public final BoolSetting hideExplosions = add(new BoolSetting("Explosionen ausblenden", "Rauch und Blitze von Explosionen ausblenden.", false));
	public final BoolSetting hideTotem = add(new BoolSetting("Totem ausblenden", "Totem-Partikel ausblenden.", false));
	public final BoolSetting hideFirework = add(new BoolSetting("Feuerwerk ausblenden", "Feuerwerk ausblenden.", false));
	public final BoolSetting hideEffects = add(new BoolSetting("Trank-Effekte ausblenden", "Wirbel von Trank-Effekten.", false));
	public final BoolSetting hideSmoke = add(new BoolSetting("Rauch ausblenden", "Rauch und Lagerfeuer-Rauch.", false));
	public final BoolSetting hideRain = add(new BoolSetting("Regen-Spritzer ausblenden", "Wassertropfen am Boden bei Regen ausblenden.", false));
	public final BoolSetting hideCombat = add(new BoolSetting("Kampf-Partikel ausblenden",
		"Krit-, Schärfe- und Schwung-Partikel ausblenden (außer deinen eigenen Treffer-Partikeln).", false));

	private final Random random = new Random();
	private final Map<String, ParticleOptions> cache = new HashMap<>();
	private static boolean spawningOwn;

	public Particles() {
		super("Partikel", "Treffer-Partikel, Spur hinter dir und Partikel ausblenden. Nur bei dir sichtbar.",
			Category.RENDER);
	}

	@Override
	public boolean showsInArrayList() {
		return false;
	}

	private ParticleOptions particle(String id) {
		return cache.computeIfAbsent(id, key -> {
			ParticleType<?> type = BuiltInRegistries.PARTICLE_TYPE.getValue(Identifier.withDefaultNamespace(key));
			return type instanceof ParticleOptions options ? options : null;
		});
	}

	private void spawn(ParticleOptions options, double x, double y, double z, double vx, double vy, double vz) {
		if (options == null || mc.level == null) {
			return;
		}
		spawningOwn = true;
		try {
			mc.level.addParticle(options, x, y, z, vx, vy, vz);
		} finally {
			spawningOwn = false;
		}
	}

	/** Wird beim Linksklick auf ein Wesen aufgerufen. */
	public void onHit(Entity target) {
		if (!isEnabled() || !hitParticles.isOn() || target == null) {
			return;
		}
		AABB box = target.getBoundingBox();
		int count = hitAmount.getInt() * 8;
		boolean crit = !hitType.is("Schärfe");
		boolean sharp = !hitType.is("Krit");
		for (int i = 0; i < count; i++) {
			double x = box.minX + random.nextDouble() * (box.maxX - box.minX);
			double y = box.minY + random.nextDouble() * (box.maxY - box.minY);
			double z = box.minZ + random.nextDouble() * (box.maxZ - box.minZ);
			double vx = (random.nextDouble() - 0.5) * 0.6;
			double vy = random.nextDouble() * 0.4;
			double vz = (random.nextDouble() - 0.5) * 0.6;
			if (crit) {
				spawn(particle("crit"), x, y, z, vx, vy, vz);
			}
			if (sharp) {
				spawn(particle("enchanted_hit"), x, y, z, vx, vy, vz);
			}
		}
	}

	@Override
	public void onTick() {
		if (!inGame() || !trail.isOn() || Performance.reduced()) {
			return;
		}
		var p = mc.player;
		if (onlyMoving.isOn() && p.getX() == p.xOld && p.getY() == p.yOld && p.getZ() == p.zOld) {
			return;
		}
		ParticleOptions options = particle(TRAILS.getOrDefault(trailType.get(), "flame"));
		for (int i = 0; i < trailDensity.getInt(); i++) {
			double ox = (random.nextDouble() - 0.5) * 0.4;
			double oz = (random.nextDouble() - 0.5) * 0.4;
			spawn(options, p.getX() + ox, p.getY() + 0.1, p.getZ() + oz, 0, 0.01, 0);
		}
	}

	/** Soll dieses Partikel unterdrückt werden? Aufgerufen vom ParticleEngineMixin. */
	public boolean shouldHide(ParticleOptions options) {
		if (!isEnabled() || spawningOwn || options == null) {
			return false;
		}
		var key = BuiltInRegistries.PARTICLE_TYPE.getKey(options.getType());
		if (key == null) {
			return false;
		}
		String path = key.getPath();
		return hideExplosions.isOn() && HIDE_EXPLOSION.contains(path)
			|| hideTotem.isOn() && path.equals("totem_of_undying")
			|| hideFirework.isOn() && (path.equals("firework") || path.equals("flash"))
			|| hideEffects.isOn() && (path.equals("entity_effect") || path.equals("effect") || path.equals("instant_effect"))
			|| hideSmoke.isOn() && HIDE_SMOKE.contains(path)
			|| hideRain.isOn() && (path.equals("rain") || path.equals("splash"))
			|| hideCombat.isOn() && HIDE_COMBAT.contains(path);
	}
}
