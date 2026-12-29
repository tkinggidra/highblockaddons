package ollie.highblock.features.foraging.levels;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.function.LongSupplier;
import java.util.function.Supplier;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;

import ollie.highblock.core.ChatText;
import ollie.highblock.core.MenuItem;
import ollie.highblock.core.ModChat;
import ollie.highblock.core.ModLog;
import ollie.highblock.core.Moment;
import ollie.highblock.core.SessionClock;
import ollie.highblock.core.imports.SkyHanniFile;
import ollie.highblock.core.panel.PanelStyle;
import ollie.highblock.features.foraging.PanelLine;
import ollie.highblock.features.foraging.TreeType;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;

/** My foraging level past 57 and my foraging weight. Kept per profile in levels.json. */
public class Levels {
	private static final int LOOK_EVERY_TICKS = 10;
	/** Their menus have my contest bests. */
	private static final Set<String> SISTERS = Set.of("Agatha", "Miria");
	private static final String BEST = "contest_best_";
	private static final long SAVE_EVERY_MS = 30_000;
	/** Before this, XP per hour jumps around too much. */
	private static final long LEAST_MS = 60_000;

	private final LevelsConfig config;
	private final Path file;
	private final Supplier<String> profile;
	private final SkyHanniFile skyHanni;
	private final LongSupplier pauseAfterMs;
	private final JsonObject saved;
	private String current;
	private XpCounter xp = new XpCounter(null);
	private SessionClock clock;
	private final Map<TreeType, Double> logs = new EnumMap<>(TreeType.class);
	private final Map<TreeType, Long> bests = new EnumMap<>(TreeType.class);
	/** Whether all its milestones are done, or null if we don't know. */
	private final Function<TreeType, Boolean> maxed;
	private ForagingWeight.Score score;
	/** The woods of which we only know what my whole co-op has. */
	private final Set<TreeType> shared = EnumSet.noneOf(TreeType.class);
	/** The highest I reached, so no level up shows twice. -1 if we don't know. */
	private int reached = -1;
	private LevelStats stats = new LevelStats();
	private boolean changed;
	private Moment savedAt = Moment.now();
	private int ticks;

	public Levels(LevelsConfig config, Path file, Supplier<String> profile, SkyHanniFile skyHanni, Function<TreeType, Boolean> maxed, LongSupplier pauseAfterMs) {
		this.config = config;
		this.file = file;
		this.profile = profile;
		this.skyHanni = skyHanni;
		this.maxed = maxed;
		this.pauseAfterMs = pauseAfterMs;
		clock = new SessionClock(pauseAfterMs);
		saved = read(file);
	}

	public void tick(Minecraft client) {
		String now = profile.get();
		if (now != null && !now.equals(current)) open(client, now);
		if (current == null) return;
		stats.time(clock.elapsedMs(Moment.now()));
		if (ticks % LOOK_EVERY_TICKS == 0) weigh();
		checkLevel();
		if (ticks++ % LOOK_EVERY_TICKS == 0 && client.gui.screen() instanceof AbstractContainerScreen<?> menu) {
			look(ChatText.plain(menu.getTitle()).strip(), MenuItem.in(menu), client.getUser().getName());
		}
		if (changed && Moment.now().msSince(savedAt) >= SAVE_EVERY_MS) save();
	}

	void weigh() {
		ForagingWeight.Score now = ForagingWeight.of(logs, bests, maxed);
		// A part that we just read for the first time isn't something I earned on this level.
		if (score != null && now != null && now.known() != score.known()) stats.shift(now.total() - score.total());
		score = now;
		stats.weight(weight());
	}

	private Double weight() {
		return score == null ? null : score.total();
	}

	void open(Minecraft client, String name) {
		save();
		current = name;
		JsonObject mine = saved.has(name) && saved.get(name).isJsonObject() ? saved.getAsJsonObject(name) : new JsonObject();
		xp = new XpCounter(number(mine, "xp") == null ? null : number(mine, "xp").longValue());
		clock = new SessionClock(pauseAfterMs);
		stats = LevelStats.load(mine.get("this_level"));
		Double version = number(mine, "weight_version");
		if (version == null || version != ForagingWeight.VERSION) stats.forgetWeight();
		score = null;
		logs.clear();
		bests.clear();
		for (TreeType type : TreeType.values()) {
			Double amount = number(mine, type.key());
			if (amount != null) logs.put(type, amount);
			Double best = number(mine, BEST + type.key());
			if (best != null) bests.put(type, best.longValue());
		}
		shared.clear();
		// Before 1.0.0-rc6 it was one answer for all woods.
		if (mine.has("coop")) logs.keySet().stream().filter(type -> !mine.get("coop").isJsonArray() || mine.getAsJsonArray("coop").contains(new JsonPrimitive(type.key()))).forEach(shared::add);
		if (xp.total() == null) askSkyHanni(client, name);
		Double before = number(mine, "reached_level");
		if (xp.total() == null) reached = -1;
		else reached = Math.max(ForagingLevels.of(xp.total()).level(), before == null ? ForagingLevels.shownBefore(xp.total()) : before.intValue());
	}

