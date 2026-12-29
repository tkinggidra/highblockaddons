package ollie.highblock.features.foraging;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import ollie.highblock.core.Moment;

/**
 * Reads the "Sweep Details" chat lines:
 * <pre>
 * Sweep Details: 442.76∮ Sweep
 *   Fig Tree Toughness: 3.5 18.13 Logs
 *   Axe throw: -50% Sweep 9.02 Logs                          (only sometimes)
 *   Wrong Style: -50% Sweep 4.51 Logs Cut the trunk first!!  (only sometimes)
 * </pre>
 */
public class SweepParser {
	private static final String NUMBER = "(\\d[\\d,]*(?:\\.\\d+)?)";
	// \D* skips the sweep symbol, whichever character that is.
	private static final Pattern HEADER = Pattern.compile("Sweep Details: " + NUMBER + "\\D*Sweep");
	private static final Pattern TOUGHNESS = Pattern.compile("([^:]+) Tree Toughness: " + NUMBER + " " + NUMBER + " Logs");
	private static final String PENALTY_END = ": ([+-]?)" + NUMBER + "% Sweep " + NUMBER + " Logs.*";
	private static final Pattern PENALTY = Pattern.compile("([^:]+)" + PENALTY_END);

	/** Stricter than PENALTY, since hiding the wrong message is worse than showing one too many. */
	private static final Pattern KNOWN_PENALTY = Pattern.compile("(Axe throw|Wrong Style)" + PENALTY_END);

	/** From the last header, until its toughness line has used it. */
	private Double sweep;
	/** The last message, which penalty lines belong to. */
	private SweepDetails latest;

	/** Whether a chat message is only sweep details, judged by its own text and not by what came before it. */
	public static boolean isSweepMessage(String message) {
		List<String> lines = message.lines().map(String::strip).filter(line -> !line.isEmpty()).toList();
		return !lines.isEmpty() && lines.stream().allMatch(line -> HEADER.matcher(line).matches()
				|| TOUGHNESS.matcher(line).matches() || KNOWN_PENALTY.matcher(line).matches());
	}

	/** Takes the next chat line. Returns the details at the toughness line, since only that one names the tree. */
	public Optional<SweepDetails> accept(String line, Moment now) {
		String text = line.strip();

		Matcher header = HEADER.matcher(text);
		if (header.matches()) {
			sweep = GiftParser.toDouble(header.group(1));
			latest = null;
			return Optional.empty();
		}

		Matcher toughness = TOUGHNESS.matcher(text);
		if (sweep != null && toughness.matches()) {
			latest = new SweepDetails(now, toughness.group(1), sweep,
					GiftParser.toDouble(toughness.group(2)), GiftParser.toDouble(toughness.group(3)), new ArrayList<>());
			sweep = null;
			return Optional.of(latest);
		}

		Matcher penalty = PENALTY.matcher(text);
		if (latest != null && penalty.matches()) {
			double percent = GiftParser.toDouble(penalty.group(3));
			latest.penalties().add(new SweepDetails.Penalty(penalty.group(1),
					penalty.group(2).equals("-") ? -percent : percent, GiftParser.toDouble(penalty.group(4)), text));
		}
		return Optional.empty();
	}
}
