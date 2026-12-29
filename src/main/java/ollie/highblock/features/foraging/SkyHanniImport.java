package ollie.highblock.features.foraging;

import java.io.IOException;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import ollie.highblock.core.ModLog;
import ollie.highblock.core.ProfileDetector;
import ollie.highblock.core.imports.QuestionScreen;
import ollie.highblock.core.imports.SkyHanniFile;
import ollie.highblock.core.imports.Snapshot;
import ollie.highblock.core.imports.Snapshots;
import ollie.highblock.core.panel.Choice;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

/** Takes over the counts of SkyHanni's foraging tracker, once I say yes. */
public class SkyHanniImport {
	/** SkyHanni's names for shards are those of the attribute they give. */
	private static final Map<String, GameItem> SHARDS = Map.of(
			"ATTRIBUTE_SHARD_CHOP;1", GameItem.HUMMINGBIRD_SHARD, "ATTRIBUTE_SHARD_REPTILOID;1", GameItem.CHAMELEON_SHARD);
	/** "KARMA;1" is Hypixel's ENCHANTMENT_KARMA_1. */
	private static final Pattern WITH_LEVEL = Pattern.compile("([A-Z_]+);(\\d+)");

	private final ProfileDetector profiles;
	private final Snapshots snapshots;
	private final SkyHanniFile skyHanni;
	private final Tracker tracker;
	private final ForagingConfig.ImportPage settings;
	private final Runnable saveSettings;
	/** The profiles I was asked about since the game started. */
	private final Set<String> asked = new HashSet<>();

	/** @param saveSettings called when I never want to be asked again */
	public SkyHanniImport(ProfileDetector profiles, Snapshots snapshots, SkyHanniFile skyHanni, Tracker tracker,
			ForagingConfig.ImportPage settings, Runnable saveSettings) {
		this.profiles = profiles;
		this.snapshots = snapshots;
		this.skyHanni = skyHanni;
		this.tracker = tracker;
		this.settings = settings;
		this.saveSettings = saveSettings;
	}

	/** Call every tick. Asks once per profile, and only when no other screen is open. */
	public void tick(Minecraft client) {
		String profile = profiles.current();
		if (profile == null || !settings.ask || client.player == null || client.gui.screen() != null || !asked.add(profile)) return;
		if (snapshots.get(profile) != null) return;
		Snapshot found = read(client.getUser().getProfileId(), profile);
		if (found != null) ask(client, found);
	}

	/** For the button on the settings screen, which also works after "Never". */
	public void askNow() {
		Minecraft client = Minecraft.getInstance();
		String profile = profiles.current();
		if (profile == null) {
			tell(client, "Join SkyBlock first, so I know which profile to import");
			return;
		}
		Snapshot found = read(client.getUser().getProfileId(), profile);
		if (found == null) {
			tell(client, "SkyHanni has no foraging data I can read for " + profile);
		} else {
			ask(client, found);
		}
	}

	private void ask(Minecraft client, Snapshot found) {
		String trees = Arrays.stream(TreeType.values()).filter(type -> found.groups().containsKey(type.key()))
				.map(type -> String.format(Locale.ROOT, "%,d %s", found.groups().get(type.key()).count(), type.displayName()))
				.collect(Collectors.joining(", "));
		client.gui.setScreen(new QuestionScreen("Import from SkyHanni?", List.of(
				"SkyHanni counted these trees on " + found.profile() + ":", trees,
				"Total will then show that, plus what you log from now on. Your older logs stay saved but aren't counted. You can undo it in the settings."),
				List.of(Choice.action("Import", () -> tell(client, accept(found))),
						Choice.action("Not now", () -> { }),
						Choice.action("Never", () -> {
							settings.ask = false;
							saveSettings.run();
						}))));
	}

	/** Returns the message to show me. */
	String accept(Snapshot found) {
		try {
			snapshots.put(found);
		} catch (IOException e) {
			ModLog.LOGGER.error("Could not save the import", e);
			return "Could not save the import, see the log";
		}
		tracker.recount();
		found.groups().forEach((wood, counts) -> {
			if (!counts.other().isEmpty()) ModLog.LOGGER.info("Imported from {} but not shown for {}: {}", found.source(), wood, counts.other());
		});
		return "Imported " + found.source() + " for " + found.profile();
	}

