package ollie.highblock.features.foraging;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.ToIntFunction;
import java.util.function.LongSupplier;
import java.util.function.Supplier;
import java.util.function.ToDoubleFunction;
import java.util.regex.Pattern;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import ollie.highblock.core.ChatText;
import ollie.highblock.core.JsonLines;
import ollie.highblock.core.ModLog;
import ollie.highblock.core.Moment;
import ollie.highblock.core.PriceService;
import ollie.highblock.core.PriceSource;
import ollie.highblock.core.PriceTable;
import ollie.highblock.core.SackParser;
import ollie.highblock.core.imports.Snapshot;
import ollie.highblock.core.imports.Snapshots;
import ollie.highblock.core.SessionClock;
import ollie.highblock.core.Tally;

import net.minecraft.network.chat.Component;

/**
 * Counts trees and items, in total and for this session. Everything comes from chops.jsonl. The logs aren't in the gift,
 * so those we work out: the blocks I chopped x logs per block (see LogRates). The sacks messages in logs.jsonl are never
 * added to that. They only tell us how many logs a block gives, and whether our numbers are right.
 * Counts from somewhere else can be put in extra.json, which the mod only reads.
 */
public class Tracker {
	/** Sacks messages come every 5 to 30 seconds. This long after my last hit, logs aren't from chopping any more. */
	private static final long LOGS_AFTER_HIT_MS = 60 * 1000;

	/** With fewer trees than this the average says too little to fill in the others. */
	static final int ENOUGH_FOR_AVERAGE = 30;

	/** How many earlier gifts the stars compare with. */
	private static final int USUAL_GIFTS = 50;

	/** In the gift, but nothing you can hold or sell. */
	private static final Pattern NOT_ITEM = Pattern.compile("(?i).+ (Experience|EXP|XP|Whispers)");

	private final JsonLines chopsFile;
	private final JsonLines logsFile;
	private final Path extraFile;
	private final Snapshots snapshots;
	private final PriceService prices;
	private final LogRates rates;
	private Map<TreeType, Tally> total;
	/** The trees in the total that nobody counted, but Hypixel says I got a gift for. */
	private final Map<TreeType, Integer> filledIn = new EnumMap<>(TreeType.class);
	private ToIntFunction<TreeType> allGifts = type -> 0;
	private final DyeMeter dyeMeter = new DyeMeter();
	private Map<TreeType, Tally> session = emptyTallies();
	/** Blocks I chopped this session of which we don't know yet how many logs they gave. */
	private final Map<TreeType, Double> waitingBlocks = new EnumMap<>(TreeType.class);
	private final LongSupplier pauseAfterMs;
	private final Supplier<String> profile;
	private boolean hasExtra;
	/** The profile I was on when we counted, or null if we didn't know it. */
	private String countedOn;
	/** The profile the total is for, or null if it is for all of them or not known. */
	private String totalProfile;
	private SessionClock clock;
	private Moment lastHit;
	private boolean warnedAboutSacks;

	/**
	 * @param snapshots    what I imported
	 * @param pauseAfterMs for the session's clock
	 * @param profile      the name of my SkyBlock profile, or null if we don't know it
	 * @param averageSize  of the trees I know of one wood, or 0
	 */
	public Tracker(JsonLines chopsFile, JsonLines logsFile, Path extraFile, Snapshots snapshots, PriceService prices,
			LongSupplier pauseAfterMs, Supplier<String> profile, ToDoubleFunction<TreeType> averageSize) {
		this.rates = new LogRates(averageSize);
		this.chopsFile = chopsFile;
		this.logsFile = logsFile;
		this.extraFile = extraFile;
		this.snapshots = snapshots;
		this.prices = prices;
		this.pauseAfterMs = pauseAfterMs;
		this.profile = profile;
		this.clock = new SessionClock(pauseAfterMs);
		recount();
	}

