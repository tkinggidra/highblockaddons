package ollie.highblock.features.foraging.levels;

/**
 * Foraging levels, also past the highest one of Hypixel. Up to 60 each level needs what Hypixel's own table says. Past
 * it every level needs more than the one before: 300,000 more up to 70, 400,000 more up to 80, and so on.
 */
final class ForagingLevels {
	/** XP for level 1, 2, 3 and so on, from Hypixel's public list of skills. */
	private static final long[] FIRST = {50, 125, 200, 300, 500, 750, 1_000, 1_500, 2_000, 3_500, 5_000, 7_500, 10_000, 15_000, 20_000, 30_000,
			50_000, 75_000, 100_000, 200_000, 300_000, 400_000, 500_000, 600_000, 700_000, 800_000, 900_000, 1_000_000, 1_100_000, 1_200_000,
			1_300_000, 1_400_000, 1_500_000, 1_600_000, 1_700_000, 1_800_000, 1_900_000, 2_000_000, 2_100_000, 2_200_000, 2_300_000, 2_400_000,
			2_500_000, 2_600_000, 2_750_000, 2_900_000, 3_100_000, 3_400_000, 3_700_000, 4_000_000};
	/** Hypixel's highest foraging level. Past it, the game counts the XP from there. */
	static final int HIGHEST = 57;

	/** Up to this level Hypixel has a table. Past it the steps are our own. */
	private static final int TABLE_END = 60;
	/** How much more each level needs than the one before. Every ten levels past the table this grows. */
	private static final long GROWTH = 300_000, GROWTH_EVERY_TEN = 100_000;

	/** @param into XP since that level, of the ones needed for the next */
	record Level(int level, long into, long needed) {
		long left() {
			return needed - into;
		}

		/** Such as 72.84. */
		double exact() {
			return level + (double) into / needed;
		}
	}

	private ForagingLevels() {
	}

	/** XP to get from the level before to this one. */
	static long step(int level) {
		long step = firstStep(Math.min(level, TABLE_END));
		for (int i = TABLE_END + 1; i <= level; i++) step += GROWTH + GROWTH_EVERY_TEN * ((i - TABLE_END - 1) / 10);
		return step;
	}

	/** The same growth for all levels past 50. That is right up to 60; versions before 1.0.0-rc3 used it for all. */
	private static long firstStep(int level) {
		return level <= FIRST.length ? FIRST[level - 1] : FIRST[FIRST.length - 1] + GROWTH * (level - FIRST.length);
	}

	/** The level that versions before 1.0.0-rc3 showed. Those didn't save it. */
	static int shownBefore(long xp) {
		int level = 0;
		for (long left = xp; left >= firstStep(level + 1); level++) left -= firstStep(level + 1);
		return level;
	}

	/** All XP it takes to reach a level. */
	static long total(int level) {
		long total = 0;
		for (int i = 1; i <= level; i++) total += step(i);
		return total;
	}

	static Level of(long xp) {
		int level = 0;
		long left = xp;
		while (left >= step(level + 1)) left -= step(++level);
		return new Level(level, left, step(level + 1));
	}

	/**
	 * All my XP, from what the game shows above the hotbar.
	 *
	 * @param into   XP since my level
	 * @param needed for the next level, or 0 at the highest one
	 * @return -1 if no level needs that much
	 */
	static long totalOf(long into, long needed) {
		if (needed == 0) return total(HIGHEST) + into;
		for (int level = 1; level <= HIGHEST; level++) if (step(level) == needed) return total(level - 1) + into;
		return -1;
	}
}
