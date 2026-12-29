package ollie.highblock.features.foraging.helpers;

import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import ollie.highblock.core.panel.PanelStyle;
import ollie.highblock.features.foraging.PanelLine;

/**
 * The boost of the beacon. The tab list says how much it gives me now. It doesn't say for how long, so that is a guess:
 * a tuned beacon helps for 20 minutes, from when we saw the message in chat.
 */
class BeaconBoost {
	private static final Pattern TUNED = Pattern.compile("(Moonglade|Torrhus) Beacon grants everyone on the island (\\+[\\d.]+) .*");
	private static final Pattern STACKS = Pattern.compile("(Moonglade|Torrhus) Beacon:\\s*(?:(\\d+) Stacks?)?.*");
	private static final Pattern FORTUNE = Pattern.compile("(\\+[\\d.]+)\\S* (?:Fig|Mangrove|Helix) Fortune");
	private static final long LASTS_MS = 20 * 60_000;

	private String said;
	private String saidFortune;
	private long until;
	/** From the tab list, or null if it says nothing about a beacon. */
	private Integer stacks;
	private String name;
	private String fortune;

	void onMessage(String line, long now) {
		Matcher tuned = TUNED.matcher(line);
		if (!tuned.matches()) return;
		said = tuned.group(1) + " Beacon";
		saidFortune = tuned.group(2);
		until = now + LASTS_MS;
	}

	void onTabList(List<String> lines) {
		stacks = null;
		fortune = null;
		for (String line : lines) {
			Matcher beacon = STACKS.matcher(line.strip()), gives = FORTUNE.matcher(line.strip());
			if (beacon.matches()) {
				name = beacon.group(1) + " Beacon";
				stacks = beacon.group(2) == null ? 0 : Integer.parseInt(beacon.group(2));
			} else if (gives.matches()) fortune = gives.group(1);
		}
	}

	/** Null if there is no boost. */
	PanelLine line(long now) {
		String left = now >= until ? "" : "~" + (until - now + 59_999) / 60_000 + "m";
		if (stacks == null) return left.isEmpty() ? null : new PanelLine(said, saidFortune + "  " + left, PanelStyle.FORTUNE);
		if (stacks == 0) return null;
		return new PanelLine(name + " x" + stacks, fortune == null ? left : (fortune + "  " + left).strip(), PanelStyle.FORTUNE);
	}
}
