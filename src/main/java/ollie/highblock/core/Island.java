package ollie.highblock.core;

import java.util.Collection;

/** The islands we log trees on. */
public enum Island {
	MOONGLADE_MARSH("Moonglade Marsh"),
	TORRHUS_CANYON("Torrhus Canyon"),
	THE_PARK("The Park");

	private static final String AREA_PREFIX = "Area: ";
	private static final String DUNGEON_PREFIX = "Dungeon: ";

	/** The name as the tab list shows it. */
	private final String displayName;

	Island(String displayName) {
		this.displayName = displayName;
	}

	/** The name used in trees.json. */
	public String key() {
		return displayName.toLowerCase(java.util.Locale.ROOT);
	}

	/** Whether the tab list says where I am at all. In a dungeon it says so in another way. */
	public static boolean saysArea(Collection<String> lines) {
		return lines.stream().map(String::strip).anyMatch(line -> line.startsWith(AREA_PREFIX) || line.startsWith(DUNGEON_PREFIX));
	}

	/** Finds the "Area: ..." line of the tab list. Returns null on any island we don't log. */
	public static Island fromTabList(Collection<String> lines) {
		for (String line : lines) {
			String trimmed = line.strip();
			if (!trimmed.startsWith(AREA_PREFIX)) continue;

			String area = trimmed.substring(AREA_PREFIX.length()).strip();
			for (Island island : values()) {
				if (island.displayName.equals(area)) return island;
			}
		}
		return null;
	}
}
