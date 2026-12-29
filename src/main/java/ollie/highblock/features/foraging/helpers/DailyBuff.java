package ollie.highblock.features.foraging.helpers;

import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** The buffs that Heart of the Forest perks give me on this SkyBlock day, each from two lines in chat. */
class DailyBuff {
	private static final Pattern CHANGED = Pattern.compile("New day! Your (\\w+) buff changed!");
	private static final Pattern NEW = Pattern.compile("New buff: (?:Gain )?(.+?)\\.?");

	/** By perk. */
	private final Map<String, String> buffs = new TreeMap<>();
	/** The perk whose buff comes next. */
	private String perk;

	/** @return whether a buff changed */
	boolean onMessage(String line) {
		Matcher changed = CHANGED.matcher(line);
		if (changed.matches()) {
			perk = changed.group(1);
			buffs.remove(perk);
			return false;
		}
		Matcher buff = NEW.matcher(line);
		if (perk == null || !buff.matches()) return false;
		buffs.put(perk, buff.group(1));
		perk = null;
		return true;
	}

	/** Such as "Lottery: +50 Fig Fortune". */
	List<String> lines() {
		return buffs.entrySet().stream().map(buff -> buff.getKey() + ": " + buff.getValue()).toList();
	}

	/** Another profile has its own. */
	void clear() {
		perk = null;
		buffs.clear();
	}
}
