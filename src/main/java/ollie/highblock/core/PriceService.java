package ollie.highblock.core;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;
import java.util.zip.GZIPInputStream;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

/**
 * Downloads Hypixel's public prices, and sales from SkyCofl. It needs no key, and the requests say nothing about me. All of it happens on
 * another thread, so a slow or missing internet connection never freezes the game. The last prices are kept in
 * prices.json for when Hypixel can't be reached.
 */
public class PriceService {
	private static final String HYPIXEL = "https://api.hypixel.net";
	/**
	 * A site with the cheapest auction of each item, or null for none. Hypixel itself only gives all auctions at once,
	 * which is far too much. EliteSkyBlock has such a list, but only for projects that asked them. With their permission,
	 * their address goes here ("https://api." and the name of their site), and everything else works as before.
	 */
	private static final String AUCTIONS = null;
	/** They want a link where their prices are shown. It is on the settings screen. */
	private static final String SOLD = "https://sky.coflnet.com";
	private static final long EVERY_MS = 5 * 60 * 1000;
	private static final long AUCTIONS_EVERY_MS = 15 * 60 * 1000;
	private static final long RETRY_MS = 60 * 1000;
	private static final Duration TIMEOUT = Duration.ofSeconds(15);

	private final Path file;
	private final String server;
	private final String auctionServer;
	private final String soldServer;
	private final SoldPrices soldPrices;
	private final BooleanSupplier auctionsOn;

	// Volatile: written by the download thread, read by the game.
	private volatile PriceTable latest;
	private volatile boolean busy;
	private volatile long nextNanos = System.nanoTime();
	private volatile long nextAuctionsNanos = System.nanoTime();
	/** Names the features told us the ID of. */
	private volatile Map<String, String> knownIds = Map.of();
	/** The list of items hardly ever changes, so once per launch is enough. */
	private volatile JsonObject items;

	/**
	 * @param server     where to download from, or null for the real ones. The tests use their own
	 * @param auctionsOn whether to use auction prices
	 */
	public PriceService(Path file, String server, BooleanSupplier auctionsOn) {
		this(file, server == null ? HYPIXEL : server, server == null ? AUCTIONS : server, server == null ? SOLD : server, server == null ? 1100 : 0, auctionsOn);
	}

	/** @param pauseMs between two requests to SkyCofl */
	PriceService(Path file, String server, String auctionServer, String soldServer, long pauseMs, BooleanSupplier auctionsOn) {
		this.file = file;
		this.server = server;
		this.auctionServer = auctionServer;
		this.soldServer = soldServer;
		this.soldPrices = new SoldPrices(pauseMs);
		this.auctionsOn = auctionsOn;
		PriceTable saved = load(file);
		// Without that site its last prices would stay for ever.
		this.latest = saved == null || auctionServer != null ? saved : saved.withAuctions(Map.of());
	}

	/** The newest prices we have, or null if there never were any. */
	public PriceTable latest() {
		PriceTable table = latest;
		return table == null || auctionsOn.getAsBoolean() ? table : table.withAuctions(Map.of()).withSold(Map.of());
	}

	/** Call once at the start. @param ids item name to Hypixel ID */
	public void addIds(Map<String, String> ids) {
		Map<String, String> all = new HashMap<>(knownIds);
		all.putAll(ids);
		knownIds = Map.copyOf(all);
		if (latest != null) latest = latest.withIds(knownIds);
	}

	/** Call every tick while I'm on a foraging island. Starts a download when it is time for one. */
	public void tick() {
		if (busy || System.nanoTime() - nextNanos < 0) return;
		busy = true;
		Thread.ofVirtual().name("highblock-prices").start(this::update);
	}

	/** For the tests: whether a download is running. */
	boolean isBusy() {
		return busy;
	}

	/** For the tests: how long until the next download. */
	long waitMs() {
		return (nextNanos - System.nanoTime()) / 1_000_000;
	}

