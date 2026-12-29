package ollie.highblock.core.panel;

import java.util.ArrayList;
import java.util.List;
import java.util.function.ToIntFunction;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

/** Text with a shadow in a darker shade of its own colour. */
public final class PanelText {
	private PanelText() {
	}

	public static void left(GuiGraphicsExtractor graphics, Font font, String text, int x, int y, int color) {
		left(graphics, font, text, x, y, color, false);
	}

	public static void left(GuiGraphicsExtractor graphics, Font font, String text, int x, int y, int color, boolean bold) {
		graphics.text(font, styled(text, color, bold), x, y, 0xFFFFFFFF, true);
	}

	public static void right(GuiGraphicsExtractor graphics, Font font, String text, int right, int y, int color, boolean bold) {
		left(graphics, font, text, right - width(font, text, bold), y, color, bold);
	}

	/** Bold letters are wider. */
	public static int width(Font font, String text, boolean bold) {
		return font.width(Component.literal(text).withStyle(style -> style.withBold(bold)));
	}

	public static Component styled(String text, int color, boolean bold) {
		return Component.literal(text)
				.withStyle(style -> style.withColor(color).withShadowColor(PanelStyle.shadowOf(color)).withBold(bold));
	}

	/**
	 * Splits a text at spaces into lines that fit. A single word that is too long stays whole.
	 *
	 * @param widthOf measures a text in pixels, since that depends on the font of the texture pack
	 */
	public static List<String> wrap(String text, int width, ToIntFunction<String> widthOf) {
		List<String> lines = new ArrayList<>();
		String line = "";
		for (String word : text.split(" ")) {
			String longer = line.isEmpty() ? word : line + " " + word;
			if (!line.isEmpty() && widthOf.applyAsInt(longer) > width) {
				lines.add(line);
				longer = word;
			}
			line = longer;
		}
		lines.add(line);
		return lines;
	}

	/** Like wrap, but never more lines than this and never wider. What doesn't fit ends in "...". */
	public static List<String> fit(String text, int width, int maxLines, ToIntFunction<String> widthOf) {
		List<String> lines = wrap(text, width, widthOf);
		if (lines.size() > maxLines) {
			String rest = String.join(" ", lines.subList(maxLines - 1, lines.size()));
			lines = new ArrayList<>(lines.subList(0, maxLines - 1));
			lines.add(rest);
		}
		lines.replaceAll(line -> shorten(line, width, widthOf));
		return lines;
	}

	private static String shorten(String line, int width, ToIntFunction<String> widthOf) {
		if (widthOf.applyAsInt(line) <= width) return line;
		int length = line.length();
		while (length > 0 && widthOf.applyAsInt(line.substring(0, length).stripTrailing() + "...") > width) length--;
		return line.substring(0, length).stripTrailing() + "...";
	}
}
