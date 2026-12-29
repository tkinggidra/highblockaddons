package ollie.highblock.features.foraging.helpers;

import java.util.List;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Finds in a gift what I would not want to miss: a rare drop, or a mob from the tree. */
class RareAlerts {
	private static final Pattern MOB = Pattern.compile(".*?A (\\w+) fell from the Tree!.*");

	private RareAlerts() {
	}

	/** The mob that fell from the tree, if I want to know about it. */
	static Optional<String> mob(List<String> gift, MobAlert which) {
		return gift.stream().map(MOB::matcher).filter(Matcher::matches).map(mob -> mob.group(1)).filter(which::wants).findFirst();
	}
}
