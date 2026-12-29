package ollie.highblock.features.foraging.sessions;

import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.function.Supplier;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import ollie.highblock.core.JsonLines;
import ollie.highblock.core.ModChat;
import ollie.highblock.features.foraging.PanelLine;
import ollie.highblock.features.foraging.Tracker;

/** The trees of today, the time between trees, and what I did before. */
public class Sessions {
	private static final int DAILY = 250;
	private static final int SHOWN = 5;
	private static final int DROPS_SHOWN = 10;
	/** A longer way than this was a break, not a way. */
	private static final long LONGEST_WAY_MS = 60_000;

	private final SessionsConfig config;
	private final JsonLines sessions;
	private final JsonLines chops;
	private final Supplier<String> profile;
	private int today;
	private long day;
	private String dayProfile;

	/**
	 * @param chops chops.jsonl
	 */
	public Sessions(SessionsConfig config, JsonLines sessions, JsonLines chops, Supplier<String> profile) {
		this.config = config;
		this.sessions = sessions;
		this.chops = chops;
		this.profile = profile;
	}

	/** After a tree was added to chops.jsonl. */
	public void onTree() {
		if (isToday(System.currentTimeMillis())) today++;
	}

	/** How long I needed to get to this tree, or 0 if that isn't known or it was a break. */
	public static long wayMs(JsonObject line) {
		JsonElement way = line.get("travel_ms");
		return way == null || way.isJsonNull() || way.getAsLong() < 0 || way.getAsLong() > LONGEST_WAY_MS ? 0 : way.getAsLong();
	}

	/** Whether the count of today is still about today. If not, it is counted again from the file. */
	private boolean isToday(long now) {
		long start = History.dayStart(now);
		if (start == day && Objects.equals(profile.get(), dayProfile)) return true;
		day = start;
		dayProfile = profile.get();
		today = countSince(chops.readAll(), start, dayProfile);
		return false;
	}

	static int countSince(List<JsonObject> chops, long start, String profile) {
		int count = 0;
		for (JsonObject line : chops) {
			JsonElement at = line.get("gift_ms"), on = line.get("profile");
			if (at == null || at.isJsonNull() || at.getAsLong() < start) continue;
			if (on != null && !on.isJsonNull() && on.getAsString().equalsIgnoreCase(profile)) count++;
		}
		return count;
	}

	/** Call every tick. */
	public void tick() {
		if (profile.get() == null) return;
		isToday(System.currentTimeMillis());
	}

	public List<PanelLine> lines() {
		List<PanelLine> lines = new ArrayList<>();
		if (config.dailyTrees && today < DAILY) lines.add(new PanelLine("Trees today", today + " / " + DAILY));
		return lines;
	}

	/** When I leave the foraging islands or close the game. */
	public void save(int felled, long choppedMs, long betweenMs, double earned, List<String> drops) {
		sessions.append(new History.Session(System.currentTimeMillis(), profile.get(), felled, choppedMs, betweenMs, earned, drops).toJson());
	}

	/** /highblock history */
	public void showHistory() {
		String mine = profile.get();
		List<History.Session> all = sessions.readAll().stream().map(History.Session::from).filter(Objects::nonNull)
				.filter(session -> mine == null || mine.equalsIgnoreCase(session.profile())).toList();
		ModChat.show(ModChat.line("Your last sessions" + (mine == null ? "" : " on " + mine) + "  ").copy().append(ModChat.settings("levels/wasted")));
		History.lines(all, SHOWN, ZoneId.systemDefault(), config.wasted).forEach(line -> ModChat.show(ModChat.line(line)));
	}

	/** /highblock drops */
	public void showDrops() {
		String mine = profile.get();
		List<History.Drop> drops = drops(chops.readAll(), mine);
		ModChat.show(ModChat.line(drops.isEmpty() ? "No rare drops yet." : "Your last rare drops"));
		for (History.Drop drop : drops.subList(0, Math.min(DROPS_SHOWN, drops.size()))) {
			ModChat.show(ModChat.line(String.format(Locale.ROOT, "%s: %s, %,d trees ago", History.day(drop.atMs(), ZoneId.systemDefault()), drop.name(), drop.treesAfter())));
		}
	}

	/** Newest first. */
	static List<History.Drop> drops(List<JsonObject> chops, String profile) {
		List<History.Drop> drops = new ArrayList<>();
		int after = 0;
		for (JsonObject line : chops.reversed()) {
			JsonElement on = line.get("profile");
			if (profile != null && on != null && !on.isJsonNull() && !on.getAsString().equalsIgnoreCase(profile)) continue;
			try {
				for (String name : Tracker.rareDrops(line)) drops.add(new History.Drop(name, line.get("gift_ms").getAsLong(), after));
			} catch (RuntimeException e) {
				continue; // A damaged line.
			}
			after++;
		}
		return drops;
	}
}