	/** It has counted my XP for a long time. Only read once: from then on we count ourselves. */
	private void askSkyHanni(Minecraft client, String name) {
		try {
			SkyHanniFile.Profile known = skyHanni.read(client.getUser().getProfileId(), name);
			if (known == null) return;
			JsonObject foraging = known.data().getAsJsonObject("skills").getAsJsonObject("skillData").getAsJsonObject("FORAGING");
			if (foraging == null || !foraging.has("totalXp")) return;
			xp.seed(foraging.get("totalXp").getAsLong());
			changed = true;
		} catch (IOException | RuntimeException e) {
			ModLog.LOGGER.info("SkyHanni has no foraging XP for us: {}", e.toString());
		}
	}

	/** The line above the hotbar. */
	public void onBar(String text) {
		if (current != null && xp.onBar(text)) changed = true;
	}

	/** @param text of a chat message, without colours */
	public void onChat(String text) {
		ContestBest best = current == null ? null : ContestBest.read(text);
		if (best == null || best.logs() <= bests.getOrDefault(best.type(), 0L)) return;
		best(best);
	}

	/** For /highblock weight. */
	public List<String> weightLines() {
		return current == null ? List.of("Join SkyBlock first") : ForagingWeight.lines(logs, bests, ForagingWeight.of(logs, bests, maxed));
	}

	public void onHit() {
		clock.hit(Moment.now());
	}

	/** @param line as it was added to chops.jsonl */
	public void onTree(JsonObject line) {
		if (current == null) return;
		stats.onTree();
		for (JsonElement element : line.getAsJsonArray("rewards")) {
			JsonObject reward = element.getAsJsonObject();
			if ("Foraging Experience".equals(reward.get("name").getAsString()) && number(reward, "amount") != null) xp.onGift(number(reward, "amount").longValue());
		}
		TreeType type = line.get("tree_type").isJsonNull() ? null : TreeType.fromName(line.get("tree_type").getAsString());
		Double gained = number(line, "estimated_logs");
		if (type != null && gained != null && logs.containsKey(type)) logs.merge(type, gained, Double::sum);
		changed = true;
	}

	private void checkLevel() {
		if (xp.total() == null) return;
		int now = ForagingLevels.of(xp.total()).level();
		if (reached >= 0 && now > reached) {
			weigh();
			Double weight = weight();
			if (now > ForagingLevels.HIGHEST) levelUp(now, stats.stats(weight, ForagingLevels.step(now + 1)));
			stats.restart(weight);
			changed = true;
		}
		reached = Math.max(reached, now);
	}

	private void levelUp(int now, LevelUpMessage.Stats how) {
		if (!config.levelUp) return;
		config.sound.play();
		LevelUpMessage.lines(now, how).forEach(ModChat::show);
	}

	/** For /highblock demo. */
	public void demo() {
		int next = Math.max(reached, ForagingLevels.HIGHEST) + 1;
		levelUp(next, stats.stats(weight(), ForagingLevels.step(next + 1)));
	}

	/** @param me my name */
	void look(String title, List<MenuItem> items, String me) {
		boolean collections = title.endsWith("Collection") || title.endsWith("Collections");
		for (MenuItem item : items) {
			if (collections) collected(CollectionReader.read(item.name(), item.lore(), me));
			else if (title.equals("Your Skills") && item.name().startsWith("Foraging")) skill(item.lore());
			else if (SISTERS.contains(title)) item.lore().stream().map(ContestBest::fromMenu).filter(Objects::nonNull).forEach(this::best);
		}
	}

	private void collected(CollectionReader.Collected found) {
		if (found == null || !found.exact() && logs.containsKey(found.type())) return;
		if (Double.valueOf(found.logs()).equals(logs.get(found.type())) && found.mine() != shared.contains(found.type())) return;
		boolean other = logs.containsKey(found.type()) && found.mine() == shared.contains(found.type());
		weigh();
		Double before = weight();
		logs.put(found.type(), (double) found.logs());
		if (found.mine()) shared.remove(found.type());
		else shared.add(found.type());
		weigh();
		// Mine instead of all of ours: I didn't lose those logs just now.
		if (other && before != null && weight() != null) stats.shift(weight() - before);
		changed = true;
	}