	/**
	 * Adds up the total again. Without an import that is everything in the files. After one it is only about the profile
	 * I'm on: what I imported for it, and what I logged on it since then. The other lines stay in the files.
	 */
	public void recount() {
		total = emptyTallies();
		filledIn.clear();
		hasExtra = false;
		countedOn = profile.get();
		totalProfile = snapshots.isEmpty() ? null : profile.get();
		// Not on SkyBlock yet, so there is nothing to show. This saves reading the files twice.
		if (!snapshots.isEmpty() && totalProfile == null) return;

		List<JsonObject> chops = chopsFile.readAll();
		rates.clear();
		chops.stream().filter(this::isMine).forEach(rates::addChop);
		logsFile.readAll().stream().filter(this::isMine).filter(line -> line.has("at_ms") && line.has("logs")).forEach(rates::addSacks);
		// No prices: the total is always worth today's.
		chops.stream().filter(line -> isInTotal(line, "gift_ms")).forEach(line -> countChop(line, total, null));
		dyeMeter.found();
		Snapshot imported = totalProfile == null ? null : snapshots.get(totalProfile);
		// With a dye in the import nobody knows how many trees came after it, so then we only count our own.
		if (imported != null && imported.groups().values().stream().noneMatch(counts -> counts.items().containsKey(DyeMeter.DYE))) imported.groups().forEach((wood, counts) -> addToDyeMeter(TreeType.fromName(wood), counts.count()));
		chops.stream().filter(line -> isInTotal(line, "gift_ms")).forEach(this::addToDyeMeter);
		if (snapshots.isEmpty()) {
			hasExtra = countExtra(extraFile, total);
		} else {
			countSnapshot();
		}
		fillIn();
	}

	/** @param gifts all I ever got of one wood, from Hypixel's menu, or 0 if I don't know or don't want this */
	void fillInFrom(ToIntFunction<TreeType> gifts) {
		allGifts = gifts;
	}

	/** Trees that gave me a gift while no mod was counting. */
	private int missing(TreeType type) {
		if (!type.givesGifts()) return 0;
		int counted = total.get(type).trees() - filledIn(type);
		return counted < ENOUGH_FOR_AVERAGE ? 0 : Math.max(0, allGifts.applyAsInt(type) - counted);
	}

	/**
	 * Adds the missing trees to the total, as if each gave what my others gave on average. Everything is rounded down, so
	 * a drop that I'd most likely have less than one of isn't added. Worked out again each time and never saved.
	 */
	private void fillIn() {
		for (TreeType type : TreeType.values()) {
			int missing = missing(type);
			if (missing == 0) continue;
			Tally tally = total.get(type);
			double times = (double) missing / tally.trees();
			Map<String, Long> had = new HashMap<>();
			tally.items().forEach((name, count) -> had.put(name, count.amount()));
			had.remove(DyeMeter.DYE); // Far too rare for an average.
			had.forEach((name, amount) -> {
				double more = Math.floor(amount * times);
				if (more > 0) tally.add(name, more, null);
			});
			tally.addTrees(missing);
			filledIn.put(type, missing);
			if (!tally.items().containsKey(DyeMeter.DYE)) addToDyeMeter(type, missing);
		}
	}

	/** How many trees of the total are an estimate. */
	public int filledIn(TreeType type) {
		return filledIn.getOrDefault(type, 0);
	}

	/** Call every tick. After an import, each profile has its own total, and each has its own fortune. */
	public void tick() {
		String now = profile.get();
		boolean otherGifts = Arrays.stream(TreeType.values()).anyMatch(type -> missing(type) != filledIn(type));
		if (now != null && !now.equals(countedOn) || otherGifts) recount();
	}

	/** Whether a line can tell us about my fortune: not if it is from another profile. */
	private boolean isMine(JsonObject line) {
		JsonElement name = line.get("profile");
		return countedOn == null || name == null || name.isJsonNull() || name.getAsString().equalsIgnoreCase(countedOn);
	}

	/** @param timeKey where the line has its time */
	private boolean isInTotal(JsonObject line, String timeKey) {
		if (snapshots.isEmpty()) return true;
		JsonElement name = line.get("profile");
		// Lines from before 0.0.6 don't say which profile they are from.
		if (totalProfile == null || name == null || name.isJsonNull() || !name.getAsString().equalsIgnoreCase(totalProfile)) return false;
		Snapshot snapshot = snapshots.get(totalProfile);
		return snapshot == null || line.has(timeKey) && line.get(timeKey).getAsLong() > snapshot.countedUntilMs();
	}

