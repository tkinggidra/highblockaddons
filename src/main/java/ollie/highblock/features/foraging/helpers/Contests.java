package ollie.highblock.features.foraging.helpers;

import java.util.List;
import java.util.Locale;

/** The Starlyn contests: one every SkyBlock day, which is 20 minutes. */
class Contests {
	/** @param points from how many points on */
	private record Bracket(String name, int points) {
	}

	record Next(String name, int missing) {
	}

	private static final List<Bracket> AGATHA = List.of(new Bracket("COMMON", 25), new Bracket("UNCOMMON", 250), new Bracket("RARE", 1_000), new Bracket("EPIC", 2_000),
			new Bracket("LEGENDARY", 3_000), new Bracket("MYTHIC", 5_000), new Bracket("DIVINE", 8_000), new Bracket("SPECIAL", 12_000));
	private static final List<Bracket> MIRIA = List.of(new Bracket("COMMON", 50), new Bracket("UNCOMMON", 250), new Bracket("RARE", 1_000), new Bracket("EPIC", 2_500),
			new Bracket("LEGENDARY", 5_000), new Bracket("MYTHIC", 10_000), new Bracket("DIVINE", 15_000), new Bracket("SPECIAL", 20_000));

	private static final long DAY_MS = 20 * 60_000;
	/** They all ended 14 minutes and 34 seconds into a real 20 minutes, in every one of my logs. */
	private static final long ENDS_AT_MS = 14 * 60_000 + 34_000;
	private static final long SHOW_MS = 5 * 60_000;

	private Contests() {
	}

	static long leftMs(long now) {
		return Math.floorMod(ENDS_AT_MS - now, DAY_MS);
	}

	/** "4:12", or null if the end is still far away. */
	static String countdown(long now) {
		long left = leftMs(now);
		return left > SHOW_MS ? null : String.format(Locale.ROOT, "%d:%02d", left / 60_000, left / 1000 % 60);
	}

	/** What comes after a bracket, such as "Special", if I am this many points above that one. Null if there is nothing. */
	static Next above(String sister, String bracket, int over) {
		List<Bracket> all = brackets(sister);
		for (int i = 0; i + 1 < all.size(); i++) {
			if (!all.get(i).name().equalsIgnoreCase(bracket)) continue;
			String next = all.get(i + 1).name();
			return new Next(next.charAt(0) + next.substring(1).toLowerCase(Locale.ROOT), all.get(i + 1).points() - all.get(i).points() - over);
		}
		return null;
	}

	private static List<Bracket> brackets(String sister) {
		return sister.equals("Miria") ? MIRIA : AGATHA;
	}

	/** Such as "538 short of EPIC", or null if there is nothing above it. */
	static String next(String sister, int points) {
		return brackets(sister).stream().filter(bracket -> bracket.points() > points).findFirst()
				.map(bracket -> String.format(Locale.ROOT, "%,d short of %s", bracket.points() - points, bracket.name())).orElse(null);
	}
}
