package ollie.highblock.features.foraging.insights;

import com.google.gson.JsonObject;

/** Old lines of a file may lack what newer ones have. */
final class Lines {
	private Lines() {
	}

	static boolean has(JsonObject line, String name) {
		return line.has(name) && !line.get(name).isJsonNull();
	}
}
