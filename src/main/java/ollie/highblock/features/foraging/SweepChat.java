package ollie.highblock.features.foraging;

import java.math.BigDecimal;
import java.util.function.Consumer;

import ollie.highblock.core.Moment;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;

/** Puts the two to four lines of sweep details on one line. It only changes what I see, not what is logged. */
public class SweepChat {
	/** The penalties come right after the other lines, so by now we have them all. */
	private static final long WAIT_MS = 40;

	private final Consumer<Component> chat;
	private SweepParser parser = new SweepParser();
	/** Not shown yet, since more penalties may follow. */
	private SweepDetails waiting;

	public SweepChat(Consumer<Component> chat) {
		this.chat = chat;
	}

	/** Takes a message that is only sweep details. Returns whether the game should show it itself. */
	public boolean accept(String message, SweepMessages mode, Moment now) {
		if (mode != SweepMessages.COMPACT) {
			parser = new SweepParser();
			showWaiting();
			return mode == SweepMessages.FULL;
		}
		for (String line : message.split("\n")) {
			if (line.contains("Sweep Details:")) showWaiting();
			parser.accept(line, now).ifPresent(details -> waiting = details);
		}
		return false;
	}

	public void tick(Moment now) {
		if (waiting != null && now.msSince(waiting.at()) >= WAIT_MS) showWaiting();
	}

	private void showWaiting() {
		if (waiting == null) return;
		SweepDetails details = waiting;
		waiting = null;
		chat.accept(line(details));
	}

	/** Such as "Sweep: 958.71 -> 20 logs", or "Sweep: 958.71 -> 10 logs (-50%) Cut the trunk first!!". */
	static Component line(SweepDetails details) {
		double logs = details.penalties().isEmpty() ? details.logs() : details.penalties().getLast().logs();
		MutableComponent line = part("Sweep: ", ChatFormatting.DARK_GREEN);
		line.append(part(number(details.sweep()), ChatFormatting.DARK_GREEN));
		line.append(part(" -> ", ChatFormatting.GRAY));
		line.append(part(number(logs) + " logs", ChatFormatting.GREEN));

		MutableComponent all = part(details.treeName() + " Tree", ChatFormatting.WHITE);
		all.append(part("\nSweep: " + number(details.sweep()) + "\nToughness: " + number(details.toughness())
				+ "\nLogs: " + number(details.logs()), ChatFormatting.GRAY));
		for (SweepDetails.Penalty penalty : details.penalties()) {
			String percent = (penalty.percent() > 0 ? "+" : "") + number(penalty.percent()) + "%";
			line.append(part(" (" + percent + ")", ChatFormatting.RED));
			String tip = tip(penalty.text());
			if (!tip.isEmpty()) line.append(part(" " + tip, ChatFormatting.YELLOW));
			all.append(part("\n" + penalty.name() + ": " + percent + ", " + number(penalty.logs()) + " logs", ChatFormatting.RED));
			if (!tip.isEmpty()) all.append(part("\n" + tip, ChatFormatting.YELLOW));
		}
		return line.withStyle(style -> style.withHoverEvent(new HoverEvent.ShowText(all)));
	}

	/** What comes after the numbers, such as "Cut the trunk first!!". */
	private static String tip(String penalty) {
		int end = penalty.indexOf(" Logs");
		return end < 0 ? "" : penalty.substring(end + " Logs".length()).strip();
	}

	/** Without ".0". */
	private static String number(double number) {
		return BigDecimal.valueOf(number).stripTrailingZeros().toPlainString();
	}

	private static MutableComponent part(String text, ChatFormatting color) {
		return Component.literal(text).withStyle(color);
	}
}
