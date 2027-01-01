package dev.vanta.client.util;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;

import net.fabricmc.loader.api.FabricLoader;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.Vec3;

import dev.vanta.client.VantaClient;

/**
 * Manche Server füllen den ganzen Untergrund mit vorgetäuschten Basen ({@link CopiedBases}) und zeigen einen
 * 16er-Würfel erst richtig, wenn man etwa 15 Blöcke davor steht. Bis dahin ist dort jede Kiste erfunden. Als geprüft
 * gilt eine Kiste, die noch da ist, nachdem der Spieler nah genug an ihrem Würfel war.
 *
 * Gilt nur in Welten, in denen schon Kopien gefunden wurden, und nur bis zu deren Höhe. Auf bekannten Servern gilt es
 * sofort, sonst wäre bis zur Erkennung alles zu sehen. Läuft im Spiel-Thread.
 */
public final class ProvenStorage {
	private ProvenStorage() {
	}

	/** So viele kopierte Lager-Blöcke auf einer Höhe, bis sie als vorgetäuscht gilt. */
	private static final int MIN_COPIES = 20;
	/** In der Aufzeichnung waren bis 19 Blöcke Abstand immer alle Köder weg, ab 27 noch alle da. */
	private static final double DISTANCE = 12;
	private static final int CHECK_TICKS = 5;
	/** So lange muss der Spieler nah sein, damit die richtigen Blöcke sicher angekommen sind. */
	private static final int NEAR_TICKS = 40;
	private static final int UNKNOWN = Integer.MIN_VALUE;
	/** HugoSMP täuscht in der Oberwelt bis Y=31 vor. Gemessen an einer Aufzeichnung, darüber gab es keine Kopie. */
	private static final int HUGOSMP_TOP = 1;

	private static final LongOpenHashSet PROVEN = new LongOpenHashSet();
	private static final Long2IntOpenHashMap NEAR = new Long2IntOpenHashMap();
	/** Gefundene Kopien pro Höhe eines Würfels, nur bis die Höhe feststeht. */
	private static final java.util.Map<Integer, LongOpenHashSet> COPIES = new java.util.HashMap<>();
	private static Object level;
	private static String world;
	/** Bis zu diesem Würfel (Höhe / 16) wird vorgetäuscht. */
	private static int topSection = UNKNOWN;
	private static int version;
	private static int timer;

	/** Liegt der Lager-Block dort, wo der Server Basen vortäuscht, und war der Spieler noch nicht nah genug? */
	public static boolean isUnproven(BlockPos pos) {
		return topSection != UNKNOWN && level == Minecraft.getInstance().level && pos.getY() >> 4 <= topSection
			&& !PROVEN.contains(pos.asLong());
	}

	/** War der Spieler nah genug, und der Block ist noch da? Dann ist er echt, egal was die anderen Filter meinen. */
	static boolean isProven(BlockPos pos) {
		return level == Minecraft.getInstance().level && PROVEN.contains(pos.asLong());
	}

	/** Ändert sich, wenn {@link #isUnproven} für einen Block anders ausfallen kann. */
	public static int version() {
		return version;
	}

	/** Von {@link CopiedBases}: Hier steht ein kopierter Lager-Block. */
	static void copyFound(BlockPos pos) {
		update();
		int section = pos.getY() >> 4;
		if (world == null || section <= topSection) {
			return;
		}
		LongOpenHashSet found = COPIES.computeIfAbsent(section, k -> new LongOpenHashSet());
		found.add(pos.asLong());
		if (found.size() >= MIN_COPIES) {
			topSection = section;
			COPIES.keySet().removeIf(s -> s <= section);
			version++;
			save();
		}
	}

