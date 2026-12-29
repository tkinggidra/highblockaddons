package ollie.highblock.features.foraging.insights;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import ollie.highblock.core.ChatText;
import ollie.highblock.core.MenuItem;
import ollie.highblock.core.ModLog;
import ollie.highblock.features.foraging.TreeType;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;

/**
 * What the menus of Swoop say: how many tree gifts I have, the milestones, and which part of a tree to cut first.
 * Kept in swoop.json, the gifts per profile. Gifts that I get later are added.
 */
public final class Swoop {
	/** @param steps the gifts that each milestone needs */
	public record Gifts(int count, List<Integer> steps) {
		/** Or 0 if I have them all. */
		public int next() {
			return steps.stream().filter(step -> step > count).min(Integer::compare).orElse(0);
		}
	}

	private static final int LOOK_EVERY_TICKS = 10;
	private static final Pattern MILESTONES = Pattern.compile("(\\w+) Tree Milestones");
	private static final Pattern NEEDS = Pattern.compile("Collect ([\\d,]+) Tree Gifts.*");
	private static final Pattern PROGRESS = Pattern.compile("(?:.*\\s)?([\\d,]+)/[\\d.,]+[kM]?");
	private static final Pattern TREES = Pattern.compile("(\\w+(?: \\w+)?) Trees?");
	private static final String STYLE = "Style: ";
	private static final String STYLES = "styles", PROFILES = "profiles";

	private final Path file;
	private final Supplier<String> profile;
	private final JsonObject saved;
	private int ticks;

	public Swoop(Path file, Supplier<String> profile) {
		this.file = file;
		this.profile = profile;
		saved = read(file);
	}

	public void tick(Minecraft client) {
		if (ticks++ % LOOK_EVERY_TICKS != 0 || !(client.gui.screen() instanceof AbstractContainerScreen<?> menu)) return;
		String title = ChatText.plain(menu.getTitle()).strip();
		if (!title.equals("Swoop") && !MILESTONES.matcher(title).matches()) return;
		look(title, MenuItem.in(menu));
	}

	void look(String title, List<MenuItem> items) {
		Matcher milestones = MILESTONES.matcher(title);
		if (milestones.matches()) {
			TreeType type = TreeType.fromName(milestones.group(1));
			Gifts gifts = gifts(items);
			if (type == null || gifts == null || profile.get() == null || gifts.equals(gifts(type))) return;
			put(type, gifts);
			save();
			return;
		}
		boolean changed = false;
		for (MenuItem item : items) {
			Matcher trees = TREES.matcher(item.name());
			TreeType type = trees.matches() ? TreeType.fromName(trees.group(1)) : null;
			String style = type == null ? null : style(item.lore());
			if (style == null || style.equals(style(type))) continue;
			part(saved, STYLES).addProperty(type.key(), style);
			changed = true;
		}
		if (changed) save();
	}

	/** A long one goes on on the next lines, until an empty one. The toughness of a part is in brackets. */
	private static String style(List<String> lore) {
		StringBuilder style = new StringBuilder();
		for (String line : lore) {
			if (line.startsWith(STYLE)) style.append(line.substring(STYLE.length()));
			else if (!style.isEmpty() && line.isEmpty()) break;
			else if (!style.isEmpty()) style.append(' ').append(line);
		}
		return style.isEmpty() ? null : style.toString().replaceAll("\\s*\\([^)]*\\)", "").strip();
	}

	/** Null while the menu is still empty. */
	private static Gifts gifts(List<MenuItem> items) {
		Integer count = null;
		List<Integer> steps = new ArrayList<>();
		for (MenuItem item : items) {
			if (!item.name().contains("Tree Milestone ")) continue;
			for (String line : item.lore()) {
				Matcher needs = NEEDS.matcher(line), progress = PROGRESS.matcher(line);
				if (needs.matches()) steps.add(number(needs.group(1)));
				// It is the same number on each of them, unless one stops at what it needs.
				else if (progress.matches()) count = Math.max(count == null ? 0 : count, number(progress.group(1)));
			}
		}
		steps.sort(null);
		return count == null || steps.isEmpty() ? null : new Gifts(count, steps);
	}

	/** After each gift. */
	public void onTree(JsonObject line) {
		TreeType type = TreeType.fromLine(line).orElse(null);
		Gifts gifts = type == null ? null : gifts(type);
		if (gifts == null) return; // Without the menu our own count would be far too low.
		put(type, new Gifts(gifts.count() + 1, gifts.steps()));
		save();
	}

	/** Null if I never opened that menu with this profile. */
	public Gifts gifts(TreeType type) {
		if (profile.get() == null) return null;
		JsonElement gifts = part(part(saved, PROFILES), profile.get()).get(type.key());
		try {
			return gifts == null ? null : new Gifts(gifts.getAsJsonObject().get("gifts").getAsInt(),
					gifts.getAsJsonObject().getAsJsonArray("steps").asList().stream().map(JsonElement::getAsInt).toList());
		} catch (RuntimeException e) {
			return null; // Damaged. The menu repairs it.
		}
	}

	/** Such as "Trunk \u2192 Branches", or null if I never opened the menu. */
	public String style(TreeType type) {
		JsonElement style = part(saved, STYLES).get(type.key());
		return style == null || !style.isJsonPrimitive() ? null : style.getAsString();
	}

	private void put(TreeType type, Gifts gifts) {
		JsonObject json = new JsonObject();
		json.addProperty("gifts", gifts.count());
		JsonArray steps = new JsonArray();
		gifts.steps().forEach(steps::add);
		json.add("steps", steps);
		part(part(saved, PROFILES), profile.get()).add(type.key(), json);
	}

	private static JsonObject part(JsonObject json, String name) {
		if (!json.has(name) || !json.get(name).isJsonObject()) json.add(name, new JsonObject());
		return json.getAsJsonObject(name);
	}

	private static int number(String text) {
		return Integer.parseInt(text.replace(",", ""));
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

	private void save() {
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
