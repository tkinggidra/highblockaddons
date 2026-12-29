package ollie.highblock.core.pictures;

import static org.junit.jupiter.api.Assertions.*;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;

import javax.imageio.ImageIO;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Getting pictures ready for the game. Drawing them is in the game test. */
class PicturesTest {
	private static final int RED = 0xFFFF0000;
	private static final int BLUE = 0xFF0000FF;

	private static Picture filled(int width, int height, int color) {
		int[] pixels = new int[width * height];
		Arrays.fill(pixels, color);
		return new Picture(width, height, pixels);
	}

	@Test
	void sizesArePowersOfTwo() {
		assertEquals(16, Picture.goodSize(1));
		assertEquals(16, Picture.goodSize(16));
		assertEquals(32, Picture.goodSize(40));
		assertEquals(64, Picture.goodSize(48));
		assertEquals(512, Picture.goodSize(500));
		assertEquals(512, Picture.goodSize(4096));
		for (int side = 1; side < 3000; side++) assertEquals(1, Integer.bitCount(Picture.goodSize(side)));
	}

	@Test
	void keepsAGoodPictureAsItIs() {
		int[] pixels = new int[256];
		for (int i = 0; i < 256; i++) pixels[i] = 0xFF000000 | i * 0x010305;
		assertArrayEquals(pixels, new Picture(16, 16, pixels).forBlock(false).pixels());
	}

	@Test
	void usesTheMiddleOfAWidePicture() {
		Picture wide = filled(48, 16, BLUE);
		for (int y = 0; y < 16; y++) Arrays.fill(wide.pixels(), y * 48 + 16, y * 48 + 32, RED);
		Picture ready = wide.forBlock(false);
		assertEquals(16, ready.width());
		assertEquals(16, ready.height());
		assertTrue(Arrays.stream(ready.pixels()).allMatch(pixel -> pixel == RED));
	}

	@Test
	void keepsTheFramesApart() {
		Picture film = filled(64, 128, RED);
		Arrays.fill(film.pixels(), 64 * 64, 64 * 128, BLUE);
		Picture ready = film.forBlock(true);
		assertEquals(64, ready.width());
		assertEquals(128, ready.height());
		assertEquals(RED, ready.pixels()[64 * 64 - 1]);
		assertEquals(BLUE, ready.pixels()[64 * 64]);
		Picture smaller = filled(1024, 2048, RED).forBlock(true);
		assertEquals(512, smaller.width());
		assertEquals(1024, smaller.height());
	}

	@Test
	void nothingStaysSeeThrough() {
		for (int alpha : new int[] {0, 128, 255}) {
			Picture ready = filled(20, 20, alpha << 24 | 0xFFFFFF).forBlock(false);
			assertTrue(Arrays.stream(ready.pixels()).allMatch(pixel -> pixel == (0xFF000000 | alpha * 0x010101)), "" + alpha);
		}
	}

	@Test
	void cleansNames() {
		assertEquals("my_cat", PictureFolder.clean("My Cat!.PNG"));
		assertEquals("my_cat", PictureFolder.clean(" my_cat "));
		assertEquals("a_b", PictureFolder.clean("a/../b"));
		assertEquals("", PictureFolder.clean("???.png"));
	}

	@Test
	void findsTheFiles(@TempDir Path dir) throws IOException {
		assertEquals(Map.of(), new PictureFolder(dir.resolve("missing")).files(problem -> fail(problem)));
		for (String name : List.of("cat.png", "cat_top.png", "Cat!.png", "flat_top.png", "notes.txt", "___.png")) Files.createFile(dir.resolve(name));
		Files.createDirectory(dir.resolve("folder.png"));
		List<String> problems = new ArrayList<>();
		Map<String, Path> files = new PictureFolder(dir).files(problems::add);
		assertEquals(Set.of("cat", "cat_top", "flat_top"), files.keySet());
		assertEquals(2, problems.size(), problems.toString());
		assertTrue(PictureFolder.isTop("cat_top", files));
		assertFalse(PictureFolder.isTop("flat_top", files), "there is no flat.png, so it is a picture of its own");
	}

	@Test
	void checksTheSizeBeforeReading(@TempDir Path dir) throws IOException {
		Path file = dir.resolve("a.png");
		ImageIO.write(new BufferedImage(300, 20, BufferedImage.TYPE_INT_ARGB), "png", file.toFile());
		byte[] png = Files.readAllBytes(file);
		Pictures.checkSize(png);
		png[16] = 0x7F; // Says it is two billion pixels wide.
		assertThrows(IOException.class, () -> Pictures.checkSize(png));
		assertThrows(IOException.class, () -> Pictures.checkSize(new byte[0]));
		assertThrows(IOException.class, () -> Pictures.checkSize("just some text, not a picture".getBytes()));
	}
}
