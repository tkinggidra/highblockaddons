package ollie.highblock.features.foraging;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Supplier;

import ollie.highblock.core.ChatText;
import ollie.highblock.core.Moment;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;

/**
 * Makes the Tree Gift in chat shorter. Hypixel sends it as about ten messages, so we hold those back until the last one,
 * and then show our own lines. It only changes what I see: GiftTracker reads the same messages for the log.
 * Phantoms and any line we don't know are always shown, and so are the drops I want to hear about.
 */
public class GiftChat {
	/** Whether I want to read about a drop. */
	public interface Mentions {
		boolean wants(String name, double amount);
	}

	/** All messages of a gift arrive together. If the last one isn't here by now, we show what we held back. */
	private static final long MAX_MS = 1000;
	/** GiftTracker reads the same message a moment earlier. */
	private static final long SAME_GIFT_MS = 100;
	private static final String BAR = "▬▬▬";

	private final Consumer<Component> chat;
	private final Supplier<String> format;
	private final Mentions mentions;

	/** A gift we have all messages of, that waits until its tree is counted. */
	private record Finished(TreeGift gift, boolean headline, List<Component> extras, Style hover, Moment since) {
	}

	private final List<Finished> finished = new ArrayList<>();

	/** The messages we held back. Other things in chat use the same bar, so one bar alone may not be a gift. */
	private final List<Component> held = new ArrayList<>();
	private Moment since;
	/** Null until "TREE GIFT". */
	private GiftParser parser;
	private final List<Component> extras = new ArrayList<>();
	private Style hover = Style.EMPTY;

	/**
	 * @param chat     shows a message
	 * @param format   how a gift looks, see GiftFormat
	 * @param mentions which drops I want to read about
	 */
	public GiftChat(Consumer<Component> chat, Supplier<String> format, Mentions mentions) {
		this.chat = chat;
		this.format = format;
		this.mentions = mentions;
	}

	/** Takes the next message. Returns whether the game should show it itself. */
	public boolean accept(Component message, GiftMessages mode, Moment now) {
		giveUpIfLate(now);
		String line = ChatText.plain(message);
		String text = line.strip();

		if (mode == GiftMessages.FULL) {
			release();
			return true;
		}
		if (text.equals("TREE GIFT")) {
			if (parser != null) release(); // The one before never ended.
			parser = new GiftParser();
			parser.accept(line, List.of(), now);
			return hold(message, now);
		}
		if (parser == null) {
			release();
			return text.startsWith(BAR) ? hold(message, now) : true;
		}

		List<String> popup = ChatText.hoverLines(message);
		Optional<TreeGift> gift = parser.accept(line, popup, now);
		if (gift.isPresent()) {
			show(gift.get(), mode, now);
			return false;
		}
		// Gift lines are centred with spaces. Anything else is normal chat that came in between.
		if (!text.isEmpty() && !Character.isWhitespace(line.charAt(0))) return true;
		if (!popup.isEmpty()) hover = ChatText.hoverStyle(message);
		if (!GiftParser.isStandardLine(text)) extras.add(ChatText.withoutIndent(message));
		return hold(message, now);
	}

	/** Call every tick, so nothing stays hidden if the last message never comes. */
	public void tick() {
		giveUpIfLate(Moment.now());
	}

	void giveUpIfLate(Moment now) {
		if (since != null && now.msSince(since) > MAX_MS) release();
		for (Finished done : List.copyOf(finished)) {
			if (now.msSince(done.since()) > MAX_MS) show(done, new GiftText.Worth(null, false, null, 2, 0));
		}
	}

	private boolean hold(Component message, Moment now) {
		if (since == null) since = now;
		held.add(message);
		return false;
	}

	/** Shows everything we held back, just as it came. */
	private void release() {
		List<Component> messages = List.copyOf(held);
		clear();
		messages.forEach(chat);
	}

	private void clear() {
		held.clear();
		extras.clear();
		since = null;
		parser = null;
		hover = Style.EMPTY;
	}

	private void show(TreeGift gift, GiftMessages mode, Moment now) {
		if (gift.treeName() == null || gift.cutPercent() == null) {
			// Hypixel changed something. Better the whole message than a wrong one. The closing bar can stay away.
			release();
			return;
		}
		finished.add(new Finished(gift, mode == GiftMessages.COMPACT, List.copyOf(extras), hover, now));
		clear();
	}

	/** The tree of a gift was found and counted, so now we know what it was worth. */
	public void saved(TreeGift gift, GiftText.Worth worth, Moment now) {
		finished.stream().filter(done -> Math.abs(done.gift().at().msSince(gift.at())) < SAME_GIFT_MS).findFirst()
				.ifPresent(done -> show(done, worth));
	}

	private void show(Finished done, GiftText.Worth worth) {
		finished.remove(done);
		if (done.headline()) GiftText.headline(format.get(), done.gift(), worth, done.hover()).forEach(chat);
		for (Component extra : done.extras()) {
			Optional<GiftText.Drop> drop = GiftText.dropOf(extra);
			if (drop.isEmpty() || mentions.wants(drop.get().name(), drop.get().amount())) chat.accept(GiftText.extra(extra, drop.map(GiftText.Drop::name).orElse(null)));
		}
	}
}
