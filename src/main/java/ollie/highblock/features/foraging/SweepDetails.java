package ollie.highblock.features.foraging;

import java.util.List;

import ollie.highblock.core.Moment;

/**
 * One "Sweep Details" message: how strong a hit or throw was.
 *
 * @param logs      logs before penalties
 * @param penalties in the order Hypixel listed them. Filled in after creation, as each one is its own chat line
 */
public record SweepDetails(Moment at, String treeName, double sweep, double toughness, double logs, List<Penalty> penalties) {
	/**
	 * @param logs logs that are left after this penalty
	 * @param text the whole line, including any advice Hypixel adds
	 */
	public record Penalty(String name, double percent, double logs, String text) {
	}

	public boolean isAxeThrow() {
		return penalties.stream().anyMatch(penalty -> penalty.name().equalsIgnoreCase("Axe throw"));
	}
}
