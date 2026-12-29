package ollie.highblock.features.foraging;

import java.util.List;

import ollie.highblock.core.Moment;

/**
 * What one Tree Gift message said. A value is null when its line was missing or looked different than expected;
 * the raw lines are there to find out why.
 *
 * @param at       when the message arrived
 * @param treeName as Hypixel writes it, such as "Fig"
 * @param rawLines every line of the message, without colours
 * @param rawHover every line of the popup, without colours
 */
public record TreeGift(Moment at, String treeName, Double cutPercent, Integer rewardCount,
		List<Reward> rewards, List<Reward> bonusDrops, List<String> rawLines, List<String> rawHover) {

	/**
	 * One reward line, such as "Tender Wood x0-2" or "Signal Enhancer (0.4%)".
	 *
	 * @param amount        text, because it can be a range; null if the line has none
	 * @param chancePercent null if the line has none
	 */
	public record Reward(String name, String amount, Double chancePercent) {
	}
}
