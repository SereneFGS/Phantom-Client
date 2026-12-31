package dev.vanta.client.module;

import dev.vanta.client.VantaClient;
import dev.vanta.client.hud.Notifications;
import dev.vanta.client.render.Render3D;
import dev.vanta.client.util.Lang;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * Ruft die eingeschalteten Module auf. Für jeden Aufruf-Punkt gibt es eine fertige Liste mit genau den Modulen, die
 * eingeschaltet sind und dort etwas tun. Ausgeschaltete Module kosten dadurch nichts. Wirft ein Modul einen Fehler,
 * laufen Spiel und andere Module weiter.
 */
public final class ModuleRunner {
	private ModuleRunner() {
	}

	private static final int TICK = 0;
	private static final int INTERACT = 1;
	private static final int WORLD = 2;
	private static final int HUD = 3;
	private static final Module[] NONE = {};

	/** So viele Fehler in so kurzer Zeit, dann schaltet sich das Modul aus. */
	private static final int MAX_ERRORS = 10;
	private static final long ERROR_WINDOW = 10_000L;

	private static final Module[][] ACTIVE = {NONE, NONE, NONE, NONE};
	private static final Map<Module, boolean[]> HOOKS = new HashMap<>();
	private static volatile boolean dirty = true;
	private static volatile int version;

	private static final class Failures {
		int count;
		long since;
		boolean announced;
	}

	private static final Map<Module, Failures> FAILURES = new HashMap<>();

	/** Gemessene Zeit eines Moduls in Nanosekunden, als gleitender Durchschnitt. */
	public static final class Cost {
		public double tick;
		public double frame;
		private long frameSum;
	}

	private static final Map<Module, Cost> COSTS = new HashMap<>();
	private static boolean measuring;

	/** Ein Modul wurde an- oder ausgeschaltet. */
	static void changed() {
		version++;
		dirty = true;
	}

	/** Ändert sich, sobald ein Modul an- oder ausgeht. */
	public static int version() {
		return version;
	}

	private static boolean[] hooks(Module m) {
		return HOOKS.computeIfAbsent(m, module -> new boolean[] {
			overrides(module, "onTick"),
			overrides(module, "onInteract"),
			overrides(module, "onRender3D", Render3D.class),
			overrides(module, "onRender2D", GuiGraphicsExtractor.class, float.class)});
	}

	private static boolean overrides(Module m, String method, Class<?>... parameters) {
		try {
			return m.getClass().getMethod(method, parameters).getDeclaringClass() != Module.class;
		} catch (NoSuchMethodException | LinkageError e) {
			return true; // lieber einmal zu viel aufrufen
		}
	}

	private static Module[] active(int hook) {
		if (dirty) {
			dirty = false;
			for (int i = 0; i < ACTIVE.length; i++) {
				List<Module> list = new ArrayList<>();
				for (Module m : Modules.all()) {
					if (m.isEnabled() && hooks(m)[i]) {
						list.add(m);
					}
				}
				ACTIVE[i] = list.isEmpty() ? NONE : list.toArray(NONE);
			}
		}
		return ACTIVE[hook];
	}

	private static Cost cost(Module m) {
		return COSTS.computeIfAbsent(m, k -> new Cost());
	}

	public static void tick() {
		for (Module m : active(TICK)) {
			if (!m.isEnabled()) {
				continue; // ein anderes Modul hat es in diesem Tick ausgeschaltet
			}
			long start = measuring ? System.nanoTime() : 0;
			try {
				m.onTick();
			} catch (Exception | LinkageError | StackOverflowError | AssertionError e) {
				failed(m, "im Tick", e);
			}
			if (measuring) {
				Cost cost = cost(m);
				cost.tick += (System.nanoTime() - start - cost.tick) * 0.05;
			}
		}
	}

	public static void interact() {
		for (Module m : active(INTERACT)) {
			if (!m.isEnabled()) {
				continue;
			}
			try {
				m.onInteract();
			} catch (Exception | LinkageError | StackOverflowError | AssertionError e) {
				failed(m, "beim Klicken", e);
			}
		}
	}

	public static boolean drawsInWorld() {
		return active(WORLD).length > 0;
	}

	public static void renderWorld(Render3D render) {
		for (Module m : active(WORLD)) {
			long start = measuring ? System.nanoTime() : 0;
			try {
				m.onRender3D(render);
			} catch (Exception | LinkageError | StackOverflowError | AssertionError e) {
				failed(m, "beim Zeichnen", e);
			}
			if (measuring) {
				cost(m).frameSum += System.nanoTime() - start;
			}
		}
	}

