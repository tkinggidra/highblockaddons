package ollie.highblock.features.foraging;

import java.util.Arrays;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Items we know something extra about. Logs aren't here: those belong to their TreeType. An item from a gift that is
 * missing here still shows up, just in white and under rare drops. The bazaar price is found by name if there is one.
 * How each item looks is in assets/highblock/icons.json, under the same name.
 */
public enum GameItem {
	FOREST_ESSENCE("Forest Essence", "ESSENCE_FOREST", Rarity.UNCOMMON, Group.GIFT_ITEMS),
	TENDER_WOOD("Tender Wood", "TENDER_WOOD", Rarity.UNCOMMON, Group.GIFT_ITEMS),
	VINESAP("Vinesap", "VINESAP", Rarity.UNCOMMON, Group.GIFT_ITEMS),
	DEEP_ROOT("Deep Root", "DEEP_ROOT", Rarity.UNCOMMON, Group.GIFT_ITEMS),
	STRETCHING_STICKS("Stretching Sticks", "STRETCHING_STICKS", Rarity.UNCOMMON, Group.GIFT_ITEMS),
	SWEEP_BOOSTER("Common Sweep Booster", "SWEEP_BOOSTER", Rarity.COMMON, Group.RARE_DROPS),
	WISDOM_BOOSTER("Common Foraging Wisdom Booster", "FORAGING_WISDOM_BOOSTER", Rarity.COMMON, Group.RARE_DROPS),
	FIRST_IMPRESSION("Enchanted Book (First Impression I)", "ENCHANTMENT_ULTIMATE_FIRST_IMPRESSION_1", Rarity.COMMON, Group.RARE_DROPS),
	MISSILE("Enchanted Book (Missile I)", "ENCHANTMENT_ULTIMATE_MISSILE_1", Rarity.COMMON, Group.RARE_DROPS),
	KARMA("Enchanted Book (Karma I)", "ENCHANTMENT_KARMA_1", Rarity.COMMON, Group.RARE_DROPS),
	SIGNAL_ENHANCER("Signal Enhancer", "SIGNAL_ENHANCER", Rarity.LEGENDARY, Group.RARE_DROPS),
	TREE_THE_FISH("Tree the Fish", "TREE_THE_FISH", Rarity.SPECIAL, Group.RARE_DROPS),
	HUMMINGBIRD_SHARD("Hummingbird Shard", "SHARD_HUMMINGBIRD", Rarity.RARE, Group.RARE_DROPS),
	CHAMELEON_SHARD("Chameleon Shard", "SHARD_CHAMELEON", Rarity.LEGENDARY, Group.RARE_DROPS),
	WHITE_RUNE("Fading White Rune I", "AXE_FADING_WHITE_RUNE;1", Rarity.COMMON, Group.RARE_DROPS),
	GREEN_RUNE("Fading Green Rune I", "AXE_FADING_GREEN_RUNE;1", Rarity.UNCOMMON, Group.RARE_DROPS),
	BLUE_RUNE("Fading Blue Rune I", "AXE_FADING_BLUE_RUNE;1", Rarity.RARE, Group.RARE_DROPS),
	GROWTH_BOOST("Epic Foraging Growth Boost", "PET_ITEM_FORAGING_SKILL_BOOST_EPIC", Rarity.EPIC, Group.RARE_DROPS),
	FORESTS_FAVOR("Forest's Favor", "FORESTS_FAVOR", Rarity.LEGENDARY, Group.RARE_DROPS),
	MANGO_DYE("Mango Dye", "DYE_MANGO", Rarity.LEGENDARY, Group.RARE_DROPS);

	/** The colours are those of SkyBlock itself. */
	public enum Rarity {
		COMMON(0xFFFFFF), UNCOMMON(0x55FF55), RARE(0x5555FF), EPIC(0xAA00AA), LEGENDARY(0xFFAA00), SPECIAL(0xFF5555);

		private final int color;

		Rarity(int color) {
			this.color = color;
		}

		public int color() {
			return color;
		}

		/** Such as "Legendary". */
		@Override
		public String toString() {
			return name().charAt(0) + name().substring(1).toLowerCase(Locale.ROOT);
		}
	}

	/** Which line it goes in when the panel is grouped. */
	public enum Group { GIFT_ITEMS, RARE_DROPS }

	private final String displayName;
	private final String hypixelId;
	private final Rarity rarity;
	private final Group group;

	GameItem(String displayName, String hypixelId, Rarity rarity, Group group) {
		this.displayName = displayName;
		this.hypixelId = hypixelId;
		this.rarity = rarity;
		this.group = group;
	}

	/** Returns null for an item that isn't listed. */
	public static GameItem fromName(String name) {
		for (GameItem item : values()) {
			// Runes have a symbol in front: "◆ Fading White Rune I".
			if (name.equals(item.displayName) || name.equals("◆ " + item.displayName)) return item;
		}
		return null;
	}

	/** Item name to Hypixel ID, for all of them. */
	public static Map<String, String> ids() {
		return Arrays.stream(values()).collect(Collectors.toMap(GameItem::displayName, GameItem::hypixelId));
	}

	public String displayName() {
		return displayName;
	}

	public String hypixelId() {
		return hypixelId;
	}

	public Rarity rarity() {
		return rarity;
	}

	public Group group() {
		return group;
	}
}
