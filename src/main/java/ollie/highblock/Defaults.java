package ollie.highblock;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import ollie.highblock.core.SettingsJson;

/**
 * The recommended setup, from defaults.json in the jar. New players start with it. "gradlew makeDefaults" makes that file from
 * someone's settings.
 */
final class Defaults {
	static final String FILE = "/assets/highblock/defaults.json";

	private Defaults() {
	}

	static JsonObject read() {
		try (InputStream in = Defaults.class.getResourceAsStream(FILE)) {
			return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
		} catch (IOException e) {
			throw new IllegalStateException("The recommended setup is missing", e);
		}
	}

	/** For someone without settings. */
	static ModConfig fresh() {
		ModConfig config = new ModConfig();
		SettingsJson.write(read(), config);
		config.repair();
		return config;
	}
}
