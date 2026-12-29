package ollie.highblock.features.foraging.insights;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Function;

import ollie.highblock.features.foraging.PanelLine;
import ollie.highblock.features.foraging.TreeType;
import ollie.highblock.features.foraging.insights.Swoop.Gifts;

/** How far I am with Hypixel's milestones for tree gifts, each with more Sweep. */
public final class Milestones {
	private static final double NEAR = 0.9;

	private Milestones() {
	}

	/** @param gifts of a wood, or null if we don't know */
	public static List<String> lines(Function<TreeType, Gifts> gifts) {
		List<String> lines = new ArrayList<>();
		for (TreeType type : TreeType.values()) {
			if (!type.givesGifts()) continue;
			Gifts mine = gifts.apply(type);
			String text = mine == null ? "open its milestones at Swoop once"
					: mine.next() == 0 ? String.format(Locale.ROOT, "all done, %,d gifts", mine.count())
					: String.format(Locale.ROOT, "%,d of %,d gifts, %,d to go", mine.count(), mine.next(), mine.next() - mine.count());
			lines.add(type.displayName() + ": " + text);
		}
		return lines;
	}

	/** Such as "1,250 / 2,500 gifts", or only the gifts once there are no milestones left. */
	public static String progress(Gifts gifts) {
		return gifts.next() == 0 ? String.format(Locale.ROOT, "%,d gifts", gifts.count()) : String.format(Locale.ROOT, "%,d / %,d gifts", gifts.count(), gifts.next());
	}

	/** For the level panel, only when one is close. */
	public static List<PanelLine> near(Function<TreeType, Gifts> gifts) {
		List<PanelLine> lines = new ArrayList<>();
		for (TreeType type : TreeType.values()) {
			Gifts mine = type.givesGifts() ? gifts.apply(type) : null;
			if (mine == null || mine.next() == 0 || mine.count() < mine.next() * NEAR) continue;
			lines.add(new PanelLine(type.displayName() + " milestone", String.format(Locale.ROOT, "%,d / %,d", mine.count(), mine.next())));
		}
		return lines;
	}
}
