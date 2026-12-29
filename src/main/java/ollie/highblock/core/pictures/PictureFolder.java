package ollie.highblock.core.pictures;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Consumer;
import java.util.stream.Stream;

/** The .png files in one folder. */
record PictureFolder(Path path) {
	/** "cat_top.png" is for the cut ends of a log that looks like "cat.png". */
	static final String TOP = "_top";
	private static final String PNG = ".png";
	private static final int MOST = 64;

	/** The files by name. Empty if there is no such folder. */
	Map<String, Path> files(Consumer<String> problems) {
		Map<String, Path> files = new TreeMap<>();
		if (!Files.isDirectory(path)) return files;
		try (Stream<Path> found = Files.list(path)) {
			List<Path> pictures = found.filter(file -> lower(file).endsWith(PNG) && Files.isRegularFile(file)).sorted().toList();
			for (Path file : pictures) {
				String name = clean(file.getFileName().toString());
				if (name.isEmpty()) problems.accept(file.getFileName() + ": use letters or numbers in the name");
				else if (files.containsKey(name)) problems.accept(file.getFileName() + ": another picture is also called " + name);
				else if (files.size() == MOST) problems.accept(file.getFileName() + ": only " + MOST + " pictures fit");
				else files.put(name, file);
			}
		} catch (IOException | RuntimeException e) {
			problems.accept("Could not read the folder: " + e.getMessage());
		}
		return files;
	}

	private static String lower(Path file) {
		return file.getFileName().toString().toLowerCase(Locale.ROOT);
	}

	/** Minecraft only allows some characters. "My Cat!.png" becomes "my_cat". */
	static String clean(String name) {
		String lower = name.strip().toLowerCase(Locale.ROOT);
		if (lower.endsWith(PNG)) lower = lower.substring(0, lower.length() - PNG.length());
		return lower.replaceAll("[^a-z0-9]+", "_").replaceAll("^_|_$", "");
	}

	/** True if this one only belongs to another picture. */
	static boolean isTop(String name, Map<String, Path> files) {
		return name.endsWith(TOP) && files.containsKey(name.substring(0, name.length() - TOP.length()));
	}
}