	private void countSnapshot() {
		Snapshot snapshot = snapshots.get(totalProfile);
		if (snapshot == null) return;
		for (TreeType type : TreeType.values()) {
			Snapshot.Counts counts = snapshot.groups().get(type.key());
			if (counts == null) continue;
			total.get(type).addTrees(counts.count());
			counts.items().forEach((name, amount) -> addItem(total.get(type), type, name, amount, null));
		}
	}

	private static Map<TreeType, Tally> emptyTallies() {
		Map<TreeType, Tally> tallies = new EnumMap<>(TreeType.class);
		for (TreeType type : TreeType.values()) tallies.put(type, new Tally());
		return tallies;
	}

	/** I hit a tree. */
	public void onHit(Moment now) {
		lastHit = now;
		clock.hit(now);
	}

	/**
	 * Works out how many logs a tree gave and adds that to its line, so later it doesn't change with my fortune.
	 *
	 * @param tabList may have my fortune in it
	 */
	public void addLogs(JsonObject line, List<String> tabList) {
		TreeType type = typeOf(line);
		if (type == null) return;
		Double fortune = Fortune.of(tabList, type);
		Double perBlock = rates.logsPerBlock(type, fortune);
		Double blocks = rates.blocks(type, line);
		line.addProperty("fortune", fortune);
		line.addProperty("logs_per_block", perBlock);
		line.addProperty("estimated_logs", perBlock == null || blocks == null ? null : Double.valueOf(perBlock * blocks));
	}

	/** @param line as it was added to chops.jsonl */
	public void onChopSaved(JsonObject line, Moment now) {
		rates.addChop(line);
		if (isInTotal(line, "gift_ms")) {
			countChop(line, total, null);
			addToDyeMeter(line);
		}
		countChop(line, session, prices.latest());
		TreeType type = typeOf(line);
		Double blocks = type == null || logsOf(line, type) != null ? null : rates.blocks(type, line);
		if (blocks != null) waitingBlocks.merge(type, blocks, Double::sum);
		clock.treeFelled(now);
	}

	/** Call for each chat message while I'm on a foraging island. */
	public void onMessage(Component message, Moment now) {
		if (lastHit == null || now.msSince(lastHit) > LOGS_AFTER_HIT_MS) return;
		if (!SackParser.isSackMessage(ChatText.plain(message))) return;

		List<String> hover = ChatText.hoverLines(message);
		Map<String, Long> changes = SackParser.read(hover);
		if (changes.isEmpty() && !warnedAboutSacks) {
			warnedAboutSacks = true;
			ModLog.LOGGER.warn("Could not read this sacks message: {} {}", ChatText.plain(message), hover);
		}

		JsonObject logs = new JsonObject();
		for (TreeType type : TreeType.values()) gainedLogs(type, changes).forEach(logs::addProperty);
		if (logs.isEmpty()) {
			ModLog.LOGGER.info("No logs in this sacks message: {} {}", ChatText.plain(message), hover);
			return;
		}

		JsonObject line = new JsonObject();
		line.addProperty("at_ms", now.epochMs());
		line.addProperty("profile", profile.get());
		line.addProperty("window_s", SackParser.seconds(ChatText.plain(message)));
		line.add("logs", logs);
		JsonArray tookOut = new JsonArray();
		for (TreeType type : TreeType.values()) {
			if (tookOut(type, hover, changes)) tookOut.add(type.key());
		}
		if (!tookOut.isEmpty()) line.add("took_out", tookOut);
		logsFile.append(line);
		rates.addSacks(line);
		countWaiting();
	}

	/** Whether I sold logs or took some out. Then the message no longer says how many came in. */
	static boolean tookOut(TreeType type, List<String> hover, Map<String, Long> changes) {
		long pressed = Math.max(0, changes.getOrDefault(type.enchantedLogName(), 0L)) * TreeType.LOGS_PER_ENCHANTED;
		return SackParser.removed(hover, type.enchantedLogName()) > 0 || SackParser.removed(hover, type.logName()) > pressed;
	}

