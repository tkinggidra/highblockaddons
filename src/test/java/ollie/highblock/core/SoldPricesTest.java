package ollie.highblock.core;

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

class SoldPricesTest {
	private static final long HOUR = 60 * 60 * 1000;
	private final SoldPrices prices = new SoldPrices(0);
	private final List<String> asked = new ArrayList<>();

	private JsonObject answer(String path, int sales3, int sales7) {
		asked.add(path);
		return JsonParser.parseString("{\"totalSales\":" + (path.endsWith("=3") ? sales3 : sales7) + ",\"medianPrice\":32000000}").getAsJsonObject();
	}

	@Test
	void takesTheMedianOfThreeDaysOrElseAWeek() throws Exception {
		assertEquals(new SoldPrice(0, 32e6, 17), prices.update(Map.of(), List.of("DYE_MANGO"), path -> answer(path, 17, 40), 0).get("DYE_MANGO"));
		assertEquals(List.of("/api/item/price/DYE_MANGO/analysis?days=3"), asked);
		assertEquals(new SoldPrice(0, 32e6, 6), prices.update(Map.of(), List.of("DYE_MANGO"), path -> answer(path, 4, 6), 0).get("DYE_MANGO"));
		assertNull(prices.update(Map.of(), List.of("DYE_MANGO"), path -> answer(path, 1, 2), 0).get("DYE_MANGO").median());
	}

	@Test
	void asksOnceAnHourAndNeverForLevels() throws Exception {
		Map<String, SoldPrice> first = prices.update(Map.of(), List.of("AXE_FADING_WHITE_RUNE;1", "DYE_MANGO"), path -> answer(path, 9, 9), 0);
		assertEquals(1, asked.size());
		prices.update(first, List.of("DYE_MANGO"), path -> answer(path, 9, 9), HOUR - 1);
		assertEquals(1, asked.size());
		prices.update(first, List.of("DYE_MANGO"), path -> answer(path, 9, 9), HOUR);
		assertEquals(2, asked.size());
	}

	@Test
	void waitsWhenToldToAndKeepsOldPrices() throws Exception {
		Map<String, SoldPrice> old = Map.of("DYE_MANGO", new SoldPrice(-HOUR, 30e6, 9));
		Map<String, SoldPrice> broken = prices.update(old, List.of("DYE_MANGO"), path -> { throw new IOException("down"); }, 0);
		assertEquals(new SoldPrice(0, 30e6, 9), broken.get("DYE_MANGO"));

		prices.update(old, List.of("DYE_MANGO", "TREE_THE_FISH"), path -> {
			asked.add(path);
			throw new SoldPrices.TooBusyException(5000);
		}, 0);
		assertEquals(1, asked.size(), "went on asking");
		prices.update(old, List.of("DYE_MANGO"), path -> answer(path, 9, 9), 4999);
		assertEquals(1, asked.size());
		prices.update(old, List.of("DYE_MANGO"), path -> answer(path, 9, 9), 5000);
		assertEquals(2, asked.size());
	}
}
