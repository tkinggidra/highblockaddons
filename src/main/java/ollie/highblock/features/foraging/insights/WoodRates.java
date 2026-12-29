package ollie.highblock.features.foraging.insights;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;

import com.google.gson.JsonObject;

import ollie.highblock.features.foraging.TreeType;
import ollie.highblock.features.foraging.sessions.History;
import ollie.highblock.features.foraging.sessions.Sessions;

/** What each wood gave me per hour, with the way between the trees, at the prices of now. */
public final class WoodRates {
	/** With fewer trees, one lucky drop decides. */
	private static final int ENOUGH = 30;

	public record Rate(TreeType type, int trees, double perHour) {
	}

	private WoodRates() {
	}

	/** @param worth of one chop, or null if we don't know */
	public static List<Rate> of(List<JsonObject> chops, Function<JsonObject, Double> worth) {
		class Sum {
			int trees;
			double coins;
			long ms;
		}
		Map<TreeType, Sum> sums = new EnumMap<>(TreeType.class);
		for (JsonObject chop : chops) {
			TreeType type = TreeType.fromLine(chop).orElse(null);
			// Without the time or the way a tree would look faster than it was.
			if (type == null || !type.givesGifts() || !Lines.has(chop, "chop_ms") || Sessions.wayMs(chop) == 0) continue;
			Double coins = worth.apply(chop);
			if (coins == null) continue;
			Sum sum = sums.computeIfAbsent(type, key -> new Sum());
			sum.trees++;
			sum.coins += coins;
			sum.ms += chop.get("chop_ms").getAsLong() + Sessions.wayMs(chop);
		}
		List<Rate> rates = new ArrayList<>();
		sums.forEach((type, sum) -> rates.add(new Rate(type, sum.trees, sum.coins * 3_600_000 / Math.max(1, sum.ms))));
		rates.sort(Comparator.comparingDouble(Rate::perHour).reversed());
		return rates;
	}

	public static List<String> lines(List<Rate> rates) {
		if (rates.isEmpty()) return List.of("Chop a few trees first.");
		return rates.stream().map(rate -> String.format(Locale.ROOT, "%s: %s/h (%,d trees%s)", rate.type().displayName(), History.shorten(rate.perHour()), rate.trees(),
				rate.trees() < ENOUGH ? ", too few to be sure" : "")).toList();
	}
}