	private void update() {
		long wait = RETRY_MS;
		// Closing the client also closes its connection. We won't need it for another five minutes.
		try (HttpClient client = HttpClient.newBuilder().connectTimeout(TIMEOUT).build()) {
			if (items == null) items = download(client, server + "/v2/resources/skyblock/items");
			PriceTable table = PriceTable.parse(download(client, server + "/v2/skyblock/bazaar"), items).withIds(knownIds)
					.withAuctions(auctions(client)).withSold(latest == null ? Map.of() : latest.sold());
			latest = table; // Now, since the sold prices take a few seconds.
			if (auctionsOn.getAsBoolean()) {
				List<String> notOnBazaar = knownIds.values().stream().filter(id -> !latest.isOnBazaar(id)).sorted().toList();
				table = table.withSold(soldPrices.update(table.sold(), notOnBazaar, path -> download(client, soldServer + path), System.currentTimeMillis()));
				latest = table;
			}
			wait = EVERY_MS;
			save(file, table);
		} catch (SoldPrices.TooBusyException e) {
			wait = Math.max(RETRY_MS, e.waitMs());
			ModLog.LOGGER.warn("No new prices for now: {}", e.getMessage());
		} catch (IOException | RuntimeException e) {
			ModLog.LOGGER.warn("Could not update the prices, trying again later: {}", e.toString());
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
		} finally {
			nextNanos = System.nanoTime() + wait * 1_000_000;
			busy = false;
		}
	}

	/** The new auction prices if it is time for them, and else those we have. */
	private Map<String, Double> auctions(HttpClient client) throws InterruptedException {
		Map<String, Double> old = latest == null ? Map.of() : latest.auctions();
		if (auctionServer == null || !auctionsOn.getAsBoolean() || System.nanoTime() - nextAuctionsNanos < 0) return old;
		// Set before trying, so that a site with problems isn't asked more often.
		nextAuctionsNanos = System.nanoTime() + AUCTIONS_EVERY_MS * 1_000_000;
		try {
			return PriceTable.parseAuctions(download(client, auctionServer + "/resources/auctions/neu?mode=smooth"));
		} catch (IOException | RuntimeException e) {
			ModLog.LOGGER.warn("Could not update the auction prices, trying again later: {}", e.toString());
			return old;
		}
	}

	private JsonObject download(HttpClient client, String address) throws IOException, InterruptedException {
		HttpRequest request = HttpRequest.newBuilder(URI.create(address))
				.timeout(TIMEOUT)
				.header("User-Agent", "minecraft-mod")
				.header("Accept-Encoding", "gzip") // Makes it about ten times smaller.
				.build();
		HttpResponse<InputStream> response = client.send(request, HttpResponse.BodyHandlers.ofInputStream());
		try (InputStream body = response.body()) {
			if (response.statusCode() == 429) throw new SoldPrices.TooBusyException(waitMs(response));
			if (response.statusCode() != 200) throw new IOException(address + " answered " + response.statusCode());
			boolean zipped = response.headers().firstValue("Content-Encoding").orElse("").equals("gzip");
			byte[] bytes = (zipped ? new GZIPInputStream(body) : body).readAllBytes();
			return JsonParser.parseString(new String(bytes, StandardCharsets.UTF_8)).getAsJsonObject();
		}
	}

	/** "Retry-After" is a number of seconds. Without a clear answer we wait an hour. */
	private static long waitMs(HttpResponse<?> response) {
		String seconds = response.headers().firstValue("Retry-After").orElse("");
		return seconds.matches("\\d{1,6}") ? Long.parseLong(seconds) * 1000 : 60 * 60 * 1000;
	}

	public static void save(Path file, PriceTable table) {
		try {
			Files.createDirectories(file.getParent());
			// Written next to it first, so quitting halfway can't leave half a file.
			Path temporary = file.resolveSibling(file.getFileName() + ".tmp");
			Files.writeString(temporary, new Gson().toJson(table));
			Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING);
		} catch (IOException e) {
			ModLog.LOGGER.warn("Could not save {}", file, e);
		}
	}

	static PriceTable load(Path file) {
		if (!Files.exists(file)) return null;
		try {
			PriceTable table = new Gson().fromJson(Files.readString(file), PriceTable.class);
			boolean complete = table != null && table.instantSell() != null && table.instantBuy() != null
					&& table.npcSell() != null && table.ids() != null;
			return complete ? table : null;
		} catch (IOException | RuntimeException e) {
			ModLog.LOGGER.warn("Could not read {}, waiting for new prices", file, e);
			return null;
		}
	}
}
