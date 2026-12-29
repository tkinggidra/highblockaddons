package ollie.highblock.features.foraging.helpers;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import ollie.highblock.core.ChatText;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;

/** Puts what a Starlyn Sister says after her contest on one line. If she says something else, it shows as it was. */
class SisterChat {
	private static final long WAIT_MS = 600;
	private static final Pattern SISTER = Pattern.compile("\\[NPC] (Agatha|Miria): (.+)");
	private static final Pattern BRACKET = Pattern.compile("You reached the (\\w+) Bracket in my contest!");
	private static final Pattern POINTS = Pattern.compile("You earned a total of ([\\d,]+) points!(.*)");

	private final Consumer<Component> chat;
	private final List<Component> held = new ArrayList<>();
	private long heldAt;
	private String sister;
	private String bracket;
	private String points;
	private boolean best;
	private ClickEvent click;

	SisterChat(Consumer<Component> chat) {
		this.chat = chat;
	}

	/** Returns whether we show it ourselves, a moment later. */
	boolean accept(Component message, long now) {
		Matcher said = SISTER.matcher(ChatText.plain(message).strip());
		if (!said.matches()) return false;
		String text = said.group(2);
		Matcher bracketLine = BRACKET.matcher(text), pointsLine = POINTS.matcher(text);
		boolean reward = text.startsWith("Come see me at");
		if (bracketLine.matches()) {
			bracket = bracketLine.group(1);
		} else if (pointsLine.matches()) {
			points = pointsLine.group(1);
			best |= pointsLine.group(2).contains("PERSONAL BEST");
		} else if (reward) {
			click = clickOf(message);
		} else if (!text.equals("Keep it up!") && !text.startsWith("Your previous Personal Best was")) {
			return false;
		}
		sister = said.group(1);
		held.add(message);
		heldAt = now;
		return true;
	}

	private static ClickEvent clickOf(Component message) {
		return message.visit((Style style, String part) -> java.util.Optional.ofNullable(style.getClickEvent()), Style.EMPTY).orElse(null);
	}

	void tick(long now) {
		if (held.isEmpty() || now - heldAt < WAIT_MS) return;
		if (points == null) held.forEach(chat);
		else chat.accept(line());
		held.clear();
		bracket = points = null;
		best = false;
		click = null;
	}

	private Component line() {
		String next = Contests.next(sister, Integer.parseInt(points.replace(",", "")));
		String text = "[" + sister + "] " + points + " points" + (bracket == null ? "" : ", " + bracket) + (next == null ? "" : ", " + next) + (best ? ", personal best!" : "") + (click == null ? "" : " (click for your rewards)");
		return Component.literal(text).withStyle(style -> style.withColor(ChatFormatting.YELLOW).withClickEvent(click));
	}
}
