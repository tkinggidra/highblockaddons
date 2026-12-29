package ollie.highblock.features.foraging;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import ollie.highblock.core.Island;
import ollie.highblock.core.ModLog;

/**
 * The trees that come with the mod, so nobody has to find them all first. There is one file per island in
 * assets/highblock/trees, such as moonglade_marsh.json: the part of trees.json about that island. For another island,
 * add its file.
 */
final class BuiltInTrees {
	private BuiltInTrees() {
	}

	static List<Tree> load() {
		List<Tree> trees = new ArrayList<>();
		for (Island island : Island.values()) {
			String file = "/assets/highblock/trees/" + island.key().replace(' ', '_') + ".json";
			try (InputStream stream = BuiltInTrees.class.getResourceAsStream(file)) {
				if (stream == null) continue; // Nobody made a map of it yet.
				JsonObject woods = JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
				trees.addAll(TreeStore.fromJson(island, woods));
			} catch (IOException | RuntimeException e) {
				ModLog.LOGGER.error("Could not read the built-in {}", file, e);
			}
		}
		return trees;
	}
}