	/** @param all auch ausgeschaltete HUD-Elemente zeichnen (für "HUD bearbeiten") */
	public static void renderHud(GuiGraphicsExtractor graphics, float partialTicks, boolean all) {
		for (Module m : all ? editableHud() : active(HUD)) {
			long start = measuring ? System.nanoTime() : 0;
			try {
				m.onRender2D(graphics, partialTicks);
			} catch (Exception | LinkageError | StackOverflowError | AssertionError e) {
				failed(m, "im HUD", e);
			}
			if (measuring) {
				cost(m).frameSum += System.nanoTime() - start;
			}
			graphics.guiRenderState.up();
		}
		if (measuring) {
			for (Cost cost : COSTS.values()) {
				cost.frame += (cost.frameSum - cost.frame) * 0.03;
				cost.frameSum = 0;
			}
		}
	}

	private static final Set<String> REPORTED = ConcurrentHashMap.newKeySet();

	/**
	 * Für Hilfsklassen, die zu keinem Modul gehören. Ohne Schutz würde ein Fehler beim Laden eines Chunks die Verbindung
	 * zum Server trennen und einer im Tick das Spiel beenden. Ins Log kommt er pro Stelle nur einmal.
	 */
	public static void protect(String where, Runnable action) {
		try {
			action.run();
		} catch (Exception | LinkageError | StackOverflowError | AssertionError e) {
			report(where, e);
		}
	}

	public static void report(String where, Throwable error) {
		if (REPORTED.add(where)) {
			VantaClient.LOGGER.error("Fehler in {}", where, error);
		}
	}

	/** Ruft ein Modul aus einem Mixin auf. null (noch nicht geladen) ist erlaubt, Fehler bringen das Spiel nicht zum Absturz. */
	public static <M extends Module> void guard(M m, Consumer<M> action) {
		if (m == null) {
			return;
		}
		try {
			action.accept(m);
		} catch (Exception | LinkageError | StackOverflowError | AssertionError e) {
			failed(m, "im Spielablauf", e);
		}
	}

	/** Wie {@link #guard}, aber mit Antwort. Bei einem Fehler kommt die Vorgabe zurück, also das normale Spielverhalten. */
	public static <M extends Module, T> T ask(M m, T fallback, Function<M, T> question) {
		if (m == null) {
			return fallback;
		}
		try {
			return question.apply(m);
		} catch (Exception | LinkageError | StackOverflowError | AssertionError e) {
			failed(m, "im Spielablauf", e);
			return fallback;
		}
	}

	private static Module[] editableHud() {
		return Modules.all().stream().filter(m -> m.isEnabled() || m.getCategory() == Category.HUD).toArray(Module[]::new);
	}

	/** Zeiten messen. Kostet selbst ein wenig, deshalb nur auf Wunsch. */
	public static void setMeasuring(boolean on) {
		if (measuring != on) {
			measuring = on;
			COSTS.clear();
		}
	}

	/** Die teuersten eingeschalteten Module, das teuerste zuerst. */
	public static List<Map.Entry<Module, Cost>> mostExpensive(int limit) {
		List<Map.Entry<Module, Cost>> list = new ArrayList<>(COSTS.entrySet());
		list.removeIf(e -> !e.getKey().isEnabled());
		// Auf einen Tick kommen mehrere Bilder, deshalb zählt die Zeit pro Bild mehr
		list.sort((a, b) -> Double.compare(b.getValue().frame + b.getValue().tick / 3,
			a.getValue().frame + a.getValue().tick / 3));
		return list.size() > limit ? list.subList(0, limit) : list;
	}

	/**
	 * Fehler eines Moduls: ins Log schreiben und im Spiel melden. Wiederholt er sich ständig, geht das Modul aus, sonst
	 * käme er in jedem Tick wieder.
	 */
	public static void failed(Module m, String where, Throwable error) {
		Minecraft mc = Minecraft.getInstance();
		if (!mc.isSameThread()) {
			mc.execute(() -> failed(m, where, error)); // Pakete kommen im Netzwerk-Thread an
			return;
		}
		long now = System.currentTimeMillis();
		Failures f = FAILURES.computeIfAbsent(m, k -> new Failures());
		if (now - f.since > ERROR_WINDOW) {
			f.since = now;
			f.count = 0;
			f.announced = false;
		}
		f.count++;
		if (!f.announced) {
			f.announced = true;
			VantaClient.LOGGER.error("Fehler {} von {}", where, m.getName(), error);
			Notifications.error(m.getTitle(), Lang.tr("Fehler, Details stehen im Log"));
		}
		if (f.count < MAX_ERRORS || !m.isEnabled()) {
			return;
		}
		f.count = 0;
		VantaClient.LOGGER.error("{} wurde nach {} Fehlern ausgeschaltet", m.getName(), MAX_ERRORS);
		m.setEnabledSilently(false);
		try {
			m.onDisable(); // aufräumen
		} catch (Exception | LinkageError | StackOverflowError | AssertionError e) {
			VantaClient.LOGGER.error("Fehler beim Ausschalten von {}", m.getName(), e);
		}
		Notifications.error(m.getTitle(), Lang.tr("Nach mehreren Fehlern ausgeschaltet"));
	}
}
