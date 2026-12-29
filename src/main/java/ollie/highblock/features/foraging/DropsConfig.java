package ollie.highblock.features.foraging;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.stream.Stream;

import com.google.gson.annotations.Expose;

import io.github.notenoughupdates.moulconfig.annotations.ConfigEditorDropdown;
import io.github.notenoughupdates.moulconfig.annotations.ConfigOption;

/**
 * Which drops the mod mentions, in the tree gift message and as big text. What I don't want to hear about still counts in every total. A drop
 * that nobody told us about is always mentioned, and so is a dye.
 */
public class DropsConfig {
	/** The least that a drop has to be worth. */
	public enum MinValue {
		OFF("Any value", 0), K10("10k", 10_000), K50("50k", 50_000), K100("100k", 100_000), K500("500k", 500_000), M1("1M", 1_000_000), M5("5M", 5_000_000);

		private final String label;
		private final double coins;

		MinValue(String label, double coins) {
			this.label = label;
			this.coins = coins;
		}

		@Override
		public String toString() {
			return label;
		}
	}

	/** What a drop is worth, or null if nobody knows. */
	public interface Worth {
		Double of(String name);
	}

	@Expose
	@ConfigOption(name = "Only above this value", desc = "Drops without a known price are still mentioned")
	@ConfigEditorDropdown
	public MinValue above = MinValue.OFF;

	/** By name, so it also works for drops that we don't know. */
	@Expose
	public List<String> hidden = usual();

	private static List<String> usual() {
		return new ArrayList<>(List.of(GameItem.HUMMINGBIRD_SHARD.displayName(), GameItem.WISDOM_BOOSTER.displayName()));
	}

	/** The ones to choose from, the rarest first. */
	public List<String> choices() {
		Stream<GameItem> known = Arrays.stream(GameItem.values()).filter(item -> item.group() == GameItem.Group.RARE_DROPS || item == GameItem.STRETCHING_STICKS)
				.filter(item -> !GiftText.isDye(item.displayName())).sorted(Comparator.comparing(GameItem::rarity).reversed());
		return Stream.concat(known.map(GameItem::displayName), hidden.stream()).distinct().toList();
	}

	/** Without the symbol in front of a rune. */
	private static String usualName(String name) {
		GameItem item = GameItem.fromName(name);
		return item == null ? name : item.displayName();
	}

	public boolean isOn(String name) {
		return GiftText.isDye(name) || !hidden.contains(usualName(name));
	}

	public void turn(String name, boolean on) {
		hidden.remove(usualName(name));
		if (!on && !GiftText.isDye(name)) hidden.add(usualName(name));
	}

	/** @param amount how many there were */
	public boolean mentions(String name, double amount, Worth worth) {
		if (GiftText.isDye(name)) return true;
		if (!isOn(name)) return false;
		Double each = above == MinValue.OFF ? null : worth.of(name);
		return each == null || each * amount >= above.coins;
	}

	void repair() {
		if (above == null) above = MinValue.OFF;
		hidden = hidden == null ? usual() : new ArrayList<>(hidden.stream().filter(Objects::nonNull).distinct().toList());
	}
}
