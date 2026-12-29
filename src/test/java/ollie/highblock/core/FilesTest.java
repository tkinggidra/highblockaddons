package ollie.highblock.core;

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.List;

import com.google.gson.JsonObject;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** What I logged must survive a crash, a power cut and a broken file. */
class FilesTest {
	@TempDir
	Path dir;

	private static JsonObject line(int number) {
		JsonObject line = new JsonObject();
		line.addProperty("n", number);
		return line;
	}

	private static List<Integer> numbers(JsonLines lines) {
		return lines.readAll().stream().map(line -> line.get("n").getAsInt()).toList();
	}

	@Test
	void aLogStartsByItselfAndKeepsItsOrder() {
		JsonLines log = new JsonLines(dir.resolve("new/folder/log.jsonl"));
		assertEquals(List.of(), log.readAll());
		for (int i = 1; i <= 3; i++) assertTrue(log.append(line(i)));
		assertEquals(List.of(1, 2, 3), numbers(log));
	}

	@Test
	void aHalfLineOnlyCostsThatLine() throws IOException {
		Path file = dir.resolve("log.jsonl");
		JsonLines log = new JsonLines(file);
		log.append(line(1));
		Files.writeString(file, "{\"n\":2,\"items\":[", StandardOpenOption.APPEND); // The game was killed here.
		log.append(line(3));
		assertEquals(List.of(1, 3), numbers(log));
	}

	@Test
	void strangeLinesAreSkippedAndStayInTheFile() throws IOException {
		Path file = dir.resolve("log.jsonl");
		Files.write(file, new byte[] {'{', '"', 'n', '"', ':', '1', '}', '\r', '\n', (byte) 0xff, (byte) 0xfe, '\n', '\n', '[', ']', '\n', '7', '\n'});
		JsonLines log = new JsonLines(file);
		assertEquals(List.of(1), numbers(log));
		log.append(line(2));
		assertEquals(List.of(1, 2), numbers(log));
		assertEquals(0xff, Files.readAllBytes(file)[9] & 0xff);
	}

	@Test
	void aFileThatCannotBeWrittenIsNoCrash() throws IOException {
		Path folder = Files.createDirectories(dir.resolve("log.jsonl"));
		assertFalse(new JsonLines(folder).append(line(1)));
	}

	@Test
	void everyDifferentBrokenFileIsKeptOnce() throws IOException {
		Path file = dir.resolve("config.json");
		for (String text : List.of("one", "one", "two", "one")) {
			Files.writeString(file, text);
			BrokenFile.keep(file, new IllegalStateException());
		}
		assertEquals("one", Files.readString(dir.resolve("broken-config.json")));
		assertEquals("two", Files.readString(dir.resolve("broken-2-config.json")));
		assertFalse(Files.exists(dir.resolve("broken-3-config.json")));
		BrokenFile.keep(dir.resolve("gone.json"), new IllegalStateException()); // Not there: nothing to keep, and no crash.
	}
}
