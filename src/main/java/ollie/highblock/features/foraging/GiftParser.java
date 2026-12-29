package ollie.highblock.features.foraging;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import ollie.highblock.core.Moment;

/**
 * Collects the chat lines of a Tree Gift and reads them. Hypixel sends a gift as several messages:
 * <pre>
 * ▬▬▬▬▬▬▬▬
 *   TREE GIFT
 *   You helped cut 48.1% of the Fig Tree.
 *   +5 rewards gained! (hover)
 *   BONUS GIFT                 (only sometimes)
 *   Stretching Sticks (20%)
 *   A Phanpyre fell from the Tree!   (only sometimes, and also without BONUS GIFT)
 *   - Stretching Sticks              (the same drop again)
 *   - A wild Phanpyre appeared!
 * ▬▬▬▬▬▬▬▬
 * </pre>
 * Other messages use the ▬ line too, so a gift starts at "TREE GIFT" and the first ▬ line does nothing.
 */
public class GiftParser {
	/** The lines of one gift arrive together. If the end is still missing after this long, it isn't coming. */
	private static final long MAX_MS = 2000;

	private static final String NUMBER = "(\\d[\\d,]*(?:\\.\\d+)?)";
	private static final Pattern CUT = Pattern.compile("You helped cut " + NUMBER + "% of the (.+) Tree\\.?");
	private static final Pattern REWARD_COUNT = Pattern.compile("\\+(\\d[\\d,]*) rewards? gained!.*");
	private static final Pattern CHANCE = Pattern.compile("(.+) \\(" + NUMBER + "%\\)");
	static final Pattern MOB = Pattern.compile("An? .+ fell from the Tree!");
	private static final Pattern AMOUNT = Pattern.compile("(.+) x(\\d[\\d,.-]*)");

	/** The gift being read, or null between gifts. */
	private Moment start;
	private String treeName;
	private Double cutPercent;
	private Integer rewardCount;
	private boolean inBonus;
	private List<TreeGift.Reward> rewards;
	private List<TreeGift.Reward> bonusDrops;
	private List<String> rawLines;
	private List<String> rawHover;

	/** Takes the next chat line, with the popup of the message it came from. Returns a gift once one is complete. */
	public Optional<TreeGift> accept(String line, List<String> hover, Moment now) {
		String text = line.strip();
		if (text.equals("TREE GIFT")) {
			Optional<TreeGift> unfinished = finish();
			begin(now);
			rawLines.add(text);
			return unfinished;
		}
		if (start == null) return Optional.empty();
		if (text.startsWith("▬▬▬")) return finish();
		if (now.msSince(start) > MAX_MS) return finish();
		if (!text.isEmpty()) read(line, text, hover);
		return Optional.empty();
	}

	/** Whether every gift has this line, so it says nothing that the summary doesn't. */
	static boolean isStandardLine(String text) {
		return text.isEmpty() || text.equals("TREE GIFT") || text.equals("BONUS GIFT") || CUT.matcher(text).matches()
				|| REWARD_COUNT.matcher(text).matches();
	}

	/** Gives up on waiting for the closing line. What we did read is still a gift, so it is returned. */
	public Optional<TreeGift> expire(Moment now) {
		return start != null && now.msSince(start) > MAX_MS ? finish() : Optional.empty();
	}

	private void read(String line, String text, List<String> hover) {
		Matcher cut = CUT.matcher(text);
		Matcher count = REWARD_COUNT.matcher(text);
		// Gift lines are centred with spaces and normal chat isn't, so this keeps other chat out of the data.
		boolean centred = Character.isWhitespace(line.charAt(0));

		if (cut.matches()) {
			cutPercent = toDouble(cut.group(1));
			treeName = cut.group(2);
		} else if (count.matches()) {
			rewardCount = (int) toDouble(count.group(1));
			hover.forEach(reward -> rewards.add(parseReward(reward)));
		} else if (text.equals("BONUS GIFT")) {
			inBonus = true;
		} else if (inBonus && (centred || CHANCE.matcher(text).matches())) {
			// "- ..." repeats a drop or mob from a line above, and a mob isn't a drop. Those only go in rawLines.
			if (!text.startsWith("- ") && !MOB.matcher(text).matches()) bonusDrops.add(parseReward(text));
		} else if (!centred) {
			return;
		}
		rawLines.add(text);
		if (!rawHover.containsAll(hover)) rawHover.addAll(hover);
	}

	/** Takes the chance off the end first, then the amount. Whatever is left is the name. */
	static TreeGift.Reward parseReward(String text) {
		String name = text;
		Double chance = null;
		String amount = null;

		Matcher chanceMatch = CHANCE.matcher(name);
		if (chanceMatch.matches()) {
			name = chanceMatch.group(1);
			chance = toDouble(chanceMatch.group(2));
		}
		Matcher amountMatch = AMOUNT.matcher(name);
		if (amountMatch.matches()) {
			name = amountMatch.group(1);
			amount = amountMatch.group(2);
		}
		return new TreeGift.Reward(name, amount, chance);
	}

	/** Reads a number that may have thousands separators, such as "1,000". */
	static double toDouble(String number) {
		return Double.parseDouble(number.replace(",", ""));
	}

	private void begin(Moment now) {
		start = now;
		treeName = null;
		cutPercent = null;
		rewardCount = null;
		inBonus = false;
		rewards = new ArrayList<>();
		bonusDrops = new ArrayList<>();
		rawLines = new ArrayList<>();
		rawHover = new ArrayList<>();
	}

	private Optional<TreeGift> finish() {
		if (start == null) return Optional.empty();
		TreeGift gift = new TreeGift(start, treeName, cutPercent, rewardCount, rewards, bonusDrops, rawLines, rawHover);
		start = null;
		return Optional.of(gift);
	}
}
