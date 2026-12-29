package ollie.highblock.features.foraging.helpers;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import ollie.highblock.core.Guard;
import ollie.highblock.core.ChatText;
import ollie.highblock.core.MenuItem;
import ollie.highblock.core.panel.SideText;

import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;

/** Text next to two menus: which Heart of the Forest upgrades I can pay, and which item gives most per coupon. */
class MenuHints {
	private static final Pattern WHISPERS = Pattern.compile("(?:- )?([\\d,]+) (Forest|Desert) Whispers");
	private static final Pattern OWNED = Pattern.compile("(Forest|Desert) Whispers: ([\\d,]+)");
	private static final Pattern COUPONS = Pattern.compile("(?:Agatha|Miria)'s Coupon(?: x([\\d,]+))?");
	private static final Pattern OWNED_SHARDS = Pattern.compile("Owned: [\\d,]+ Shards?");
	private static final Pattern ENCHANTMENT = Pattern.compile("([A-Z][\\w' ]+) ([IVX]+)");
	private static final List<String> ROMAN = List.of("I", "II", "III", "IV", "V", "VI", "VII", "VIII", "IX", "X");
	private static final Pattern AMOUNT = Pattern.compile("(.+?) x([\\d,]+)");
	private static final int MOST = 12;

	private final HelpersConfig config;
	private final Function<String, Double> price;

	/** @param price of an item by its name, or null */
	MenuHints(HelpersConfig config, Function<String, Double> price) {
		this.config = config;
		this.price = price;
		ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> {
			if (!(screen instanceof AbstractContainerScreen<?> menu)) return;
			String title = ChatText.plain(screen.getTitle());
			boolean heart = title.equals("Heart of the Forest"), shop = title.equals("Agatha's Shop") || title.equals("Miria's Shop");
			if (!heart && !shop) return;
			ScreenEvents.afterForeground(screen).register((s, graphics, mouseX, mouseY, time) -> Guard.run("text next to a menu", () -> {
				if (heart ? !config.heartMenu : !config.couponPrices) return;
				List<String> lines = heart ? upgrades(MenuItem.in(menu)) : perCoupon(MenuItem.in(menu), price);
				SideText.draw(graphics, screen, lines.stream().map(line -> new SideText.Line(line, 0xFFFFFFFF)).toList());
			}));
		});
	}

	/** Cheapest first. Each upgrade costs one of the two kinds of whispers. */
	static List<String> upgrades(List<MenuItem> items) {
		record Upgrade(String name, long cost, String kind) {
		}
		Map<String, Long> owned = new TreeMap<>(Comparator.reverseOrder()); // Forest first.
		List<Upgrade> upgrades = new ArrayList<>();
		for (MenuItem item : items) {
			boolean cost = false;
			for (String line : item.lore()) {
				Matcher have = OWNED.matcher(line), needs = WHISPERS.matcher(line);
				if (have.matches()) owned.put(have.group(1), number(have.group(2)));
				cost |= line.startsWith("Cost");
				if (cost && needs.matches()) upgrades.add(new Upgrade(item.name(), number(needs.group(1)), needs.group(2)));
			}
		}
		List<String> lines = new ArrayList<>();
		owned.forEach((kind, amount) -> lines.add(String.format(Locale.ROOT, "%s Whispers: %,d", kind, amount)));
		upgrades.sort(Comparator.comparingLong(Upgrade::cost));
		for (Upgrade upgrade : upgrades.subList(0, Math.min(MOST, upgrades.size()))) {
			Long mine = owned.get(upgrade.kind());
			String can = mine == null ? "" : mine >= upgrade.cost() ? " (you can)" : String.format(Locale.ROOT, " (%,d short)", upgrade.cost() - mine);
			lines.add(String.format(Locale.ROOT, "%s: %,d %s%s", upgrade.name(), upgrade.cost(), upgrade.kind(), can));
		}
		return lines;
	}

	/** Best first. Items without a price come last. Things I can't sell again are left out. */
	static List<String> perCoupon(List<MenuItem> items, Function<String, Double> price) {
		record Offer(String name, Double each) {
		}
		List<Offer> offers = new ArrayList<>();
		for (MenuItem item : items) {
			int cost = item.lore().indexOf("Cost");
			if (cost < 0 || item.name().startsWith("[Lvl") || item.lore().stream().anyMatch(line -> line.equals("Click to unlock!") || line.startsWith("Requires "))) continue;
			Integer coupons = null;
			Double worth = worth(item, price);
			for (String line : item.lore().subList(cost + 1, item.lore().size())) {
				if (line.isEmpty()) break;
				Matcher coupon = COUPONS.matcher(line);
				if (coupon.matches()) coupons = coupon.group(1) == null ? 1 : (int) number(coupon.group(1));
				else { // Something else that I have to give for it.
					Double also = price(line, price);
					worth = worth == null || also == null ? null : worth - also;
				}
			}
			if (coupons != null) offers.add(new Offer(title(item), worth == null ? null : worth / coupons));
		}
		if (offers.isEmpty()) return List.of();
		offers.sort(Comparator.comparingDouble((Offer offer) -> offer.each() == null ? -Double.MAX_VALUE : offer.each()).reversed());
		List<String> lines = new ArrayList<>(List.of("Coins per coupon"));
		for (Offer offer : offers.subList(0, Math.min(MOST, offers.size()))) {
			lines.add(offer.name() + ": " + (offer.each() == null ? "no price" : String.format(Locale.ROOT, "%,.0f", offer.each())));
		}
		return lines;
	}

	/** The menu calls a shard "Crow", and a book "Enchanted Book". */
	private static String title(MenuItem item) {
		if (isShard(item)) return item.name() + " Shard";
		String enchantment = enchantment(item);
		return enchantment == null ? item.name() : enchantment;
	}

	private static Double worth(MenuItem item, Function<String, Double> price) {
		// These two have no name in Hypixel's list, only an ID such as SHARD_CROW. A name becomes its ID by itself.
		if (isShard(item)) return price.apply("Shard " + item.name());
		String enchantment = enchantment(item);
		if (enchantment == null) return price(item.name(), price);
		int space = enchantment.lastIndexOf(' ');
		return price.apply("Enchantment " + enchantment.substring(0, space) + " " + (ROMAN.indexOf(enchantment.substring(space + 1)) + 1));
	}

	private static boolean isShard(MenuItem item) {
		return item.lore().stream().anyMatch(line -> OWNED_SHARDS.matcher(line).matches());
	}

	/** Such as "Petalfall I", or null if it is no book. */
	private static String enchantment(MenuItem item) {
		return !item.name().equals("Enchanted Book") ? null : item.lore().stream().filter(line -> ENCHANTMENT.matcher(line).matches()).findFirst().orElse(null);
	}

	/** Such as "Vinesap x64". */
	private static Double price(String text, Function<String, Double> price) {
		Matcher amount = AMOUNT.matcher(text);
		if (!amount.matches()) return price.apply(text);
		Double one = price.apply(amount.group(1));
		return one == null ? null : one * number(amount.group(2));
	}

	private static long number(String text) {
		return Long.parseLong(text.replace(",", ""));
	}
}
