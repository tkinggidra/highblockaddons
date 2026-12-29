package ollie.highblock;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import ollie.highblock.core.ConfigFile;
import ollie.highblock.core.SettingsJson;
import ollie.highblock.core.panel.PanelPosition;

import net.minecraft.SharedConstants;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.Bootstrap;

/**
 * Makes the recommended setup from someone's settings: ./gradlew makeDefaults -Pfrom=path/to/config.json
 * Without "from" it takes the values in the code. It only reads that file. Look at what changed before you commit it.
 */
final class MakeDefaults {
	static final Path FILE = Path.of("src/main/resources" + Defaults.FILE);
	/** Not for others: what is about one player, or was a choice of their own. Keys aren't in the settings at all. */
	private static final List<List<String>> PERSONAL = List.of(List.of("version"), List.of("askSetup"), List.of("newFeaturesOff"), List.of("general", "toldVersion"),
			List.of("foraging", "done", "advanced", "record"), List.of("foraging", "skyHanni", "ask"), List.of("foraging", "chat", "sweepHint"));
	/** Names of pictures. Everyone has the first ones, but a name of my own is a file on my computer. */
	private static final Set<String> PICTURES = Set.of("picture", "fig", "mangrove", "helix", "helixRed");
	private static final Set<String> FOR_EVERYONE = Set.of("", "void", "galaxy");

	private MakeDefaults() {
	}

	public static void main(String[] args) throws Exception {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
		Files.writeString(FILE, SettingsJson.text(from(args.length == 0 || args[0].isEmpty() ? null : Path.of(args[0]))) + "\n");
		System.out.println("Wrote " + FILE.toAbsolutePath());
		farPanels(Defaults.fresh()).forEach(System.out::println);
	}

	/** @param settings a config.json, or null for the values in the code */
	static JsonObject from(Path settings) {
		if (settings != null && !Files.exists(settings)) throw new IllegalArgumentException("There is no " + settings);
		ModConfig config = settings == null ? new ModConfig() : new ConfigFile<>(settings, ModConfig.class, MakeDefaults::refuseOld, () -> {
			throw new IllegalArgumentException("Can't read " + settings);
		}).config();
		config.repair();
		JsonObject json = SettingsJson.read(config);
		for (List<String> path : PERSONAL) {
			JsonObject at = json;
			for (String part : path.subList(0, path.size() - 1)) at = at.getAsJsonObject(part);
			at.remove(path.getLast());
		}
		clean(json);
		return json;
	}

	/**
	 * With GUI scale 4 a screen of 1920 x 1080 is only 480 x 270. A panel always stays on the screen, but one that is far from its
	 * anchor can end up on top of another there.
	 */
	static List<String> farPanels(ModConfig config) {
		return SettingsJson.paths(config).entrySet().stream().filter(entry -> entry.getKey() instanceof PanelPosition)
				.filter(entry -> {
					JsonObject position = SettingsJson.read(entry.getKey());
					return Math.abs(position.get("x").getAsInt()) > 480 / 3 || Math.abs(position.get("y").getAsInt()) > 270 / 3;
				}).map(entry -> "Look at " + entry.getValue().getLast() + " with GUI scale 4: it is far from its anchor").sorted().toList();
	}

	private static void clean(JsonObject json) {
		boolean places = json.has("tag") && json.has("fig"); // Island stats: x / y / z, not pictures.
		for (Map.Entry<String, JsonElement> entry : Set.copyOf(json.entrySet())) {
			JsonElement value = entry.getValue();
			if (value.isJsonObject()) clean(value.getAsJsonObject());
			// Only a panel can really have nothing: then it hangs from the screen. The rest are settings of older versions.
			else if (value.isJsonNull() && !entry.getKey().equals("parent")) json.remove(entry.getKey());
			else if (!places && PICTURES.contains(entry.getKey()) && !isForEveryone(value.getAsString())) json.addProperty(entry.getKey(), "");
		}
	}

	private static boolean isForEveryone(String picture) {
		Identifier block = Identifier.tryParse(picture);
		return FOR_EVERYONE.contains(picture) || block != null && BuiltInRegistries.BLOCK.containsKey(block);
	}

	/** The game itself upgrades old settings, and keeps a copy next to them. That must not happen here. */
	private static boolean refuseOld(JsonObject settings) {
		if (!settings.has("version")) throw new IllegalArgumentException("Start the game with these settings once, they are from an old version");
		return false;
	}
}
