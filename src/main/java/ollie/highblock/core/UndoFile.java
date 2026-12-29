package ollie.highblock.core;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

/** What I can undo, the last one first. In a file, so it also works after a restart. */
public final class UndoFile {
	private static final int MOST = 10;

	private final Path file;
	/** The oldest first. */
	private final JsonArray all;

	public UndoFile(Path file) {
		this.file = file;
		all = read(file);
	}

	/** @return false if it could not be saved. Then don't change anything, since there would be no way back */
	public boolean add(JsonObject before) {
		all.add(before);
		while (all.size() > MOST) all.remove(0);
		if (save()) return true;
		all.remove(before);
		return false;
	}

	/** Or null. */
	public JsonObject last() {
		return all.isEmpty() ? null : all.get(all.size() - 1).getAsJsonObject();
	}

	public void removeLast() {
		all.remove(all.size() - 1);
		save();
	}

	public JsonArray copy() {
		return all.deepCopy();
	}

	/** Exactly these from now on. */
	public void replace(JsonArray others) {
		while (!all.isEmpty()) all.remove(0);
		all.addAll(others);
		save();
	}

	private static JsonArray read(Path file) {
		if (!Files.exists(file)) return new JsonArray();
		try {
			return JsonParser.parseString(Files.readString(file)).getAsJsonArray();
		} catch (IOException | RuntimeException e) {
			ModLog.LOGGER.warn("Could not read {}", file, e);
			return new JsonArray();
		}
	}

	private boolean save() {
		try {
			Files.createDirectories(file.getParent());
			Path fresh = file.resolveSibling(file.getFileName() + ".new");
			Files.writeString(fresh, all.toString()); // Nulls stay in here, also without a special Gson.
			Files.move(fresh, file, StandardCopyOption.REPLACE_EXISTING);
			return true;
		} catch (IOException e) {
			ModLog.LOGGER.error("Could not save {}", file, e);
			return false;
		}
	}
}
