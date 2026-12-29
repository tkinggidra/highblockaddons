package ollie.highblock.core.imports;

import java.util.Map;

/**
 * Counts taken over from another mod, for one profile.
 *
 * @param source         such as "SkyHanni 9.7.0"
 * @param importedMs     when I imported it, in ms since 1970
 * @param countedUntilMs when the other mod saved its counts. Everything later has to come from our own files
 * @param groups         the counts for each group. For foraging a group is a wood
 */
public record Snapshot(String profile, String source, long importedMs, long countedUntilMs, Map<String, Counts> groups) {
	/**
	 * @param count of the group itself, such as trees
	 * @param items item name to amount
	 * @param other what we don't have a name for, by the other mod's ID. Not shown, only kept
	 */
	public record Counts(int count, Map<String, Long> items, Map<String, Long> other) {
	}
}