	static void tick() {
		update(); // jeden Tick, sonst wäre nach einem Weltwechsel kurz alles zu sehen
		if (++timer < CHECK_TICKS) {
			return;
		}
		timer = 0;
		Minecraft mc = Minecraft.getInstance();
		if (topSection == UNKNOWN || mc.player == null || mc.level == null) {
			return;
		}
		Vec3 pos = mc.player.position();
		LongOpenHashSet nearNow = new LongOpenHashSet();
		for (int x = section(pos.x - DISTANCE); x <= section(pos.x + DISTANCE); x++) {
			for (int z = section(pos.z - DISTANCE); z <= section(pos.z + DISTANCE); z++) {
				if (!mc.level.getChunkSource().hasChunk(x, z)) {
					continue;
				}
				for (int y = section(pos.y - DISTANCE); y <= Math.min(section(pos.y + DISTANCE), topSection); y++) {
					if (distanceSq(pos, x, y, z) <= DISTANCE * DISTANCE) {
						nearNow.add(SectionPos.asLong(x, y, z));
					}
				}
			}
		}
		NEAR.keySet().retainAll(nearNow);
		for (long key : nearNow) {
			if (NEAR.addTo(key, CHECK_TICKS) + CHECK_TICKS >= NEAR_TICKS) {
				prove(mc, key);
			}
		}
	}

	private static void prove(Minecraft mc, long key) {
		for (BlockEntity be : mc.level.getChunk(SectionPos.x(key), SectionPos.z(key)).getBlockEntities().values()) {
			BlockPos pos = be.getBlockPos();
			if (pos.getY() >> 4 == SectionPos.y(key) && FakeStorage.isStorage(be.getBlockState().getBlock())
				&& PROVEN.add(pos.asLong())) {
				version++;
			}
		}
	}

	private static int section(double value) {
		return (int) Math.floor(value) >> 4;
	}

	/** Abstand zum nächsten Punkt des Würfels. */
	static double distanceSq(Vec3 pos, int x, int y, int z) {
		double dx = pos.x - Math.clamp(pos.x, x * 16, x * 16 + 16);
		double dy = pos.y - Math.clamp(pos.y, y * 16, y * 16 + 16);
		double dz = pos.z - Math.clamp(pos.z, z * 16, z * 16 + 16);
		return dx * dx + dy * dy + dz * dz;
	}

	/** Andere Welt oder Dimension: alles vergessen und die gemerkte Höhe laden. */
	private static void update() {
		Minecraft mc = Minecraft.getInstance();
		if (level == mc.level) {
			return;
		}
		level = mc.level;
		PROVEN.clear();
		NEAR.clear();
		COPIES.clear();
		topSection = UNKNOWN;
		version++;
		world = mc.level == null || mc.hasSingleplayerServer() || mc.getCurrentServer() == null ? null
			: mc.getCurrentServer().ip.toLowerCase() + "/" + mc.level.dimension().identifier();
		if (world != null) {
			topSection = knownTop(mc.getCurrentServer().ip, mc.level.dimension().identifier().toString());
			try {
				topSection = Math.max(topSection, Integer.parseInt(load().getProperty(world, String.valueOf(UNKNOWN))));
			} catch (NumberFormatException e) {
				// dann wird die Höhe neu gelernt
			}
		}
	}

	/** Höhe für Server, von denen schon bekannt ist, dass sie Basen vortäuschen. */
	static int knownTop(String ip, String dimension) {
		String host = ip.trim().toLowerCase(java.util.Locale.ROOT).replaceFirst(":\\d+$", "").replaceFirst("\\.$", "");
		return (host.equals("hugosmp.net") || host.endsWith(".hugosmp.net")) && dimension.equals("minecraft:overworld")
			? HUGOSMP_TOP : UNKNOWN;
	}

	private static Path file() {
		return FabricLoader.getInstance().getConfigDir().resolve(VantaClient.MOD_ID + "-koeder").resolve("hoehen.properties");
	}

	private static Properties load() {
		Properties heights = new Properties();
		if (Files.exists(file())) {
			try (var in = Files.newBufferedReader(file(), StandardCharsets.UTF_8)) {
				heights.load(in);
			} catch (IOException | IllegalArgumentException e) {
				VantaClient.LOGGER.warn("Konnte Höhen der Köder-Basen nicht laden", e);
			}
		}
		return heights;
	}

	/** Kommt pro Welt nur ein paar Mal vor. */
	private static void save() {
		Properties heights = load();
		heights.setProperty(world, String.valueOf(topSection));
		try {
			Files.createDirectories(file().getParent());
			try (var out = Files.newBufferedWriter(file(), StandardCharsets.UTF_8)) {
				heights.store(out, null);
			}
		} catch (IOException e) {
			VantaClient.LOGGER.warn("Konnte Höhen der Köder-Basen nicht speichern", e);
		}
	}
}
