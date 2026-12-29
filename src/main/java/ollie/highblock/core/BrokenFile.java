package ollie.highblock.core;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/** For a file that we can't read. We go on without it, and the next save would replace it, so first we keep a copy. */
public final class BrokenFile {
	private static final int MOST_COPIES = 20;

	private BrokenFile() {
	}

	/** Copies "config.json" to "broken-config.json", or to "broken-2-config.json" if there is one already. */
	public static void keep(Path file, Exception why) {
		try {
			for (int i = 1; i <= MOST_COPIES; i++) {
				Path copy = file.resolveSibling((i == 1 ? "broken-" : "broken-" + i + "-") + file.getFileName());
				if (Files.exists(copy) && Files.mismatch(file, copy) != -1) continue;
				if (!Files.exists(copy)) Files.copy(file, copy);
				ModLog.LOGGER.warn("Could not read {}, going on without it. It is kept as {}", file, copy.getFileName(), why);
				return;
			}
			ModLog.LOGGER.warn("Could not read {}, going on without it. There are too many copies already", file, why);
		} catch (IOException e) {
			ModLog.LOGGER.error("Could not keep a copy of {}", file, e);
		}
	}
}
