package ollie.highblock.features.foraging;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.LongSupplier;
import java.util.stream.Collectors;

import ollie.highblock.core.Moment;
import ollie.highblock.core.SessionClock;
import ollie.highblock.features.foraging.sessions.History;

import net.minecraft.network.chat.Component;

/** When I leave the foraging islands: one message with what this visit gave me. */
class SessionRecap {
	/** While changing lobby the island isn't known for a moment, and that isn't leaving. */
	private static final long AWAY_MS = 8_000;
	private static final int LEAST_TREES = 3;
	private static final String FORMAT = "{stars} <color:gray>Foraging done:</color> <gradient:tree><bold>{trees} trees</bold></gradient> <color:gray>in {time},</color>"
			+ " <gradient:coins><bold>{coins}</bold></gradient> <color:gray>({pace} TPM, {rate}/h)</color>";
	private static final String BETWEEN = "<color:gray>, {between} between trees</color>";
	private static final String DROPS = "\\n   <color:gray>Rare drops:</color> <color:gold>{drops}</color>";

	/** Gets every visit that was long enough. */
	interface Saver {
		void save(int trees, long choppedMs, long betweenMs, double coins, List<String> drops);
	}

	private final Saver saver;
	private final Consumer<Component> chat;
	private final LongSupplier pauseAfterMs;
	private SessionClock clock;
	private int trees;
	/** Up to the last tree, so the way out doesn't count. */
	private long choppedMs;
	/** Getting from tree to tree. */
	private long betweenMs;
	private double coins;
	private final Map<String, Integer> rareDrops = new LinkedHashMap<>();
	private Moment awaySince;

	SessionRecap(Consumer<Component> chat, Saver saver, LongSupplier pauseAfterMs) {
		this.saver = saver;
		this.chat = chat;
		this.pauseAfterMs = pauseAfterMs;
		clock = new SessionClock(pauseAfterMs);
	}

	void onHit(Moment now) {
		clock.hit(now);
	}

	/**
	 * @param wayMs how long I needed to get to it
	 * @param rare  the names of its rare drops
	 */
	void onTree(double worth, long wayMs, List<String> rare, Moment now) {
		trees++;
		choppedMs = clock.elapsedMs(now);
		betweenMs += wayMs;
		coins += worth;
		rare.forEach(name -> rareDrops.merge(name, 1, Integer::sum));
	}

	/**
	 * Call every tick.
	 *
	 * @param canTell    whether I'm in a world, so there is a chat to write in
	 * @param onIsland   whether I'm on a foraging island
	 * @param wanted     whether to show it at all
	 * @param between    whether to say how much time went by between trees
	 */
	void tick(boolean canTell, boolean onIsland, boolean wanted, boolean between, Moment now) {
		if (onIsland || !canTell) {
			awaySince = null;
			return;
		}
		if (awaySince == null) awaySince = now;
		if (now.msSince(awaySince) < AWAY_MS || trees == 0) return;
		if (wanted && trees >= LEAST_TREES) recap(between).forEach(chat);
		finish();
	}

	/** Also when the game closes. */
	void finish() {
		if (trees >= LEAST_TREES) saver.save(trees, choppedMs, betweenMs, coins, rareDrops.entrySet().stream().flatMap(drop -> Collections.nCopies(drop.getValue(), drop.getKey()).stream()).toList());
		clock = new SessionClock(pauseAfterMs);
		trees = 0;
		coins = 0;
		betweenMs = 0;
		rareDrops.clear();
	}

	private List<Component> recap(boolean between) {
		long ms = Math.max(1, choppedMs);
		Map<String, String> values = Map.of("stars", "»", "trees", String.format(Locale.ROOT, "%,d", trees), "time", TrackerPanel.time(ms),
				"coins", TrackerPanel.coins(coins), "pace", String.format(Locale.ROOT, "%.1f", trees * 60_000.0 / ms),
				"rate", TrackerPanel.coins(coins * 3_600_000 / ms),
				"between", History.percent(betweenMs, ms),
				"drops", rareDrops.entrySet().stream().map(drop -> drop.getKey() + (drop.getValue() > 1 ? " x" + drop.getValue() : "")).collect(Collectors.joining(", ")));
		String format = FORMAT + (between && betweenMs > 0 ? BETWEEN : "") + (rareDrops.isEmpty() ? "" : DROPS);
		return GiftFormat.render(format,
				name -> values.containsKey(name) ? GiftFormat.letters(values.get(name), null, false) : null,
				color -> switch (color) {
					case "tree" -> List.of(0xC8F07A, 0x45C95A);
					case "coins", "gold" -> List.of(0xFFE05A, 0xFFAA1F).subList(0, color.equals("gold") ? 1 : 2);
					case "gray" -> List.of(0xAAAAAA);
					default -> null;
				});
	}
}
