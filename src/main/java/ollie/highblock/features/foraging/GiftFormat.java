package ollie.highblock.features.foraging;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

/**
 * Turns a format into a chat message:
 * <pre>
 * {coins}                                   a value
 * &lt;bold&gt;...&lt;/bold&gt;
 * &lt;color:#5fd35f&gt;...&lt;/color&gt;
 * &lt;gradient:#5fd35f:#c8f07a&gt;...&lt;/gradient&gt;   two or more colours
 * \n                                        a new line
 * </pre>
 * Instead of #5fd35f, a colour can have a name, such as "tree". Tags can be inside each other, and the inner one wins.
 * Whatever is wrong in a format is shown as plain text, so a mistake never loses the message.
 */
public final class GiftFormat {
	/** One letter of the result. The colour is null until a tag gives it one. */
	public record Letter(int codePoint, Integer color, boolean bold) {
	}

	private static final int WHITE = 0xFFFFFF;
	private static final Pattern PART = Pattern.compile("\\{([a-z0-9:]+)}|<(/?)(bold|color|gradient)((?::[#a-zA-Z0-9]+)*)>|\\\\n");
	private static final Pattern HEX = Pattern.compile("#[0-9a-fA-F]{6}");

	/** A tag that isn't closed yet. */
	private record Open(String text, String name, List<Integer> colors, List<Letter> letters) {
	}

	private GiftFormat() {
	}

	/**
	 * @param values the letters of a value, or null if there is no such value
	 * @param colors the colours with a name, or null if there is no such name
	 * @return one message per line
	 */
	public static List<Component> render(String format, Function<String, List<Letter>> values, Function<String, List<Integer>> colors) {
		Deque<Open> open = new ArrayDeque<>();
		open.push(new Open("", "", List.of(), new ArrayList<>()));
		Matcher part = PART.matcher(format);
		int done = 0;
		while (part.find()) {
			open.peek().letters().addAll(letters(format.substring(done, part.start()), null, false));
			done = part.end();
			if (!take(part, open, values, colors)) open.peek().letters().addAll(letters(part.group(), null, false));
		}
		open.peek().letters().addAll(letters(format.substring(done), null, false));

		while (open.size() > 1) { // Never closed.
			Open tag = open.pop();
			open.peek().letters().addAll(letters(tag.text(), null, false));
			open.peek().letters().addAll(tag.letters());
		}
		return lines(open.pop().letters());
	}

	/** Returns false if it means nothing. */
	private static boolean take(Matcher part, Deque<Open> open, Function<String, List<Letter>> values, Function<String, List<Integer>> colors) {
		if (part.group().equals("\\n")) return open.peek().letters().add(new Letter('\n', null, false));
		if (part.group(1) != null) {
			List<Letter> value = values.apply(part.group(1));
			return value != null && open.peek().letters().addAll(value);
		}
		String name = part.group(3);
		if (part.group(2).isEmpty()) {
			List<Integer> found = readColors(part.group(4), colors);
			int needed = name.equals("bold") ? 0 : name.equals("color") ? 1 : 2;
			if (found == null || found.size() < needed || needed < 2 && found.size() > needed) return false;
			open.push(new Open(part.group(), name, found, new ArrayList<>()));
			return true;
		}
		if (!part.group(4).isEmpty() || !open.peek().name().equals(name)) return false;
		Open tag = open.pop();
		open.peek().letters().addAll(style(tag));
		return true;
	}

	/** Null if one of them isn't a colour. */
	private static List<Integer> readColors(String text, Function<String, List<Integer>> names) {
		List<Integer> found = new ArrayList<>();
		for (String color : text.split(":")) {
			if (color.isEmpty()) continue;
			List<Integer> named = HEX.matcher(color).matches() ? List.of(Integer.parseInt(color.substring(1), 16)) : names.apply(color);
			if (named == null) return null;
			found.addAll(named);
		}
		return found;
	}

	private static List<Letter> style(Open tag) {
		List<Letter> result = new ArrayList<>();
		int last = tag.letters().size() - 1;
		for (int i = 0; i <= last; i++) {
			Letter letter = tag.letters().get(i);
			Integer color = letter.color();
			if (color == null && !tag.colors().isEmpty()) color = between(tag.colors(), last == 0 ? 0 : i / (double) last);
			result.add(new Letter(letter.codePoint(), color, letter.bold() || tag.name().equals("bold")));
		}
		return result;
	}

	/** @param place from 0, the first colour, to 1, the last one */
	static int between(List<Integer> colors, double place) {
		double at = place * (colors.size() - 1);
		int first = Math.min((int) at, Math.max(0, colors.size() - 2));
		int from = colors.get(first);
		int to = colors.get(Math.min(first + 1, colors.size() - 1));
		int color = 0;
		for (int shift = 16; shift >= 0; shift -= 8) {
			color |= (int) Math.round((from >> shift & 255) * (1 - at + first) + (to >> shift & 255) * (at - first)) << shift;
		}
		return color;
	}

	/** @param color null to let the tags around it decide */
	static List<Letter> letters(String text, Integer color, boolean bold) {
		return text.codePoints().mapToObj(letter -> new Letter(letter, color, bold)).toList();
	}

	private static List<Component> lines(List<Letter> letters) {
		List<Component> lines = new ArrayList<>();
		MutableComponent line = Component.empty();
		int i = 0;
		while (i < letters.size()) {
			Letter first = letters.get(i);
			if (first.codePoint() == '\n') {
				lines.add(line);
				line = Component.empty();
				i++;
				continue;
			}
			// Letters that look the same go together.
			StringBuilder text = new StringBuilder();
			while (i < letters.size() && letters.get(i).codePoint() != '\n' && letters.get(i).bold() == first.bold()
					&& color(letters.get(i)) == color(first)) {
				text.appendCodePoint(letters.get(i++).codePoint());
			}
			line.append(Component.literal(text.toString()).withStyle(style -> {
				var colored = style.withColor(color(first));
				return first.bold() ? colored.withBold(true) : colored;
			}));
		}
		lines.add(line);
		return lines;
	}

	private static int color(Letter letter) {
		return letter.color() == null ? WHITE : letter.color();
	}
}
