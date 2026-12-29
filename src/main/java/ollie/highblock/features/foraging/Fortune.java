package ollie.highblock.features.foraging;

import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Reads my fortune from the tab list. It is only there if I turned on those stats with Hypixel's /tablist. */
public final class Fortune {
	// \W* skips the symbol, whichever character that is.
	private static final Pattern LINE = Pattern.compile("\\W*(\\w+) Fortune: \\W*(\\d[\\d,]*(?:\\.\\d+)?).*");

	private Fortune() {
	}

	/** Foraging Fortune plus the wood's own. Null if one of the two isn't there: half of it would give a wrong number. */
	public static Double of(List<String> tabList, TreeType type) {
		Double foraging = null;
		Double own = null;
		for (String line : tabList) {
			Matcher matcher = LINE.matcher(line.strip());
			if (!matcher.matches()) continue;
			double value = GiftParser.toDouble(matcher.group(2));
			// The Starborn Temple has a line that looks the same, with the small part that it gives.
			if (matcher.group(1).equals("Foraging")) foraging = foraging == null ? value : Math.max(foraging, value);
			if (matcher.group(1).equals(type.displayName())) own = value;
		}
		return foraging == null || own == null ? null : Double.valueOf(foraging + own);
	}
}
