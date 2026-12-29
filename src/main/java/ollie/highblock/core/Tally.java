package ollie.highblock.core;

import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;

/** Trees and items counted so far, for one wood. */
public class Tally {
	/** One item. Each part is worth what it was when I got it; "open" is what nobody paid a price for back then. */
	public static class Count {
		/** Not whole for logs: one loose log is a 160th of an enchanted one. */
		private double amount;
		private final Map<PriceSource, Double> coins = new EnumMap<>(PriceSource.class);
		private final Map<PriceSource, Double> open = new EnumMap<>(PriceSource.class);

		private void add(double added, String name, PriceTable prices) {
			amount += added;
			for (PriceSource source : PriceSource.values()) {
				Price price = prices == null ? null : prices.price(name, source);
				if (price == null || price.asking()) {
					open.merge(source, added, Double::sum);
				} else {
					coins.merge(source, added * price.coins(), Double::sum);
				}
			}
		}

		/** Only whole ones. */
		public long amount() {
			return (long) Math.floor(amount + 1e-6);
		}

		/** @param priceNow used for the open part. If that is null too, only the rest counts */
		public Double coins(PriceSource source, Price priceNow) {
			Double fixed = coins.get(source);
			double left = open.getOrDefault(source, 0.0);
			if (left == 0 || priceNow == null) return fixed;
			return (fixed == null ? 0 : fixed) + left * priceNow.coins();
		}

		/** Whether part of coins() is only what sellers ask. */
		public boolean isAsking(PriceSource source, Price priceNow) {
			return priceNow != null && priceNow.asking() && open.getOrDefault(source, 0.0) != 0;
		}
	}

	private int trees;
	private final Map<String, Count> items = new HashMap<>();

	public void addTrees(int count) {
		trees += count;
	}

	/** @param prices to fix the item's worth at today's price, or null to always use the latest one */
	public void add(String itemName, double amount, PriceTable prices) {
		items.computeIfAbsent(itemName, name -> new Count()).add(amount, itemName, prices);
	}

	public int trees() {
		return trees;
	}

	public Map<String, Count> items() {
		return items;
	}
}