	/** Once we know how many logs a block gives, the trees from before that count too. */
	private void countWaiting() {
		if (waitingBlocks.keySet().stream().allMatch(type -> rates.measured(type) == null)) return;
		for (TreeType type : TreeType.values()) {
			Double perBlock = rates.measured(type);
			if (perBlock == null || !waitingBlocks.containsKey(type)) continue;
			addItem(session.get(type), type, type.logName(), waitingBlocks.remove(type) * perBlock, prices.latest());
		}
		recount();
	}

	/** Logs from trees next to logs from sacks, or null if there is nothing to compare yet. */
	public LogRates.Check check(TreeType type) {
		return rates.check(type);
	}

	/** Logs per block, or null if we don't know it yet. */
	public Double logsPerBlock(TreeType type) {
		return rates.measured(type);
	}

	/**
	 * The logs of one wood I gained. The plain logs can be negative: pressing also uses logs from earlier messages,
	 * which were counted back then. Logs that left without becoming enchanted ones were taken out by me, so they
	 * don't count.
	 */
	public static Map<String, Long> gainedLogs(TreeType type, Map<String, Long> changes) {
		long enchanted = Math.max(0, changes.getOrDefault(type.enchantedLogName(), 0L));
		long plain = Math.max(-enchanted * TreeType.LOGS_PER_ENCHANTED, changes.getOrDefault(type.logName(), 0L));

		Map<String, Long> gained = new HashMap<>();
		if (enchanted != 0) gained.put(type.enchantedLogName(), enchanted);
		if (plain != 0) gained.put(type.logName(), plain);
		return gained;
	}

	public void resetSession() {
		session = emptyTallies();
		waitingBlocks.clear();
		clock = new SessionClock(pauseAfterMs);
	}

	/** Whether extra.json added something to the total. */
	public boolean hasExtra() {
		return hasExtra;
	}

	public Map<TreeType, Tally> total() {
		return total;
	}

	/** Whether some trees of this session are missing their logs, since we don't know yet how many there were. */
	public boolean isWaitingForLogs(TreeType type) {
		return waitingBlocks.containsKey(type);
	}

	public Map<TreeType, Tally> session() {
		return session;
	}

	public SessionClock clock() {
		return clock;
	}

	/** Lines are read back from disk, so a strange one is skipped instead of stopping the game. */
	private void countChop(JsonObject line, Map<TreeType, Tally> tallies, PriceTable prices) {
		try {
			TreeType type = typeOf(line);
			if (type == null) return;

			Tally tally = tallies.get(type);
			tally.addTrees(1);
			for (String list : List.of("rewards", "bonus_drops")) {
				for (JsonElement reward : line.getAsJsonArray(list)) countReward(reward.getAsJsonObject(), tally, prices);
			}
			Double logs = logsOf(line, type);
			if (logs != null) addItem(tally, type, type.logName(), logs, prices);
		} catch (RuntimeException e) {
			ModLog.LOGGER.warn("Skipped part of a line that could not be counted: {}", line, e);
		}
	}

	/** How many logs a tree gave. Lines from before 0.0.10 don't say, so those use today's logs per block. */
	private Double logsOf(JsonObject line, TreeType type) {
		Double saved = LogRates.number(line, "estimated_logs");
		if (saved != null) return saved;
		Double blocks = rates.blocks(type, line);
		Double perBlock = rates.measured(type);
		return blocks == null || perBlock == null ? null : Double.valueOf(blocks * perBlock);
	}

	private void addToDyeMeter(TreeType type, int trees) {
		if (type != null && type.givesGifts()) dyeMeter.add(type, trees);
	}

	private void addToDyeMeter(JsonObject line) {
		try {
			for (String list : List.of("rewards", "bonus_drops")) {
				for (JsonElement reward : line.getAsJsonArray(list)) {
					if (!reward.getAsJsonObject().get("name").getAsString().equals(DyeMeter.DYE)) continue;
					dyeMeter.found();
					return;
				}
			}
			addToDyeMeter(typeOf(line), 1);
		} catch (RuntimeException e) {
			ModLog.LOGGER.debug("Skipped a strange line", e); // countChop already warned about it.
		}
	}

