package ollie.highblock;

import java.util.Map;

import com.google.gson.JsonElement;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;

import ollie.highblock.core.ModLog;

/**
 * In 0.0.17 the settings were grouped in another way. This moves what I had chosen to its new place, before the file is
 * read. Everything it doesn't know or can't read is left alone, and gets its default value later.
 */
final class SettingsUpgrade {
	/** Goes up when settings move again. */
	static final int VERSION = 2;

	/** The colours before 0.0.17, as they were saved, after "0:opacity:". */
	private static final Map<String, String> OLD_TREES = Map.of("bigFig", "85:255:85", "mediumFig", "255:255:85", "smallFig", "170:170:170",
			"mangrove", "255:85:85", "helix", "85:255:255");
	/** The Done colour each set had: nearly the colour of some trees, so it has a new one now. */
	private static final Map<String, String> OLD_DONE = Map.of("CLASSIC", "0:150:61:255:61", "ICE", "0:150:184:255:240", "PASTEL", "0:150:155:245:155",
			"NEON", "0:150:57:255:20", "COLOUR_BLIND", "0:150:86:180:233");
	private static final int OLD_STRENGTH = 50;

	private SettingsUpgrade() {
	}

	/** Changes the settings if they are old. Returns whether they were. */
	static boolean upgrade(JsonObject settings) {
		if (settings.has("version")) return false;
		settings.addProperty("version", VERSION);
		try {
			JsonObject foraging = object(settings, "foraging");
			if (foraging != null) upgradeForaging(foraging);
		} catch (RuntimeException e) {
			ModLog.LOGGER.warn("Could not move all settings to their new place", e);
		}
		return true;
	}

	private static void upgradeForaging(JsonObject foraging) {
		JsonObject highlight = take(foraging, "highlight");
		JsonObject regrow = take(foraging, "regrow");
		JsonObject sounds = take(foraging, "sounds");
		foraging.remove("bestHit");

		JsonObject trees = child(foraging, "trees");
		move(highlight, "show", trees, "highlight");
		move(highlight, "colourBySize", trees, "colourBySize");
		move(regrow, "show", trees, "tags");
		move(regrow, "count", trees, "tagCount");
		move(regrow, "size", trees, "tagSize");
		move(regrow, "next", trees, "next");

		JsonObject done = child(foraging, "done");
		JsonObject advanced = child(done, "advanced");
		move(done, "fallsAt", advanced, "fallsAt");
		move(regrow, "record", advanced, "record");
		move(sounds, "done", done, "sound");
		move(sounds, "notDone", done, "notDoneSound");
		move(sounds, "next", done, "nextSound");

		JsonObject colors = child(foraging, "colors");
		colors.remove("bestHit");
		move(foraging, "looks", colors, "looks");
		int strength = highlight.has("strength") ? Math.clamp(highlight.get("strength").getAsInt(), 10, 100) : OLD_STRENGTH;
		OLD_TREES.forEach((name, rgb) -> weaken(child(colors, name), rgb, strength));
		newDoneColor(colors);

		JsonObject chat = child(foraging, "chat");
		move(chat, "customFormat", child(chat, "custom"), "format");
	}

	/** The strength of the tree highlight was a slider of its own. Now it is only the opacity of the colour, so it goes in there. */
	private static void weaken(JsonObject color, String usual, int strength) {
		String fill = color.has("fill") ? color.get("fill").getAsString() : "0:255:" + usual;
		String[] parts = fill.split(":");
		if (parts.length != 5 || !parts[1].matches("\\d{1,3}")) return; // Not a colour. It gets the usual one later.
		parts[1] = Integer.toString(Math.round(Integer.parseInt(parts[1]) * strength / 100f));
		color.addProperty("fill", String.join(":", parts));
	}

	/** Only if I never picked my own. With null it gets the new one of its set. */
	private static void newDoneColor(JsonObject colors) {
		JsonObject done = object(colors, "done");
		if (done == null || !done.has("fill")) return;
		boolean ownOutline = done.has("ownOutline") && done.get("ownOutline").getAsBoolean();
		if (!ownOutline && OLD_DONE.containsValue(done.get("fill").getAsString())) colors.add("done", JsonNull.INSTANCE);
	}

	private static JsonObject object(JsonObject parent, String name) {
		JsonElement found = parent.get(name);
		return found != null && found.isJsonObject() ? found.getAsJsonObject() : null;
	}

	/** Makes it if it isn't there. */
	private static JsonObject child(JsonObject parent, String name) {
		if (object(parent, name) == null) parent.add(name, new JsonObject());
		return object(parent, name);
	}

	private static JsonObject take(JsonObject parent, String name) {
		JsonObject found = object(parent, name);
		parent.remove(name);
		return found == null ? new JsonObject() : found;
	}

	private static void move(JsonObject from, String name, JsonObject to, String newName) {
		JsonElement value = from.remove(name);
		if (value != null) to.add(newName, value);
	}
}
