package ollie.highblock.core;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;

/** Turns the game's styled text into plain strings. */
public final class ChatText {
	private ChatText() {
	}

	public static String plain(Component text) {
		return ChatFormatting.stripFormatting(text.getString());
	}

	/** The popup of a message, and what a click on it does, to put on another message. */
	public static Style hoverStyle(Component message) {
		return message.visit((style, text) -> style.getHoverEvent() == null ? Optional.<Style>empty()
				: Optional.of(Style.EMPTY.withHoverEvent(style.getHoverEvent()).withClickEvent(style.getClickEvent())), Style.EMPTY)
				.orElse(Style.EMPTY);
	}

	/** The same message without the spaces in front that centre it. Its colours stay. */
	public static Component withoutIndent(Component message) {
		MutableComponent result = Component.empty();
		boolean[] started = new boolean[1];
		message.visit((style, text) -> {
			String rest = started[0] ? text : trimStart(text);
			if (!plain(Component.literal(rest)).isEmpty()) started[0] = true;
			result.append(Component.literal(rest).withStyle(style));
			return Optional.empty();
		}, Style.EMPTY);
		return result;
	}

	/** Old colour codes, such as "§f", can stand before the spaces. Those stay. */
	private static String trimStart(String text) {
		StringBuilder codes = new StringBuilder();
		int i = 0;
		while (i < text.length()) {
			if (text.charAt(i) == '§' && i + 1 < text.length()) codes.append(text, i, i += 2);
			else if (Character.isWhitespace(text.charAt(i))) i++;
			else break;
		}
		return codes + text.substring(i);
	}

	/**
	 * The lines that pop up when the mouse is over any part of the message. A message is a tree of components and
	 * the popup can hang on any of them; visit() walks them all.
	 */
	public static List<String> hoverLines(Component message) {
		// A set, because pieces of text next to each other often carry the same popup.
		Set<Component> popups = new LinkedHashSet<>();
		message.visit((style, text) -> {
			if (style.getHoverEvent() instanceof HoverEvent.ShowText(Component popup)) popups.add(popup);
			return Optional.empty(); // "Nothing found yet", so it keeps walking.
		}, Style.EMPTY);

		return popups.stream()
				.flatMap(popup -> plain(popup).lines())
				.map(String::strip)
				.filter(line -> !line.isEmpty())
				.toList();
	}
}
