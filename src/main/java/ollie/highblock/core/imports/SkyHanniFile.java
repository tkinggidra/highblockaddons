package ollie.highblock.core.imports;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.UUID;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

/** Reads what SkyHanni saved about one of my profiles. It only ever reads that file. */
public class SkyHanniFile {
	private static final int TRIES = 3;

	private final Path file;

	/** @param file SkyHanni's config.json */
	public SkyHanniFile(Path file) {
		this.file = file;
	}

	/**
	 * @param savedMs when SkyHanni saved it, in ms since 1970
	 * @param data    everything it knows about the profile
	 */
	public record Profile(long savedMs, JsonObject data) {
	}

	/**
	 * @param player  me, since the file has every account that played here
	 * @param profile such as "Papaya"
	 * @return null if SkyHanni has nothing for it
	 * @throws IOException      if the file can't be read
	 * @throws RuntimeException if it doesn't look as expected
	 */
	public Profile read(UUID player, String profile) throws IOException {
		if (!Files.exists(file)) return null;
		for (int i = 0; i < TRIES; i++) {
			long saved = Files.getLastModifiedTime(file).toMillis();
			String text = Files.readString(file);
			// SkyHanni saved it while we were reading.
			if (Files.getLastModifiedTime(file).toMillis() != saved) continue;

			JsonObject players = JsonParser.parseString(text).getAsJsonObject().getAsJsonObject("storage").getAsJsonObject("players");
			JsonObject me = players.getAsJsonObject(player.toString());
			if (me == null) return null;
			for (Map.Entry<String, JsonElement> entry : me.getAsJsonObject("profiles").entrySet()) {
				if (entry.getKey().equalsIgnoreCase(profile)) return new Profile(saved, entry.getValue().getAsJsonObject());
			}
			return null;
		}
		throw new IOException(file + " kept changing");
	}
}
