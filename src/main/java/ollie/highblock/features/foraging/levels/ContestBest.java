package ollie.highblock.features.foraging.levels;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

import ollie.highblock.features.foraging.TreeType;

/**
 * The most logs that I collected in one contest. The menus of Agatha and Miria say it, and chat when I beat it.
 * Both lines start at the front, so nobody can fake them in chat.
 */
record ContestBest(TreeType type, long logs) {
	/** After the contest. */
	private static final Pattern NEW = Pattern.compile("PERSONAL BEST: You increased your (.+) Collection by ([\\d,]+) during the contest!.*");
	/** During it: what the best was until then. */
	private static final Pattern OLD = Pattern.compile("\\[NPC] (?:Agatha|Miria): PERSONAL BEST! You've surpassed your previous record of ([\\d,]+) (.+) logs collected in my Contest!");

	/** In the menus of Agatha and Miria. */
	private static final Pattern MENU = Pattern.compile("(\\w+) Personal Best: ([\\d,]+) Logs");

	/** @param line of the item "Personal Bests". Null if it is something else */
	static ContestBest fromMenu(String line) {
		Matcher best = MENU.matcher(line.strip());
		return best.matches() ? of(best.group(1), best.group(2)) : null;
	}

	/** @param text without colours. Null if it is something else */
	static ContestBest read(String text) {
		Matcher now = NEW.matcher(text.strip()), before = OLD.matcher(text.strip());
		if (now.matches()) return of(now.group(1), now.group(2));
		return before.matches() ? of(before.group(2), before.group(1)) : null;
	}

	private static ContestBest of(String wood, String logs) {
		TreeType type = TreeType.fromName(wood);
		return type == null ? null : new ContestBest(type, Long.parseLong(logs.replace(",", "")));
	}
}
