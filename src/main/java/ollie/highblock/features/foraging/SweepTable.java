package ollie.highblock.features.foraging;

import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * How many logs a hit takes, from my Sweep. Hypixel's own numbers, as Swoop's menus list them. A tree gets less tough while I cut it,
 * and every point less counts like a point of Sweep more. That was right for all of my 14,034 recorded hits. Those had 760 to 1,140 Sweep.
 */
public final class SweepTable {
	/** The menus give the extra Sweep for each next log until these. */
	private static final int[] UNTIL = {3, 6, 9, 12, 15, 20};
	private static final int MOST = 20;
	// \W* skips the symbol, whichever character that is.
	private static final Pattern STAT = Pattern.compile("Sweep: \\W*(\\d[\\d,]*(?:\\.\\d+)?)");

	private SweepTable() {
	}

	/** Of a whole tree. Branches of figs and mangroves have half of it. */
	public static int toughness(TreeType type) {
		return switch (type) {
			case FIG -> 10;
			case MANGROVE -> 50;
			default -> 150;
		};
	}

	private static int first(TreeType type) {
		return type == TreeType.FIG ? 7 : toughness(type);
	}

	private static int[] steps(TreeType type) {
		return switch (type) {
			case FIG -> new int[] {2, 5, 8, 12, 16, 20};
			case MANGROVE -> new int[] {5, 15, 25, 50, 75, 100};
			default -> new int[] {10, 30, 60, 100, 150, 200};
		};
	}

	/** Without a throw or the wrong order: those take half. 0 if it is too little for even one. */
	public static int logs(TreeType type, double sweep, double toughnessNow) {
		double mine = sweep + toughness(type) - toughnessNow;
		int logs = 0;
		for (int needed = first(type); logs < MOST && needed <= mine; needed += step(type, logs + 1)) logs++;
		return logs;
	}

	/** The extra Sweep for this log, such as the second. */
	private static int step(TreeType type, int log) {
		int[] steps = steps(type);
		for (int i = 0; i < UNTIL.length; i++) if (log <= UNTIL[i]) return steps[i];
		return steps[steps.length - 1];
	}

	/** My Sweep in the tab list, or null. For one kind of tree it can be more, never less. */
	static Double inTabList(List<String> lines) {
		for (String line : lines) {
			Matcher stat = STAT.matcher(line.strip());
			if (stat.matches()) return Double.valueOf(stat.group(1).replace(",", ""));
		}
		return null;
	}
}