	/** At the highest level the menu tells all my XP. */
	private void skill(List<String> lore) {
		int at = lore.indexOf("Max Skill level reached!") + 1;
		if (at == 0 || at >= lore.size() || !lore.get(at).matches("[\\d,]+(\\.\\d+)?")) return;
		if (xp.onMenu((long) Double.parseDouble(lore.get(at).replace(",", "")))) changed = true;
	}

	private void best(ContestBest best) {
		if (!Long.valueOf(best.logs()).equals(bests.put(best.type(), best.logs()))) changed = true;
	}

	/** What goes on the tracker panel. */
	public List<PanelLine> lines() {
		List<PanelLine> lines = new ArrayList<>();
		if (current == null) return lines;
		if (config.level && xp.total() != null) {
			ForagingLevels.Level now = ForagingLevels.of(xp.total());
			lines.add(new PanelLine(String.format(Locale.ROOT, "Foraging %.2f", Math.floor(now.exact() * 100) / 100), shorten(now.into()) + " / " + shorten(now.needed()), PanelStyle.LEVEL));
			long ms = clock.elapsedMs(Moment.now());
			double perHour = ms < LEAST_MS ? 0 : xp.gained() * 3_600_000.0 / ms;
			if (perHour > 0) lines.add(new PanelLine("To " + (now.level() + 1) + ": " + left(now.left(), perHour), shorten(Math.round(perHour)) + " XP/h", PanelStyle.LEVEL));
		}
		Double weight = config.weight ? weight() : null;
		if (weight != null) lines.add(new PanelLine("Weight" + (shared.stream().anyMatch(ForagingWeight::counts) ? " (co-op)" : ""), String.format(Locale.ROOT, "%,.2f", weight), PanelStyle.WEIGHT));
		else if (config.weight && !ForagingWeight.missing(logs).isEmpty()) lines.add(new PanelLine("Weight", ForagingWeight.toOpen(logs)));
		return lines;
	}

	private String left(long left, double perHour) {
		long minutes = Math.round(left / perHour * 60);
		String time = minutes >= 60 ? minutes / 60 + "h " + minutes % 60 + "m" : minutes + "m";
		return xp.perTree() <= 0 ? time : time + String.format(Locale.ROOT, ", %,d trees", Math.round(Math.ceil(left / xp.perTree())));
	}

	static String shorten(long xp) {
		if (xp >= 1_000_000) return String.format(Locale.ROOT, "%.2fM", xp / 1e6);
		return xp >= 1000 ? String.format(Locale.ROOT, "%.1fk", xp / 1e3) : String.valueOf(xp);
	}

	private static Double number(JsonObject json, String key) {
		JsonElement value = json.get(key);
		return value != null && value.isJsonPrimitive() && value.getAsJsonPrimitive().isNumber() ? value.getAsDouble() : null;
	}

	private static JsonObject read(Path file) {
		if (!Files.exists(file)) return new JsonObject();
		try {
			return JsonParser.parseString(Files.readString(file)).getAsJsonObject();
		} catch (IOException | RuntimeException e) {
			ModLog.LOGGER.warn("Could not read {}", file, e);
			return new JsonObject();
		}
	}

	/** Also call when the game stops. */
	public void save() {
		if (current == null || !changed) return;
		changed = false;
		savedAt = Moment.now();
		JsonObject mine = new JsonObject();
		mine.addProperty("xp", xp.total());
		if (reached >= 0) mine.addProperty("reached_level", reached);
		logs.forEach((type, amount) -> mine.addProperty(type.key(), amount));
		bests.forEach((type, best) -> mine.addProperty(BEST + type.key(), best));
		if (!shared.isEmpty()) {
			JsonArray woods = new JsonArray();
			shared.forEach(type -> woods.add(type.key()));
			mine.add("coop", woods);
		}
		mine.addProperty("weight_version", ForagingWeight.VERSION);
		mine.addProperty("weight", weight());
		mine.add("this_level", stats.save());
		saved.add(current, mine);
		try {
			Files.createDirectories(file.getParent());
			Path fresh = file.resolveSibling(file.getFileName() + ".new");
			Files.writeString(fresh, saved.toString());
			Files.move(fresh, file, StandardCopyOption.REPLACE_EXISTING);
		} catch (IOException e) {
			ModLog.LOGGER.error("Could not save {}", file, e);
		}
	}
}
