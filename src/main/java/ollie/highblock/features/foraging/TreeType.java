package ollie.highblock.features.foraging;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import ollie.highblock.core.Island;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

/**
 * Everything the mod knows about each wood, in one place. For a new wood, add an entry here (and its island in Island):
 * the tracking, highlight, prices and panel all read it from here.
 * "Log" has rings on its ends and "wood" has bark on all sides; trees can use either, so both count.
 */
public enum TreeType {
	// Figs are coloured by size, because the big ones are worth more per minute. In Moonglade Marsh they come in three
	// clear groups: 98-111, 189-202 and 282-357 blocks. The limits sit in the gaps between them.
	FIG(Island.MOONGLADE_MARSH, "Fig Log",
			Set.of(Blocks.STRIPPED_SPRUCE_LOG, Blocks.STRIPPED_SPRUCE_WOOD),
			new Size(250, TreeColor.BIG_FIG),
			new Size(150, TreeColor.MEDIUM_FIG),
			new Size(0, TreeColor.SMALL_FIG)),
	MANGROVE(Island.MOONGLADE_MARSH, "Mangrove Log",
			Set.of(Blocks.MANGROVE_LOG, Blocks.MANGROVE_WOOD),
			new Size(0, TreeColor.MANGROVE)),
	// Two kinds of wood, one tree.
	HELIX(Island.TORRHUS_CANYON, "Helix Log",
			Set.of(Blocks.STRIPPED_BIRCH_LOG, Blocks.STRIPPED_BIRCH_WOOD,
					Blocks.STRIPPED_MANGROVE_LOG, Blocks.STRIPPED_MANGROVE_WOOD),
			new Size(0, TreeColor.HELIX)),
	BIRCH(Island.THE_PARK, "Birch Log", Set.of(Blocks.BIRCH_LOG, Blocks.BIRCH_WOOD), new Size(0, TreeColor.PARK)),
	SPRUCE(Island.THE_PARK, "Spruce Log", Set.of(Blocks.SPRUCE_LOG, Blocks.SPRUCE_WOOD), new Size(0, TreeColor.PARK)),
	DARK_OAK(Island.THE_PARK, "Dark Oak Log", Set.of(Blocks.DARK_OAK_LOG, Blocks.DARK_OAK_WOOD), new Size(0, TreeColor.PARK)),
	ACACIA(Island.THE_PARK, "Acacia Log", Set.of(Blocks.ACACIA_LOG, Blocks.ACACIA_WOOD), new Size(0, TreeColor.PARK)),
	JUNGLE(Island.THE_PARK, "Jungle Log", Set.of(Blocks.JUNGLE_LOG, Blocks.JUNGLE_WOOD), new Size(0, TreeColor.PARK));

	/** What the bazaar calls the old logs. The others have the item's name. */
	static final Map<String, String> LOG_IDS = Map.of("Birch Log", "LOG:2", "Spruce Log", "LOG:1", "Dark Oak Log", "LOG_2:1", "Acacia Log", "LOG_2", "Jungle Log", "LOG:3");

	/** How many logs Hypixel presses into one enchanted log. */
	public static final int LOGS_PER_ENCHANTED = 160;

	/** Which colour setting trees with at least this many blocks use. */
	private record Size(int fromBlocks, TreeColor color) {
	}

	private final Island island;
	private final String logName;
	private final Set<Block> blocks;
	private final List<Size> sizes;

	/**
	 * @param sizes biggest first, ending with one from 0 blocks
	 */
	TreeType(Island island, String logName, Set<Block> blocks, Size... sizes) {
		this.island = island;
		this.logName = logName;
		this.blocks = blocks;
		this.sizes = List.of(sizes);
	}

	/** The size is that of the stored tree, so the colour doesn't change while I chop. */
	public TreeColor color(int treeSize) {
		return sizes.stream().filter(size -> treeSize >= size.fromBlocks).findFirst().orElseThrow().color;
	}

	/** Such as "Big Fig". Only figs come in clear sizes. */
	public String sizeName(int treeSize) {
		if (this != FIG) return displayName();
		return (treeSize >= sizes.get(0).fromBlocks ? "Big " : treeSize >= sizes.get(1).fromBlocks ? "Medium " : "Small ") + displayName();
	}

	/** The name in chat and on the panel, such as "Fig" or "Dark Oak". */
	public String displayName() {
		return logName.substring(0, logName.length() - " Log".length());
	}

	/** Trees on Galatea fall as a whole and give a Tree Gift. Those of the Park are cut log by log and give none. */
	public boolean givesGifts() {
		return island != Island.THE_PARK;
	}

	/** Anything smaller is a loose piece. The trees of the Park are far smaller than those of Galatea. */
	int leastBlocks() {
		return givesGifts() ? 20 : 4;
	}

	/** The item's name, such as "Fig Log". Its Hypixel ID is the same in capitals, FIG_LOG, or in LOG_IDS. */
	public String logName() {
		return logName;
	}

	public String enchantedLogName() {
		return "Enchanted " + logName;
	}

	public Island island() {
		return island;
	}

	/** The name used in trees.json. */
	public String key() {
		return displayName().toLowerCase(Locale.ROOT);
	}

	public boolean contains(Block block) {
		return blocks.contains(block);
	}

	/** The red logs of a helix tree. The other half is beige. */
	private static final Set<Block> RED = Set.of(Blocks.STRIPPED_MANGROVE_LOG, Blocks.STRIPPED_MANGROVE_WOOD);

	/**
	 * Whether a hit on one of these logs can take the other. A helix tree has two woods, and a hit stays on the one I hit:
	 * in 61 recorded hits right where they meet, not one log of the other wood went.
	 */
	boolean sweepsTogether(Block hit, Block other) {
		return contains(hit) && contains(other) && (this != HELIX || RED.contains(hit) == RED.contains(other));
	}

	/** The same, with the names as in trees.json. */
	boolean sweepsTogether(String hit, String other) {
		return this != HELIX || hit != null && other != null && hit.contains("mangrove") == other.contains("mangrove");
	}

	/** The wood of a line in chops.jsonl. */
	public static Optional<TreeType> fromLine(JsonObject line) {
		JsonElement type = line.get("tree_type");
		return type == null || type.isJsonNull() ? Optional.empty() : Optional.ofNullable(fromName(type.getAsString()));
	}

	/** Finds the type for a name from chat, such as "Fig". Returns null if there is none. */
	public static TreeType fromName(String name) {
		for (TreeType type : values()) {
			if (type.displayName().equalsIgnoreCase(name)) return type;
		}
		return null;
	}

	/** The tree this block belongs to on this island, or null if it isn't part of one. */
	public static TreeType of(Island island, Block block) {
		for (TreeType type : values()) {
			if (type.island == island && type.contains(block)) return type;
		}
		return null;
	}
}
