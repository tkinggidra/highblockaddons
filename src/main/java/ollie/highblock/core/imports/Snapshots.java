package ollie.highblock.core.imports;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;

import ollie.highblock.core.BrokenFile;

/** The imported counts of a feature, in a file of their own. One for each profile, so importing again replaces it. */
public class Snapshots {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

	private final Path file;
	/** By profile name in lower case, since other mods don't all write it the same. */
	private final Map<String, Snapshot> all;

	public Snapshots(Path file) {
		this.file = file;
		this.all = load(file);
	}

	private static Map<String, Snapshot> load(Path file) {
		if (!Files.exists(file)) return new TreeMap<>();
		try {
			Map<String, Snapshot> read = GSON.fromJson(Files.readString(file), new TypeToken<TreeMap<String, Snapshot>>() { }.getType());
			return read == null ? new TreeMap<>() : read;
		} catch (IOException | RuntimeException e) {
			BrokenFile.keep(file, e);
			return new TreeMap<>();
		}
	}

	private static String key(String profile) {
		return profile.toLowerCase(Locale.ROOT);
	}

	public boolean isEmpty() {
		return all.isEmpty();
	}

	/** Null if I imported nothing for this profile. */
	public Snapshot get(String profile) {
		return all.get(key(profile));
	}

	/** Replaces an earlier import of the same profile. */
	public void put(Snapshot snapshot) throws IOException {
		Map<String, Snapshot> changed = new TreeMap<>(all);
		changed.put(key(snapshot.profile()), snapshot);
		save(changed);
	}

	public void remove(String profile) throws IOException {
		Map<String, Snapshot> changed = new TreeMap<>(all);
		changed.remove(key(profile));
		save(changed);
	}

	/** Only counts once it is on the disk, so what I see is always what is saved. */
	private void save(Map<String, Snapshot> changed) throws IOException {
		Files.createDirectories(file.getParent());
		Path temporary = file.resolveSibling(file.getFileName() + ".tmp");
		Files.writeString(temporary, GSON.toJson(changed) + "\n");
		Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING);
		all.clear();
		all.putAll(changed);
	}
}
