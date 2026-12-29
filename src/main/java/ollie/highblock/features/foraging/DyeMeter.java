package ollie.highblock.features.foraging;

import java.util.EnumMap;
import java.util.Locale;
import java.util.Map;

/**
 * How many trees since my last Mango Dye, and how likely one was by now. An estimate: the odds are from the wiki
 * (hypixelskyblock.minecraft.wiki/w/Mango_Dye), and it doesn't know when Vincent raised them.
 */
class DyeMeter {
	static final String DYE = "Mango Dye";
	/** Per Tree Gift. The size of the tree and fortune change nothing. */
	private static final Map<TreeType, Double> CHANCES = Map.of(TreeType.FIG, 1 / 1_000_000.0, TreeType.MANGROVE, 1 / 500_000.0, TreeType.HELIX, 1 / 100_000.0);

	private final Map<TreeType, Integer> trees = new EnumMap<>(TreeType.class);

	void add(TreeType type, int count) {
		trees.merge(type, count, Integer::sum);
	}

	/** I got one, so it starts over. */
	void found() {
		trees.clear();
	}

	int trees() {
		return trees.values().stream().mapToInt(Integer::intValue).sum();
	}

	/** With a ~, since it is an estimate. */
	static String text(double chance) {
		return chance < 0.0001 ? "<0.01%" : String.format(Locale.ROOT, chance < 0.01 ? "~%.2f%%" : "~%.1f%%", chance * 100);
	}

	/** From 0 to 1: how many players out of all would have one after these trees. */
	double chanceSoFar() {
		double none = 1;
		for (Map.Entry<TreeType, Integer> wood : trees.entrySet()) none *= Math.pow(1 - CHANCES.get(wood.getKey()), wood.getValue());
		return 1 - none;
	}
}
