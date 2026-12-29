package ollie.highblock.features.foraging;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import ollie.highblock.core.Moment;
import ollie.highblock.core.Price;
import ollie.highblock.core.PriceTable;
import ollie.highblock.core.Tally;

/**
 * What the panel shows at one moment, worked out and ready to draw.
 *
 * @param elapsedMs      of the session
 * @param rate           coins per tree for the total, coins per hour for the session. Null if there is nothing to divide
 * @param rows           those that fit, and one for all others so that it still adds up to the profit
 * @param allRows        also those that don't fit
 * @param pricesAreOld   the prices are from a while ago, since Hypixel can't be reached
 */
public record PanelData(boolean session, int trees, long elapsedMs, double treesPerMinute, boolean paused, Double rate,
		List<Row> rows, List<Row> allRows, double profit, boolean pricesAreOld) {
	public static final String REST = "Everything else";
	static final long OLD_PRICES_MS = 15 * 60 * 1000;
	/** Coins per hour jumps around too much before this. */
	private static final long MIN_RATE_MS = 10 * 1000;

	/**
	 * @param icon   name of the item to draw, or null
	 * @param amount null if it makes no sense for this row
	 * @param coins  null if there is no price
	 * @param asking whether part of the coins is only what sellers ask
	 */
	public record Row(String label, String icon, GameItem.Rarity rarity, Long amount, Double coins, boolean asking) {
	}

	/** One item of one wood. */
	private record Entry(TreeType wood, String name, Long amount, Double coins, boolean asking) {
		boolean isLog() {
			return name.equals(wood.enchantedLogName());
		}
	}

	/** @param prices the latest, or null if there are none */
	public static PanelData of(Tracker tracker, PriceTable prices, PanelSettings settings, Moment now) {
		int trees = 0;
		List<Entry> entries = new ArrayList<>();
		Map<TreeType, Tally> tallies = settings.session() ? tracker.session() : tracker.total();
		for (Map.Entry<TreeType, Tally> tally : tallies.entrySet()) {
			TreeType wood = tally.getKey();
			if (settings.wood() != null && settings.wood() != wood) continue;
			trees += tally.getValue().trees();
			tally.getValue().items().forEach((name, count) -> {
				Price price = prices == null ? null : prices.price(name, settings.prices());
				entries.add(new Entry(wood, name, count.amount(), count.coins(settings.prices(), price),
						count.isAsking(settings.prices(), price)));
			});
			// Shown without a number, so I know they are missing.
			if (tracker.isWaitingForLogs(wood) && !tally.getValue().items().containsKey(wood.enchantedLogName())) {
				entries.add(new Entry(wood, wood.enchantedLogName(), null, null, false));
			}
		}

		double profit = entries.stream().filter(entry -> entry.coins() != null).mapToDouble(Entry::coins).sum();
		List<Row> rows = new ArrayList<>(settings.grouped() ? grouped(entries) : separate(entries));
		// Less than one enchanted log so far.
		rows.removeIf(row -> row.amount() != null && row.amount() <= 0);
		rows.sort(Comparator.comparing(Row::coins, Comparator.nullsFirst(Comparator.naturalOrder())).reversed()
				.thenComparing(Row::label));

		long elapsed = tracker.clock().elapsedMs(now);
		Double rate = null;
		if (settings.session() && elapsed >= MIN_RATE_MS) rate = profit * 3_600_000 / elapsed;
		if (!settings.session() && trees > 0) rate = profit / trees;

		boolean old = prices != null && now.epochMs() - prices.updatedMs() > OLD_PRICES_MS;
		return new PanelData(settings.session(), trees, elapsed, tracker.clock().treesPerMinute(now), tracker.clock().isPaused(now),
				rate, limit(rows, settings.rows()), List.copyOf(rows), profit, old);
	}

	private static List<Row> separate(List<Entry> entries) {
		// The same gift item can come from several woods.
		Map<String, Row> rows = new HashMap<>();
		for (Entry entry : entries) {
			rows.merge(entry.name(), new Row(entry.name(), entry.name(), rarity(entry), entry.amount(), entry.coins(), entry.asking()),
					(a, b) -> new Row(a.label(), a.icon(), a.rarity(), a.amount() + b.amount(), add(a.coins(), b.coins()),
							a.asking() || b.asking()));
		}
		return List.copyOf(rows.values());
	}

	private static List<Row> grouped(List<Entry> entries) {
		Map<String, Row> rows = new HashMap<>();
		for (Entry entry : entries) {
			Row row;
			if (entry.isLog()) {
				row = new Row(entry.name(), entry.name(), GameItem.Rarity.UNCOMMON, entry.amount(), entry.coins(), entry.asking());
			} else {
				GameItem item = GameItem.fromName(entry.name());
				boolean common = item != null && item.group() == GameItem.Group.GIFT_ITEMS;
				row = common ? new Row("Gift Items", GameItem.TENDER_WOOD.displayName(), GameItem.Rarity.UNCOMMON, null, entry.coins(), entry.asking())
						: new Row("Rare Drops", GameItem.SWEEP_BOOSTER.displayName(), GameItem.Rarity.LEGENDARY, null, entry.coins(), entry.asking());
			}
			rows.merge(row.label(), row, (a, b) -> new Row(a.label(), a.icon(), a.rarity(),
					a.amount() == null ? null : Long.valueOf(a.amount() + b.amount()), add(a.coins(), b.coins()), a.asking() || b.asking()));
		}
		return List.copyOf(rows.values());
	}

	private static GameItem.Rarity rarity(Entry entry) {
		if (entry.isLog()) return GameItem.Rarity.UNCOMMON;
		GameItem item = GameItem.fromName(entry.name());
		return item == null ? GameItem.Rarity.COMMON : item.rarity();
	}

	private static List<Row> limit(List<Row> rows, int max) {
		if (rows.size() <= max) return List.copyOf(rows);
		List<Row> limited = new ArrayList<>(rows.subList(0, max));
		Row rest = new Row(REST, null, GameItem.Rarity.COMMON, null, null, false);
		for (Row row : rows.subList(max, rows.size())) {
			rest = new Row(REST, null, rest.rarity(), null, add(rest.coins(), row.coins()), rest.asking() || row.asking());
		}
		limited.add(rest);
		return List.copyOf(limited);
	}

	/** Null means unknown, and then only the other one counts. */
	private static Double add(Double a, Double b) {
		if (a == null) return b;
		return b == null ? a : Double.valueOf(a + b);
	}
}