	DyeMeter dyeMeter() {
		return dyeMeter;
	}

	/** What a gift is worth without its rare drops, to see how fast I am and not how lucky. 0 if there are no prices. */
	public double steadyWorth(JsonObject line, PriceSource source) {
		TreeType type = typeOf(line);
		PriceTable latest = prices.latest();
		if (type == null || latest == null) return 0;
		JsonObject usual = line.deepCopy();
		JsonArray drops = new JsonArray();
		for (JsonElement drop : usual.getAsJsonArray("bonus_drops")) {
			if (!isRare(drop.getAsJsonObject())) drops.add(drop);
		}
		usual.add("bonus_drops", drops);
		return coins(tallyOf(usual, type), latest, source);
	}

	public static List<String> rareDrops(JsonObject line) {
		return rareDrops(line, (name, amount) -> true);
	}

	/** @param mentions the ones I want to hear about */
	static List<String> rareDrops(JsonObject line, GiftChat.Mentions mentions) {
		List<String> names = new ArrayList<>();
		for (JsonElement one : line.getAsJsonArray("bonus_drops")) {
			JsonObject drop = one.getAsJsonObject();
			String name = drop.get("name").getAsString();
			Double amount = LogRates.number(drop, "amount");
			if (isRare(drop) && mentions.wants(name, amount == null ? 1 : amount)) names.add(name);
		}
		return names;
	}

	private static boolean isRare(JsonObject drop) {
		Double chance = LogRates.number(drop, "chance_percent");
		return chance != null && chance <= GiftText.RARE_PERCENT || GiftText.isDye(drop.get("name").getAsString());
	}

	/** How long I usually need for a tree of this size. The middle one, so a break changes nothing. */
	public double usualChopMs(TreeType type, int size) {
		List<Double> times = new ArrayList<>();
		for (JsonObject chop : rates.lastChops(type, 300)) {
			Double blocks = LogRates.number(chop, "tree_size");
			Double cut = LogRates.number(chop, "cut_percent");
			Double ms = LogRates.number(chop, "chop_ms");
			if (blocks != null && ms != null && cut != null && cut == 100 && Math.abs(blocks - size) <= size * 0.15) times.add(ms);
		}
		times.sort(null);
		// Measured with figs: 3.1 seconds for 104 logs, 4.8 for 192 and 7.5 for 300.
		return times.size() < 3 ? 1000 + 21.0 * size : times.get(times.size() / 2);
	}

	private static TreeType typeOf(JsonObject line) {
		return line.get("tree_type").isJsonNull() ? null : TreeType.fromName(line.get("tree_type").getAsString());
	}

	/** Loose logs go in as part of an enchanted one, since sacks press them anyway. */
	private static void addItem(Tally tally, TreeType type, String name, double amount, PriceTable prices) {
		if (name.equals(type.logName())) tally.add(type.enchantedLogName(), amount / TreeType.LOGS_PER_ENCHANTED, prices);
		else tally.add(name, amount, prices);
	}

	/**
	 * What a gift is worth, with its logs. The stars compare that with my last gifts of the same wood. A rare drop always gets three.
	 *
	 * @param line as it was added to chops.jsonl
	 */
	public GiftText.Worth worthOf(JsonObject line, PriceSource source) {
		TreeType type = typeOf(line);
		int trees = total.values().stream().mapToInt(Tally::trees).sum();
		Double logs = type == null ? null : logsOf(line, type);
		PriceTable latest = prices.latest();
		if (type == null || latest == null) return new GiftText.Worth(null, false, logs, 2, trees);

		Tally gift = tallyOf(line, type);
		// We never saw the whole tree, so its size is only the average of that wood.
		boolean usualSize = logs != null && LogRates.number(line, "tree_size") == null;
		boolean guess = usualSize || gift.items().entrySet().stream()
				.anyMatch(item -> item.getValue().isAsking(source, latest.price(item.getKey(), source)));
		double coins = coins(gift, latest, source);
		List<Double> usual = rates.lastChops(type, USUAL_GIFTS).stream()
				.filter(chop -> chop != line && (logs == null) == (logsOf(chop, type) == null))
				.map(chop -> coins(tallyOf(chop, type), latest, source)).toList();
		int stars = stars(coins, usual);
		if (!rareDrops(line).isEmpty()) stars = GiftText.MOST_STARS;
		return new GiftText.Worth(coins, guess, logs, stars, trees);
	}

