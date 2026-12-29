package ollie.highblock.core;

import java.io.IOException;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;

import com.google.gson.JsonObject;

/**
 * Asks SkyCofl what our items were sold for. Their site is free, so we are careful with it: one item at a time, at most
 * one request a second, and each item once an hour. When they say to wait, we wait.
 */
class SoldPrices {
	static final int MIN_SALES = 3;
	/** With fewer sales than this in three days, we look at the whole week. */
	private static final int ENOUGH_SALES = 5;
	private static final long EVERY_MS = 60 * 60 * 1000;

	/** Downloads the answer for one address. The tests use their own. */
	interface Site {
		JsonObject get(String path) throws IOException, InterruptedException;
	}

	/** The site told us to wait. */
	static class TooBusyException extends IOException {
		private final long waitMs;

		TooBusyException(long waitMs) {
			super("asked to wait " + waitMs / 1000 + " seconds");
			this.waitMs = waitMs;
		}

		long waitMs() {
			return waitMs;
		}
	}

	private final long pauseMs;
	private long waitUntilMs;

	/** @param pauseMs between two requests */
	SoldPrices(long pauseMs) {
		this.pauseMs = pauseMs;
	}

	/** @return the old prices, with new ones for the items whose hour is over */
	Map<String, SoldPrice> update(Map<String, SoldPrice> old, Collection<String> ids, Site site, long nowMs) throws InterruptedException {
		Map<String, SoldPrice> prices = new HashMap<>(old);
		for (String id : ids) {
			// SkyCofl gives one price for all levels of a rune together. That would be wrong, so we don't use it.
			if (!id.matches("[A-Z0-9_]+")) continue;
			SoldPrice known = prices.get(id);
			if (nowMs < waitUntilMs || known != null && nowMs - known.askedMs() < EVERY_MS) continue;
			try {
				prices.put(id, ask(id, site, nowMs));
			} catch (TooBusyException e) {
				waitUntilMs = nowMs + e.waitMs;
				ModLog.LOGGER.warn("No new sold prices for now: {}", e.getMessage());
			} catch (IOException | RuntimeException e) {
				ModLog.LOGGER.warn("Could not get the sold price of {}: {}", id, e.toString());
				// Keep the old price, but wait an hour before asking again.
				prices.put(id, known == null ? new SoldPrice(nowMs, null, 0) : new SoldPrice(nowMs, known.median(), known.sales()));
			}
		}
		return prices;
	}

	private SoldPrice ask(String id, Site site, long nowMs) throws IOException, InterruptedException {
		SoldPrice price = ask(id, 3, site, nowMs);
		return price.sales() >= ENOUGH_SALES ? price : ask(id, 7, site, nowMs);
	}

	private SoldPrice ask(String id, int days, Site site, long nowMs) throws IOException, InterruptedException {
		Thread.sleep(pauseMs);
		JsonObject answer = site.get("/api/item/price/" + id + "/analysis?days=" + days);
		int sales = answer.get("totalSales").getAsInt();
		return new SoldPrice(nowMs, sales < MIN_SALES ? null : answer.get("medianPrice").getAsDouble(), sales);
	}
}
