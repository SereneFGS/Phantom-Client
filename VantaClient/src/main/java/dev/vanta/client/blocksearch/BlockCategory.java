package dev.vanta.client.blocksearch;

import java.util.Set;

/**
 * Menüs im Fenster der Block-Suche. Jeder Block gehört in das erste Menü, das nach seiner ID passt, der Rest (auch
 * unbekannte Blöcke aus Mods) steht unter "Sonstiges".
 */
public enum BlockCategory {
	ORES("Erze"),
	STORAGE("Lager"),
	RARE("Seltenes"),
	REDSTONE("Redstone"),
	WORK("Werkbänke"),
	LIGHT("Licht"),
	COLORED("Farbige Blöcke"),
	WOOD("Holz"),
	METAL("Metall & Edelsteine"),
	PLANTS("Pflanzen"),
	STONE("Stein & Ziegel"),
	NATURE("Natur & Flüssiges"),
	OTHER("Sonstiges");

	private static final Set<String> ORE_IDS = Set.of("ancient_debris", "gilded_blackstone", "budding_amethyst",
		"amethyst_cluster", "raw_iron_block", "raw_gold_block", "raw_copper_block");
	private static final Set<String> STORAGE_IDS = Set.of("trapped_chest", "barrel", "hopper", "dispenser", "dropper",
		"furnace", "blast_furnace", "smoker", "decorated_pot", "chiseled_bookshelf", "crafter", "brewing_stand");
	private static final Set<String> RARE_IDS = Set.of("spawner", "trial_spawner", "vault", "end_portal_frame", "end_portal",
		"end_gateway", "nether_portal", "beacon", "conduit", "dragon_egg", "sniffer_egg", "turtle_egg", "heavy_core",
		"lodestone", "respawn_anchor", "reinforced_deepslate", "creaking_heart", "dried_ghast", "bee_nest", "bedrock", "sponge",
		"wet_sponge", "cobweb", "crying_obsidian", "suspicious_sand", "suspicious_gravel");
	private static final Set<String> REDSTONE_IDS = Set.of("redstone_block", "redstone_torch", "redstone_wall_torch",
		"redstone_wire", "redstone_lamp", "repeater", "comparator", "observer", "piston", "sticky_piston", "piston_head",
		"moving_piston", "lever", "target", "tnt", "tripwire", "tripwire_hook", "note_block", "daylight_detector",
		"slime_block", "honey_block");
	private static final Set<String> WORK_IDS = Set.of("crafting_table", "enchanting_table", "cartography_table",
		"fletching_table", "smithing_table", "stonecutter", "grindstone", "loom", "lectern", "composter", "jukebox", "bell",
		"bookshelf", "beehive");
	private static final Set<String> LIGHT_IDS = Set.of("glowstone", "sea_lantern", "shroomlight", "end_rod", "jack_o_lantern",
		"sea_pickle", "light");
	private static final Set<String> METAL_IDS = Set.of("iron_bars", "iron_chain", "iron_door", "iron_trapdoor", "coal_block",
		"iron_block", "gold_block", "diamond_block", "emerald_block", "lapis_block", "netherite_block", "amethyst_block");
	private static final Set<String> PLANT_IDS = Set.of("azalea", "flowering_azalea", "allium", "azure_bluet", "beetroots",
		"blue_orchid", "bush", "cactus", "cactus_flower", "carrots", "cocoa", "cornflower", "dandelion", "golden_dandelion",
		"dead_bush", "fern", "large_fern", "firefly_bush", "glow_lichen", "hanging_roots", "kelp", "kelp_plant", "leaf_litter",
		"lilac", "lily_of_the_valley", "lily_pad", "melon", "nether_sprouts", "nether_wart", "oxeye_daisy", "peony",
		"pink_petals", "pitcher_crop", "pitcher_plant", "poppy", "potatoes", "pumpkin", "carved_pumpkin", "rose_bush",
		"seagrass", "tall_seagrass", "short_grass", "tall_grass", "short_dry_grass", "tall_dry_grass", "spore_blossom",
		"sugar_cane", "sunflower", "sweet_berry_bush", "torchflower", "torchflower_crop", "wheat", "wildflowers", "wither_rose",
		"vine", "chorus_flower", "chorus_plant", "crimson_roots", "warped_roots", "crimson_fungus", "warped_fungus", "bamboo",
		"mushroom_stem", "nether_wart_block", "warped_wart_block", "hay_block", "dried_kelp_block", "pale_hanging_moss");
	private static final Set<String> NATURE_IDS = Set.of("water", "lava", "bubble_column", "ice", "packed_ice", "blue_ice",
		"frosted_ice", "snow", "snow_block", "powder_snow", "dirt", "coarse_dirt", "rooted_dirt", "dirt_path", "farmland",
		"grass_block", "podzol", "mycelium", "mud", "clay", "sand", "red_sand", "gravel", "soul_sand", "soul_soil", "magma_block",
		"crimson_nylium", "warped_nylium", "fire", "soul_fire", "frogspawn", "bone_block", "pointed_dripstone", "resin_clump");
	private static final Set<String> STONE_IDS = Set.of("stone", "deepslate", "netherrack", "obsidian", "end_stone", "calcite",
		"tuff", "basalt", "blackstone", "dripstone_block", "packed_mud", "resin_block");

