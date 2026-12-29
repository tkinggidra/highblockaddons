package ollie.highblock.features.foraging.levels;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import ollie.highblock.features.foraging.TreeType;

/**
 * One number for how far I am with foraging. All its numbers are in this file.
 * <ul>
 * <li>Logs: the main part, without a limit. It is about time: a wood that comes in half as fast counts double.</li>
 * <li>Contest bests: the most logs of a wood that I collected in one contest, as part of a top pace.</li>
 * <li>Milestones: something for each wood whose tree gift milestones are all done.</li>
 * </ul>
 * My level isn't in it, as that comes from the same logs. Neither is my gear: a good best already needs it.
 */
final class ForagingWeight {
	/** Goes up with every change of the numbers or parts, as weights of two versions can't be compared. */
	static final int VERSION = 4;

	/** The woods that count. */
	static final List<TreeType> WOODS = List.of(TreeType.FIG, TreeType.MANGROVE, TreeType.HELIX);

	/**
	 * Logs for one point: as many as take equally long. Measured on 28 and 29 December with the same gear, chopping and
	 * walking: 1,059 figs, 48 mangroves (52,000 to 58,000) and 59 helix trees (38,000 to 46,000).
	 */
	private static final Map<TreeType, Double> LOGS = new EnumMap<>(Map.of(TreeType.FIG, 100_000.0, TreeType.MANGROVE, 55_000.0, TreeType.HELIX, 42_000.0));

	/**
	 * Logs in one contest of 20 minutes that give all the points. Estimates, as nobody keeps a list of records. My own bests
	 * (677,516, 294,148 and 257,934) with the most Fortune there is, about 21.8 logs per block, would be about 860,000, 400,000
	 * and 355,000. All the points take another 15 to 30% of speed on top of that.
	 */
	private static final Map<TreeType, Double> TOP_PACE = new EnumMap<>(Map.of(TreeType.FIG, 1_000_000.0, TreeType.MANGROVE, 500_000.0, TreeType.HELIX, 450_000.0));
	static final double BEST_POINTS = 100;
	static final double MILESTONE_POINTS = 10;

	/**
	 * @param logs       points for all my logs
	 * @param bests      points per wood, without those I don't know yet
	 * @param milestones the same
	 */
	record Score(double logs, Map<TreeType, Double> bests, Map<TreeType, Double> milestones) {
		double total() {
			return logs + sum(bests) + sum(milestones);
		}

		/** How many parts we could read. If it goes up, the weight does too, but I didn't earn that just now. */
		int known() {
			return bests.size() + milestones.size();
		}

		private static double sum(Map<TreeType, Double> points) {
			return points.values().stream().mapToDouble(Double::doubleValue).sum();
		}
	}

	private ForagingWeight() {
	}

	/** Whether its logs count. */
	static boolean counts(TreeType type) {
		return LOGS.containsKey(type);
	}

	/** Short enough for the panel: "open Fig collection" or "open 2 collections". /highblock weight says which ones. */
	static String toOpen(Map<TreeType, Double> logs) {
		String[] missing = missing(logs).split(", ");
		return missing.length == 1 ? "open " + missing[0] + " collection" : "open " + missing.length + " collections";
	}

	/** The woods we don't know yet, such as "fig, mangrove". */
	static String missing(Map<TreeType, Double> logs) {
		return WOODS.stream().filter(type -> !logs.containsKey(type)).map(ForagingWeight::name).collect(Collectors.joining(", "));
	}

	/**
	 * @param logs   all I have collected of each wood
	 * @param bests  the most logs in one contest
	 * @param maxed  whether all its milestones are done, or null if we don't know
	 * @return null if we don't know all the logs that count: then the number would be far off
	 */
	static Score of(Map<TreeType, Double> logs, Map<TreeType, Long> bests, Function<TreeType, Boolean> maxed) {
		if (!missing(logs).isEmpty()) return null;
		double points = 0;
		Map<TreeType, Double> best = new EnumMap<>(TreeType.class), milestones = new EnumMap<>(TreeType.class);
		for (TreeType type : WOODS) {
			points += logs.get(type) / LOGS.get(type);
			if (bests.containsKey(type)) best.put(type, best(type, bests.get(type)));
			Boolean done = maxed.apply(type);
			if (done != null) milestones.put(type, done ? MILESTONE_POINTS : 0);
		}
		return new Score(points, best, milestones);
	}

	static double best(TreeType type, long logs) {
		return Math.clamp(logs / TOP_PACE.get(type), 0, 1) * BEST_POINTS;
	}

	/** For /highblock weight. */
	static List<String> lines(Map<TreeType, Double> logs, Map<TreeType, Long> bests, Score score) {
		List<String> lines = new ArrayList<>();
		if (score == null) return List.of("Open the collection of " + missing(logs) + " first");
		lines.add(text("Total: %,.2f", score.total()));
		for (TreeType type : WOODS) {
			lines.add(text("%s logs: %,.2f (%,d logs)", type.displayName(), logs.get(type) / LOGS.get(type), Math.round(logs.get(type))));
		}
		for (TreeType type : WOODS) {
			lines.add(type.displayName() + " contest best: " + (score.bests().containsKey(type)
					? text("%,.2f of %,.0f (%,d logs, all points at %,.0f)", score.bests().get(type), BEST_POINTS, bests.get(type), TOP_PACE.get(type)) : "not read yet, open the menu of " + (type == TreeType.HELIX ? "Miria" : "Agatha")));
		}
		for (TreeType type : WOODS) {
			lines.add(type.displayName() + " milestones: " + (score.milestones().containsKey(type)
					? text("%,.0f of %,.0f", score.milestones().get(type), MILESTONE_POINTS) : "not read yet, open them at Swoop"));
		}
		return lines;
	}

	private static String name(TreeType type) {
		return type.displayName().toLowerCase(Locale.ROOT);
	}

	private static String text(String format, Object... values) {
		return String.format(Locale.ROOT, format, values);
	}
}
