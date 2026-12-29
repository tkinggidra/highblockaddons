package ollie.highblock.core;

import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * A version such as 1.0.0, or 1.0.0-rc4 for one that comes before 1.0.0. The parts are compared as numbers, so 1.10.0 is newer than
 * 1.9.0, and rc10 newer than rc4.
 *
 * @param before the part behind the "-", or "" if there is none
 */
public record Version(int major, int minor, int patch, String before) implements Comparable<Version> {
	private static final Pattern FORMAT = Pattern.compile("v?(\\d{1,6})\\.(\\d{1,6})(?:\\.(\\d{1,6}))?(?:-([0-9A-Za-z.-]{1,40}))?");
	/** Between a letter and a number, and at dots. */
	private static final String PARTS = "(?<=\\D)(?=\\d)|(?<=\\d)(?=\\D)|[.-]";

	/** Empty if it is written in some other way. */
	public static Optional<Version> parse(String text) {
		Matcher match = FORMAT.matcher(text.strip());
		if (!match.matches()) return Optional.empty();
		return Optional.of(new Version(Integer.parseInt(match.group(1)), Integer.parseInt(match.group(2)), match.group(3) == null ? 0 : Integer.parseInt(match.group(3)),
				match.group(4) == null ? "" : match.group(4)));
	}

	/** One to try out, before the real one. */
	public boolean isEarly() {
		return !before.isEmpty();
	}

	@Override
	public int compareTo(Version other) {
		if (major != other.major) return Integer.compare(major, other.major);
		if (minor != other.minor) return Integer.compare(minor, other.minor);
		if (patch != other.patch) return Integer.compare(patch, other.patch);
		if (isEarly() != other.isEarly()) return isEarly() ? -1 : 1;
		String[] mine = before.split(PARTS), theirs = other.before.split(PARTS);
		for (int i = 0; i < Math.min(mine.length, theirs.length); i++) {
			int order = compare(mine[i], theirs[i]);
			if (order != 0) return order;
		}
		return Integer.compare(mine.length, theirs.length);
	}

	private static int compare(String mine, String theirs) {
		boolean numbers = mine.matches("\\d{1,9}") && theirs.matches("\\d{1,9}");
		return numbers ? Integer.compare(Integer.parseInt(mine), Integer.parseInt(theirs)) : mine.compareToIgnoreCase(theirs);
	}

	@Override
	public String toString() {
		return major + "." + minor + "." + patch + (isEarly() ? "-" + before : "");
	}
}
