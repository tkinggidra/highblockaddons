package ollie.highblock.core;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

/**
 * All prices at one moment. Never changes after it is made, so the download thread can safely hand it to the game.
 *
 * @param updatedMs when Hypixel last updated the bazaar, in ms since 1970
 * @param ids       item name to Hypixel ID
 * @param auctions  the cheapest auction of each item. A level is part of the ID, as in "AXE_FADING_BLUE_RUNE;1"
 * @param sold     what items without a bazaar price were sold for
 */
public record PriceTable(long updatedMs, Map<String, Double> instantSell, Map<String, Double> instantBuy,
		Map<String, Double> npcSell, Map<String, String> ids, Map<String, Double> auctions, Map<String, SoldPrice> sold) {
	public PriceTable {
		if (auctions == null) auctions = Map.of(); // A file from before 0.0.6.
		if (sold == null) sold = Map.of(); // And before 0.0.7.
	}

	/** Reads Hypixel's two answers. Throws a RuntimeException if they don't look as expected. */
	public static PriceTable parse(JsonObject bazaar, JsonObject items) {
		Map<String, Double> sell = new HashMap<>();
		Map<String, Double> buy = new HashMap<>();
		Map<String, Double> npc = new HashMap<>();
		Map<String, String> ids = new HashMap<>();
		for (Map.Entry<String, JsonElement> product : bazaar.getAsJsonObject("products").entrySet()) {
			JsonObject json = product.getValue().getAsJsonObject();
			// Named from the other side: "sell_summary" is the list you sell to, so the buy orders, best one first.
			putFirstPrice(sell, product.getKey(), json.getAsJsonArray("sell_summary"));
			putFirstPrice(buy, product.getKey(), json.getAsJsonArray("buy_summary"));
		}
		for (JsonElement element : items.getAsJsonArray("items")) {
			JsonObject item = element.getAsJsonObject();
			String id = item.get("id").getAsString();
			// A few names are used twice. Then we want the one that is on the bazaar.
			ids.merge(item.get("name").getAsString(), id, (old, other) -> sell.containsKey(old) ? old : other);
			if (item.has("npc_sell_price")) npc.put(id, item.get("npc_sell_price").getAsDouble());
		}
		return new PriceTable(bazaar.get("lastUpdated").getAsLong(), sell, buy, npc, ids, Map.of(), Map.of());
	}

	private static void putFirstPrice(Map<String, Double> prices, String id, JsonArray orders) {
		if (!orders.isEmpty()) prices.put(id, orders.get(0).getAsJsonObject().get("pricePerUnit").getAsDouble());
	}

	/** Reads the auction site's answer: one object of ID to coins. */
	public static Map<String, Double> parseAuctions(JsonObject json) {
		Map<String, Double> prices = new HashMap<>();
		json.entrySet().forEach(entry -> prices.put(entry.getKey(), entry.getValue().getAsDouble()));
		return prices;
	}

	public PriceTable withAuctions(Map<String, Double> newAuctions) {
		return new PriceTable(updatedMs, instantSell, instantBuy, npcSell, ids, newAuctions, sold);
	}

	public PriceTable withSold(Map<String, SoldPrice> newSold) {
		return new PriceTable(updatedMs, instantSell, instantBuy, npcSell, ids, auctions, newSold);
	}

	public boolean isOnBazaar(String id) {
		return paid(instantSell.get(id)) != null || paid(instantBuy.get(id)) != null;
	}

	/** @param known names whose ID we are sure of. They win from Hypixel's list */
	public PriceTable withIds(Map<String, String> known) {
		Map<String, String> all = new HashMap<>(ids);
		all.putAll(known);
		return new PriceTable(updatedMs, instantSell, instantBuy, npcSell, all, auctions, sold);
	}

	/** The price of one item, or null if it has none. */
	public Price price(String itemName, PriceSource chosen) {
		// Unknown names are found here too: "Fig Log" is FIG_LOG.
		String id = ids.getOrDefault(itemName, itemName.toUpperCase(Locale.ROOT).replace(' ', '_'));
		// Asked in this order. For a new place to get prices from, add it here.
		for (PriceLookup lookup : List.<PriceLookup>of(this::bazaar, this::soldOnAuction, this::auction, this::npc)) {
			Price price = lookup.find(id, chosen);
			if (price != null) return price;
		}
		return null;
	}

	private Price bazaar(String id, PriceSource chosen) {
		return switch (chosen) {
			case INSTANT_SELL -> paid(instantSell.get(id));
			case INSTANT_BUY -> paid(instantBuy.get(id));
			case NPC_SELL -> null;
		};
	}

	private Price soldOnAuction(String id, PriceSource chosen) {
		SoldPrice price = sold.get(id);
		if (chosen == PriceSource.NPC_SELL || price == null || price.median() == null) return null;
		return beatsNpc(id, price.median()) ? new Price(price.median(), false) : null;
	}

	private Price auction(String id, PriceSource chosen) {
		Double asked = auctions.get(id);
		if (chosen == PriceSource.NPC_SELL || asked == null) return null;
		return beatsNpc(id, asked) ? new Price(asked, true) : null;
	}

	/** Nobody has to sell for less than an NPC pays. Tree the Fish is on auction for 1,000, but an NPC gives 50,000. */
	private boolean beatsNpc(String id, double coins) {
		return coins > npcSell.getOrDefault(id, 0.0);
	}

	private Price npc(String id, PriceSource chosen) {
		return paid(npcSell.get(id));
	}

	/** A price of 0 means that nobody sells or buys it. */
	private static Price paid(Double coins) {
		return coins == null || coins <= 0 ? null : new Price(coins, false);
	}
}
