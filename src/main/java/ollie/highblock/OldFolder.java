package ollie.highblock;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;
import java.util.stream.Stream;

import ollie.highblock.core.ModLog;

/** Before 0.0.6 the mod was only about foraging, and kept its files in config/foraging. */
final class OldFolder {
	private OldFolder() {
	}

	/** Copies the old files if there is no new folder yet. The old folder is only read. */
	static void copy(Path old, Path folder) {
		if (Files.exists(folder) || !Files.isDirectory(old)) return;
		// Into a temporary folder first, so if this stops halfway, the next start tries it again.
		Path temporary = folder.resolveSibling(folder.getFileName() + ".tmp");
		try (Stream<Path> files = Files.list(old)) {
			List<Path> all = files.filter(Files::isRegularFile).toList();
			Files.createDirectories(temporary.resolve("foraging"));
			for (Path file : all) {
				// Prices are for every feature.
				Path target = file.endsWith("prices.json") ? temporary : temporary.resolve("foraging");
				Files.copy(file, target.resolve(file.getFileName()), StandardCopyOption.REPLACE_EXISTING);
			}
			Files.move(temporary, folder);
			ModLog.LOGGER.info("Copied {} files from {} to {}", all.size(), old, folder);
		} catch (IOException e) {
			ModLog.LOGGER.error("Could not copy {} to {}. Nothing in the old folder has changed", old, folder, e);
		}
	}
}