	/** Takes the import of this profile out again. Returns the message to show me. */
	public String undo() {
		String profile = profiles.current();
		if (profile == null) return "Join SkyBlock first, so I know which profile you mean";
		if (snapshots.get(profile) == null) return "There is no import for " + profile;
		try {
			snapshots.remove(profile);
		} catch (IOException e) {
			ModLog.LOGGER.error("Could not undo the import", e);
			return "Could not undo the import, see the log";
		}
		tracker.recount();
		return "Import undone for " + profile;
	}

	public void undoNow() {
		tell(Minecraft.getInstance(), undo());
	}

	private static void tell(Minecraft client, String message) {
		client.gui.setScreen(null); // The settings would cover it.
		if (client.player != null) client.player.sendOverlayMessage(Component.literal(message));
	}

	/** Returns null if there is nothing to import. If only part of it can be read, that is nothing too. */
	Snapshot read(UUID player, String profile) {
		try {
			SkyHanniFile.Profile saved = skyHanni.read(player, profile);
			if (saved == null) return null;
			JsonObject foraging = saved.data().getAsJsonObject("foraging");
			if (foraging == null || !foraging.has("trackerData")) return null;
			Map<String, Snapshot.Counts> woods = convert(foraging.getAsJsonObject("trackerData"));
			if (woods.isEmpty()) return null;
			return new Snapshot(profile, "SkyHanni " + version(), System.currentTimeMillis(), saved.savedMs(), woods);
		} catch (IOException | RuntimeException e) {
			ModLog.LOGGER.warn("Could not read SkyHanni's foraging data, so there is nothing to import: {}", e.toString());
			return null;
		}
	}

	private static String version() {
		return FabricLoader.getInstance().getModContainer("skyhanni")
				.map(mod -> mod.getMetadata().getVersion().getFriendlyString()).orElse("(unknown version)");
	}

	/** Throws a RuntimeException for anything it doesn't expect, such as a new wood. */
	private static Map<String, Snapshot.Counts> convert(JsonObject tracker) {
		JsonObject trees = tracker.getAsJsonObject("treesCut");
		JsonObject items = tracker.getAsJsonObject("bucketedItems");
		Set<String> woods = new HashSet<>(trees.keySet());
		woods.addAll(items.keySet());

		Map<String, Snapshot.Counts> groups = new HashMap<>();
		for (String wood : woods) {
			TreeType type = TreeType.valueOf(wood);
			Map<String, Long> known = new HashMap<>();
			Map<String, Long> other = new HashMap<>();
			if (items.has(wood)) {
				for (Map.Entry<String, JsonElement> item : items.getAsJsonObject(wood).entrySet()) {
					long amount = item.getValue().getAsJsonObject().get("totalAmount").getAsLong();
					String name = nameOf(item.getKey(), type);
					if (name == null) other.put(item.getKey(), amount);
					else known.merge(name, amount, Long::sum);
				}
			}
			groups.put(type.key(), new Snapshot.Counts(trees.has(wood) ? trees.get(wood).getAsInt() : 0, known, other));
		}
		return groups;
	}

	/** Our name for one of SkyHanni's items, or null if we have none. */
	static String nameOf(String id, TreeType type) {
		for (String log : List.of(type.logName(), type.enchantedLogName())) {
			if (id.equals(log.toUpperCase(Locale.ROOT).replace(' ', '_'))) return log;
		}
		if (SHARDS.containsKey(id)) return SHARDS.get(id).displayName();
		Matcher level = WITH_LEVEL.matcher(id);
		String enchantment = level.matches() ? "ENCHANTMENT_" + level.group(1) + "_" + level.group(2) : null;
		for (GameItem item : GameItem.values()) {
			if (item.hypixelId().equals(id) || item.hypixelId().equals(enchantment)) return item.displayName();
		}
		return null;
	}
}