	private static final String[] WOODS = {"oak_", "spruce_", "birch_", "jungle_", "acacia_", "cherry_", "mangrove_",
		"crimson_", "warped_", "bamboo_"};
	private static final String[] STONES = {"stone", "slate", "granite", "diorite", "andesite", "tuff", "basalt", "brick",
		"prismarine", "purpur", "quartz"};

	/** Deutscher Name, angezeigt wird er übersetzt. */
	public final String label;

	BlockCategory(String label) {
		this.label = label;
	}

	/** @param id ID ohne Namensraum, z. B. "diamond_ore" */
	public static BlockCategory of(String id) {
		if (id.endsWith("_ore") || id.endsWith("_amethyst_bud") || ORE_IDS.contains(id)) {
			return ORES;
		}
		if (id.endsWith("shulker_box") || id.endsWith("chest") || id.endsWith("_shelf") || STORAGE_IDS.contains(id)) {
			return STORAGE;
		}
		if (id.startsWith("infested_") || id.startsWith("sculk") || id.endsWith("_skull") || id.endsWith("_head") && !id.equals("piston_head")
			|| id.endsWith("copper_golem_statue") || RARE_IDS.contains(id)) {
			return RARE;
		}
		if (id.endsWith("_button") || id.endsWith("pressure_plate") || id.equals("rail") || id.endsWith("_rail")
			|| id.endsWith("sculk_sensor") || id.endsWith("lightning_rod") || id.endsWith("copper_bulb")
			|| REDSTONE_IDS.contains(id)) {
			return REDSTONE;
		}
		if (id.endsWith("anvil") || id.endsWith("cauldron") || WORK_IDS.contains(id)) {
			return WORK;
		}
		if (id.endsWith("torch") || id.endsWith("lantern") || id.endsWith("campfire") || id.endsWith("froglight")
			|| LIGHT_IDS.contains(id)) {
			return LIGHT;
		}
		if (id.endsWith("_wool") || id.endsWith("_carpet") && !id.contains("moss") || id.endsWith("_bed") || id.endsWith("_banner")
			|| id.contains("concrete") || id.endsWith("terracotta") || id.endsWith("candle") || id.endsWith("candle_cake")
			|| id.equals("glass") || id.endsWith("_glass") || id.endsWith("glass_pane")) {
			return COLORED;
		}
		if (id.contains("copper") || METAL_IDS.contains(id)) {
			return METAL;
		}
		if (id.startsWith("potted_") || id.endsWith("_leaves") || id.endsWith("_sapling") || id.endsWith("propagule")
			|| id.contains("coral") || id.contains("moss_") || id.endsWith("_tulip") || id.endsWith("eyeblossom")
			|| id.contains("vines") || id.contains("dripleaf") || id.endsWith("_mushroom") || id.endsWith("mushroom_block")
			|| id.endsWith("melon_stem") || id.endsWith("pumpkin_stem") || id.equals("mangrove_roots") || PLANT_IDS.contains(id)) {
			return PLANTS;
		}
		if (NATURE_IDS.contains(id)) {
			return NATURE;
		}
		for (String wood : WOODS) {
			if (id.contains(wood) && !id.equals("muddy_mangrove_roots")) {
				return WOOD;
			}
		}
		if (STONE_IDS.contains(id)) {
			return STONE;
		}
		for (String stone : STONES) {
			if (id.contains(stone)) {
				return STONE;
			}
		}
		return id.equals("muddy_mangrove_roots") ? NATURE : OTHER;
	}
}
