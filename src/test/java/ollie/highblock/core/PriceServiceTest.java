package ollie.highblock.core;

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.BooleanSupplier;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** What the mod asks from the internet, and what happens when that goes wrong. The sites are a small server in this test. */
class PriceServiceTest {
	private static final String BAZAAR = """
			{"lastUpdated":1000,"products":{"TENDER_WOOD":{"sell_summary":[{"pricePerUnit":90}],"buy_summary":[{"pricePerUnit":100}]}}}""";
	private static final String ITEMS = """
			{"items":[{"id":"TENDER_WOOD","name":"Tender Wood","npc_sell_price":5},{"id":"TREE_THE_FISH","name":"Tree the Fish","npc_sell_price":50000}]}""";
	private static final String SOLD = """
			{"totalSales":20,"medianPrice":31000000}""";

	@TempDir
	Path dir;
	private final List<String> asked = new CopyOnWriteArrayList<>();
	private final List<String> headers = new CopyOnWriteArrayList<>();
	private HttpServer server;
	/** 200, or what is wrong with Hypixel. */
	private int status = 200;

	@BeforeEach
	void start() throws IOException {
		server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
		server.createContext("/", exchange -> {
			String path = exchange.getRequestURI().toString();
			asked.add(path);
			exchange.getRequestHeaders().forEach((name, value) -> headers.add(name + ": " + value));
			byte[] answer = (path.endsWith("/bazaar") ? BAZAAR : path.endsWith("/items") ? ITEMS : path.startsWith("/api/item/price/") ? SOLD : "{}").getBytes(StandardCharsets.UTF_8);
			if (status == 429) exchange.getResponseHeaders().add("Retry-After", "1000");
			exchange.sendResponseHeaders(path.startsWith("/v2") ? status : 200, answer.length);
			exchange.getResponseBody().write(answer);
			exchange.close();
		});
		server.start();
	}

	@AfterEach
	void stop() {
		server.stop(0);
	}

	/** As in the game: there is no site for auctions. */
	private PriceService service(BooleanSupplier auctionsOn) {
		String site = "http://127.0.0.1:" + server.getAddress().getPort();
		PriceService service = new PriceService(dir.resolve("prices.json"), site, null, site, 0, auctionsOn);
		service.addIds(Map.of("Mango Dye", "DYE_MANGO", "White Rune", "AXE_FADING_WHITE_RUNE;1"));
		return service;
	}

	/** Ticks until the download is over. */
	private void download(PriceService service) throws InterruptedException {
		service.tick();
		for (int i = 0; i < 500 && service.isBusy(); i++) Thread.sleep(10);
		assertFalse(service.isBusy(), "the download never ends");
	}

	@Test
	void asksOnlyWhatItNeedsAndSaysNothingAboutMe() throws Exception {
		PriceService service = service(() -> true);
		download(service);
		// Not the rune: SkyCofl has one price for all of its levels.
		assertEquals(List.of("/v2/resources/skyblock/items", "/v2/skyblock/bazaar", "/api/item/price/DYE_MANGO/analysis?days=3"), asked);
		for (String header : headers) assertTrue(header.matches("(?i)(host|user-agent|accept-encoding|connection|upgrade|http2-settings|content-length): .*"), header);
		assertTrue(headers.stream().anyMatch(header -> header.equalsIgnoreCase("User-agent: [minecraft-mod]")), headers.toString());

		PriceTable prices = service.latest();
		assertEquals(new Price(90, false), prices.price("Tender Wood", PriceSource.INSTANT_SELL));
		assertEquals(new Price(31e6, false), prices.price("Mango Dye", PriceSource.INSTANT_SELL));
		assertEquals(new Price(50_000, false), prices.price("Tree the Fish", PriceSource.INSTANT_SELL));
		assertNull(prices.price("White Rune", PriceSource.INSTANT_SELL));

		// Not again right away, however often the game ticks.
		for (int i = 0; i < 100; i++) service.tick();
		Thread.sleep(50);
		assertEquals(3, asked.size());
	}

	@Test
	void withAuctionPricesOffNobodyElseIsAsked() throws Exception {
		PriceService service = service(() -> false);
		download(service);
		assertEquals(List.of("/v2/resources/skyblock/items", "/v2/skyblock/bazaar"), asked);
	}

	@Test
	void pricesOfASiteWeNoLongerAskAreForgotten() {
		PriceTable old = new PriceTable(1, Map.of(), Map.of(), Map.of(), Map.of(), Map.of("AXE_FADING_WHITE_RUNE;1", 70_000.0), Map.of());
		PriceService.save(dir.resolve("prices.json"), old);
		assertEquals(Map.of(), service(() -> true).latest().auctions());
	}

	@Test
	void waitsAsLongAsHypixelSays() throws Exception {
		status = 429;
		PriceService service = service(() -> true);
		download(service);
		assertNull(service.latest());
		assertEquals(1, asked.size());
		assertTrue(service.waitMs() > 900_000, "waits only " + service.waitMs());
	}

	@Test
	void anErrorOrNoInternetKeepsTheLastPrices() throws Exception {
		download(service(() -> true));
		String saved = Files.readString(dir.resolve("prices.json"));
		status = 500;
		PriceService service = service(() -> true);
		download(service);
		assertEquals(new Price(90, false), service.latest().price("Tender Wood", PriceSource.INSTANT_SELL));
		assertTrue(service.waitMs() > 50_000 && service.waitMs() <= 60_000);
		server.stop(0);
		download(service(() -> true));
		assertEquals(saved, Files.readString(dir.resolve("prices.json")));
	}
}
