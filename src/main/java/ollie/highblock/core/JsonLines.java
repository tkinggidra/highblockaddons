package ollie.highblock.core;

import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

/** A file with one JSON object per line. Unlike trees.json it is never rewritten, so old lines can't get lost. */
public class JsonLines {
	private final Path file;

	public JsonLines(Path file) {
		this.file = file;
	}

	/** Every line in the file, except damaged ones. */
	public List<JsonObject> readAll() {
		List<JsonObject> lines = new ArrayList<>();
		if (!Files.exists(file)) return lines;
		try {
			// new String() replaces broken characters, where Files.readAllLines would refuse the whole file.
			for (String line : new String(Files.readAllBytes(file), StandardCharsets.UTF_8).split("\n")) {
				if (line.isBlank()) continue;
				try {
					lines.add(JsonParser.parseString(line).getAsJsonObject());
				} catch (RuntimeException e) {
					ModLog.LOGGER.warn("Skipped a damaged line in {}: {}", file, line);
				}
			}
		} catch (IOException e) {
			ModLog.LOGGER.error("Could not read {}", file, e);
		}
		return lines;
	}

	/** Adds one line. Returns false if that failed: losing a line is better than crashing the game. */
	public boolean append(JsonObject line) {
		try {
			Files.createDirectories(file.getParent());
			try (RandomAccessFile out = new RandomAccessFile(file.toFile(), "rw")) {
				// If the game died halfway through a line, start on a new one so only that line is damaged.
				String start = endsMidLine(out) ? "\n" : "";
				out.seek(out.length());
				// One write for the whole line, so there is no moment where half of it is saved.
				out.write((start + line + "\n").getBytes(StandardCharsets.UTF_8));
			}
			return true;
		} catch (IOException | RuntimeException e) {
			ModLog.LOGGER.error("Could not add to {}. The line was: {}", file, line, e);
			return false;
		}
	}

	private static boolean endsMidLine(RandomAccessFile file) throws IOException {
		if (file.length() == 0) return false;
		file.seek(file.length() - 1);
		return file.read() != '\n';
	}
}