	/** Only the coins of worthOf. The stars compare with 50 other gifts, which is too much work for thousands of lines. */
	Double coinsOf(JsonObject line, PriceSource source) {
		TreeType type = typeOf(line);
		PriceTable latest = prices.latest();
		return type == null || latest == null ? null : (Double) coins(tallyOf(line, type), latest, source);
	}

	/**
	 * Three if it is better than three in four of the others, one if it is worse than three in four. An average wouldn't
	 * work: trees come in a few sizes, so half of them would be far above it. Within 2% counts as the same.
	 */
	static int stars(double coins, List<Double> usual) {
		if (usual.size() < 5) return 2;
		double enough = usual.size() * 0.75;
		if (usual.stream().filter(other -> other < coins * 0.98).count() >= enough) return 3;
		return usual.stream().filter(other -> other > coins * 1.02).count() >= enough ? 1 : 2;
	}


	/** What trees of this wood and about this size usually gave me, or null if I don't know. The middle one, so a rare drop changes nothing. */
	public Double usualWorth(TreeType type, int size, PriceSource source) {
		PriceTable latest = prices.latest();
		if (latest == null) return null;
		List<Double> usual = new ArrayList<>();
		for (JsonObject chop : rates.lastChops(type, 300)) {
			Double blocks = LogRates.number(chop, "tree_size");
			Double cut = LogRates.number(chop, "cut_percent");
			// Without its logs a gift looks worth far too little.
			if (blocks == null || Math.abs(blocks - size) > size * 0.1 || cut == null || cut < 100 || logsOf(chop, type) == null) continue;
			usual.add(coins(tallyOf(chop, type), latest, source));
		}
		usual.sort(null);
		return usual.isEmpty() ? null : usual.get(usual.size() / 2);
	}

	private Tally tallyOf(JsonObject line, TreeType type) {
		Tally tally = new Tally();
		countChop(line, Map.of(type, tally), null);
		return tally;
	}

	static double coins(Tally tally, PriceTable prices, PriceSource source) {
		return tally.items().entrySet().stream().map(item -> item.getValue().coins(source, prices.price(item.getKey(), source)))
				.filter(Objects::nonNull).mapToDouble(Double::doubleValue).sum();
	}

	private static void countReward(JsonObject reward, Tally tally, PriceTable prices) {
		String name = reward.get("name").getAsString();
		// Before 0.0.3, bonus_drops also had each drop a second time as "- name", and the mobs.
		if (NOT_ITEM.matcher(name).matches() || name.startsWith("- ") || GiftParser.MOB.matcher(name).matches()) return;

		long amount = 1; // "Stretching Sticks (10%)" has no amount.
		if (reward.has("amount")) {
			// "0-2" doesn't say how many I got, so it adds nothing.
			if (!reward.getAsJsonPrimitive("amount").isNumber()) return;
			amount = reward.get("amount").getAsLong();
		}
		GameItem item = GameItem.fromName(name);
		tally.add(item == null ? name : item.displayName(), amount, prices);
	}

	/** Such as {"fig": {"trees": 10, "items": {"Fig Log": 500}}}. */
	private static boolean countExtra(Path file, Map<TreeType, Tally> tallies) {
		if (!Files.exists(file)) return false;
		boolean added = false;
		try {
			JsonObject json = JsonParser.parseString(Files.readString(file)).getAsJsonObject();
			for (TreeType type : TreeType.values()) {
				if (!json.has(type.key())) continue;
				JsonObject wood = json.getAsJsonObject(type.key());
				Tally tally = tallies.get(type);
				added = true;
				tally.addTrees(wood.get("trees").getAsInt());
				wood.getAsJsonObject("items").entrySet().forEach(item -> addItem(tally, type, item.getKey(), item.getValue().getAsLong(), null));
			}
		} catch (IOException | RuntimeException e) {
			ModLog.LOGGER.warn("Could not read all of {}", file, e);
		}
		return added;
	}
}
