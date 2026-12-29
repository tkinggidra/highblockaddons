package ollie.highblock.features.foraging;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

import ollie.highblock.core.Core;
import ollie.highblock.core.ItemIcons;
import ollie.highblock.core.Moment;
import ollie.highblock.core.PriceSource;
import ollie.highblock.core.panel.BoldText;
import ollie.highblock.core.panel.Box;
import ollie.highblock.core.panel.Choice;
import ollie.highblock.core.panel.ChoiceLines;
import ollie.highblock.core.panel.ItemPicture;
import ollie.highblock.core.panel.LayoutEditor;
import ollie.highblock.core.panel.Panel;
import ollie.highblock.core.panel.PanelHost;
import ollie.highblock.core.panel.PanelPosition;
import ollie.highblock.core.panel.PanelStyle;
import ollie.highblock.core.panel.PanelText;
import ollie.highblock.core.panel.ScrolledList;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

/**
 * Draws the tracker. What it says comes from PanelData, how it looks from PanelStyle, and where it is from Panels.
 * The settings lines only show while my inventory or the chat is open.
 */
public class TrackerPanel implements Panel {
	/** The same in every font. */
	private static final int LETTER_HEIGHT = 9;
	/** Of the list, also when there is little room above the chat. */
	private static final int LEAST_LINES = 3;
	/** From the corner of the screen. */
	private static final int START = 6;

	private final Core core;
	private final ForagingConfig.TrackerPage settings;
	private final Tracker tracker;
	private final LivePace pace;
	private final BooleanSupplier shown;
	private final ItemIcons icons;
	private final ChoiceLines choiceLines = new ChoiceLines(2);

	private PanelData data;
	/** Each name, split into lines that fit in its column. */
	private final Map<String, List<String>> names = new HashMap<>();
	private ScrolledList list;
	/** How many lines I scrolled down. */
	private int scrolled;
	private final PanelPosition start;

	/** @param start where it goes back to with Reset */
	public TrackerPanel(Core core, ForagingConfig.TrackerPage settings, PanelPosition start, Tracker tracker, LivePace pace, BooleanSupplier shown, ItemIcons icons) {
		this.core = core;
		this.settings = settings;
		this.start = start;
		this.tracker = tracker;
		this.pace = pace;
		this.shown = shown;
		this.icons = icons;
	}

	static PanelPosition startPosition() {
		return new PanelPosition(START, START);
	}

	/** Works out the numbers 20 times a second, not for every frame. */
	public void tick() {
		icons.tick();
		if (isVisible() || LayoutEditor.isOpen()) refresh();
	}

	private void refresh() {
		data = dataWith(settings.rows);
		names.clear();
		Font font = Minecraft.getInstance().font;
		for (PanelData.Row row : data.allRows()) {
			names.put(row.label(), PanelText.fit(row.label(), PanelStyle.NAME_WIDTH, PanelStyle.NAME_LINES,
					line -> PanelText.width(font, line, bold().rest())));
		}
		List<Integer> linesOf = data.allRows().stream().map(row -> nameLines(row).size()).toList();
		list = new ScrolledList(linesOf, settings.rows, listLines(), scrolled);
		scrolled = list.first(); // Never further than the end.
		if (list.itemsShown() < settings.rows) data = dataWith(list.itemsShown());
	}

	private int listLines() {
		var window = Minecraft.getInstance().getWindow();
		int high = window.getGuiScaledHeight(), room = core.panels().roomFor(this, new Box(0, 0, window.getGuiScaledWidth(), high));
		int below = onPanel(core.panels().heightBelow(this));
		if (room == high) return linesThatFit(onPanel(high) - footer(true).size() * PanelStyle.ROW_HEIGHT - below);
		// The settings lines don't show now. If this is too much, all panels get a bit smaller.
		return Math.max(LEAST_LINES, linesThatFit(onPanel(room - START) + 4 * PanelStyle.ROW_HEIGHT + PanelStyle.SECTION_GAP - footer(false).size() * PanelStyle.ROW_HEIGHT - below));
	}

	/** @param rows the items after these go together in "Everything else" */
	private PanelData dataWith(int rows) {
		PanelSettings now = new PanelSettings(settings.wood.type(), settings.period == Period.SESSION, settings.grouped,
				core.general().prices, rows);
		return PanelData.of(tracker, core.prices().latest(), now, Moment.now());
	}

	/** In pixels of this panel. */
	private int onPanel(int guiPixels) {
		return guiPixels * 100 / settings.position.scale();
	}

	/** With a big GUI scale there isn't room for many items, and the settings lines have to stay on the screen. */
	static int linesThatFit(int screenHeight) {
		int lines = 6; // The hint, the profit, the test items and three lines of settings.
		int other = headerHeight() + 3 * PanelStyle.SECTION_GAP + lines * PanelStyle.ROW_HEIGHT;
		return (screenHeight - other) / PanelStyle.LIST_LINE;
	}

	private BoldText bold() {
		return core.general().boldText;
	}

	private PanelData data() {
		if (data == null) refresh();
		return data;
	}

	// --- What the core asks of a panel ---

	@Override
	public String id() {
		return "foraging_tracker";
	}

	@Override
	public String name() {
		return "Profit";
	}

	@Override
	public PanelPosition position() {
		return settings.position;
	}

	@Override
	public PanelPosition defaultPosition() {
		return start;
	}

	@Override
	public boolean isVisible() {
		return settings.show && shown.getAsBoolean();
	}

	@Override
	public void openSettings() {
		core.config().openScreen("panels/show");
	}

	@Override
	public int width() {
		return PanelStyle.WIDTH;
	}

	@Override
	public int height() {
		boolean mouseWorks = PanelHost.mouseWorks();
		int height = headerHeight() + PanelStyle.SECTION_GAP + rowsHeight() + PanelStyle.SECTION_GAP + PanelStyle.ROW_HEIGHT;
		height += footer(mouseWorks).size() * PanelStyle.ROW_HEIGHT;
		if (showsExtra()) height += PanelStyle.ROW_HEIGHT;
		if (mouseWorks) height += PanelStyle.SECTION_GAP + choiceLines.height(choices().size());
		return height;
	}

	private static int headerHeight() {
		return PanelStyle.TREES_SCALE * LETTER_HEIGHT;
	}

	/** With the line below the items, if there is one. */
	private int rowsHeight() {
		data();
		return list.height() * PanelStyle.LIST_LINE + (list.hint() == null ? 0 : PanelStyle.ROW_HEIGHT);
	}

	private List<String> nameLines(PanelData.Row row) {
		return names.getOrDefault(row.label(), List.of(row.label()));
	}

	private record Line(String left, String right, int color) {
	}

	/** The lines below the profit. My best pace only shows with the settings, to keep the panel small. */
	private List<Line> footer(boolean withBest) {
		List<Line> lines = new ArrayList<>();
		if (settings.pace) {
			Moment now = Moment.now();
			LivePace.Pace current = pace.now(now);
			if (current != null) lines.add(paceLine(pace.isPaused(now) ? "Paused" : "Last 5 min", current));
			if (withBest && pace.best() != null) lines.add(paceLine("Best 5 min", pace.best()));
		}
		// Only with the settings, like my best pace.
		int estimated = withBest && !data().session() ? Arrays.stream(TreeType.values()).filter(type -> settings.wood.type() == null || settings.wood.type() == type).mapToInt(tracker::filledIn).sum() : 0;
		if (estimated > 0) lines.add(new Line("Estimated", String.format(Locale.ROOT, "~%,d trees", estimated), PanelStyle.LABEL));
		return lines;
	}

	private static Line paceLine(String name, LivePace.Pace pace) {
		return new Line(String.format(Locale.ROOT, "%s: %.1f TPM", name, pace.treesPerMinute()), coins(pace.coinsPerHour()) + "/h", PanelStyle.COINS.first());
	}

	private boolean showsExtra() {
		return tracker.hasExtra() && !data().session();
	}

	// --- Mouse ---

	@Override
	public boolean click(double x, double y, int button) {
		return choiceLines.click(x, y, button);
	}

	@Override
	public void scroll(double x, double y, double up) {
		if (choiceLines.scroll(x, y, up)) return;
		// Anywhere else on the panel it goes through the items.
		scrolled = Math.max(0, scrolled + (up > 0 ? -1 : 1));
		refresh();
	}

	@Override
	public void screenClosed() {
		scrolled = 0;
		choiceLines.clear();
	}

	private List<Choice> choices() {
		List<Choice> choices = new ArrayList<>();
		choices.add(choice("Wood", settings.wood, wood -> settings.wood = wood));
		choices.add(choice("Show", settings.period, period -> settings.period = period));
		choices.add(new Choice("Items", List.of("Separate", "Grouped"), settings.grouped ? 1 : 0, i -> changed(() -> settings.grouped = i == 1)));
		choices.add(choice("Prices", core.general().prices, (PriceSource prices) -> core.general().prices = prices));
		if (settings.period == Period.SESSION) choices.add(new Choice("Session", List.of("Reset"), 0, i -> changed(tracker::resetSession)));
		return choices;
	}

	/** A line that goes through all values of an enum. */
	private <E extends Enum<E>> Choice choice(String label, E now, Consumer<E> choose) {
		E[] values = now.getDeclaringClass().getEnumConstants();
		return new Choice(label, Arrays.stream(values).map(E::toString).toList(), now.ordinal(),
				i -> changed(() -> choose.accept(values[i])));
	}

	private void changed(Runnable change) {
		change.run();
		core.config().save();
		scrolled = 0;
		refresh();
	}

	// --- Drawing ---

	@Override
	public void draw(GuiGraphicsExtractor graphics, Mouse mouse) {
		Font font = Minecraft.getInstance().font;
		int right = PanelStyle.WIDTH;
		drawHeader(graphics, font, right);
		int y = headerHeight() + PanelStyle.SECTION_GAP;
		drawRows(graphics, font, right, y, mouse != null);
		if (mouse != null) drawLogCheck(graphics, font, y, mouse);

		y += rowsHeight() + PanelStyle.SECTION_GAP;
		PanelText.left(graphics, font, data().pricesAreOld() ? "Profit (old prices)" : "Profit", 0, y, PanelStyle.TITLE, bold().numbers());
		PanelText.right(graphics, font, coins(data().profit()), right, y, PanelStyle.COINS.first(), bold().numbers());
		y += PanelStyle.ROW_HEIGHT;
		for (Line line : footer(mouse != null)) {
			PanelText.left(graphics, font, line.left(), 0, y, PanelStyle.LABEL, bold().rest());
			PanelText.right(graphics, font, line.right(), right, y, line.color(), bold().numbers());
			y += PanelStyle.ROW_HEIGHT;
		}
		if (showsExtra()) {
			PanelText.left(graphics, font, "Includes test items", 0, y, PanelStyle.LABEL, bold().rest());
			y += PanelStyle.ROW_HEIGHT;
		}

		choiceLines.clear();
		if (mouse != null) choiceLines.draw(graphics, font, choices(), 0, y + PanelStyle.SECTION_GAP, PanelStyle.WIDTH, mouse, bold().rest());
	}

	private void drawRows(GuiGraphicsExtractor graphics, Font font, int right, int y, boolean canScroll) {
		int amountRight = right - PanelStyle.COINS_WIDTH - PanelStyle.COLUMN_GAP;
		int nameX = PanelStyle.ICON_SIZE + PanelStyle.ICON_GAP;
		List<PanelData.Row> all = data().allRows();
		int[] colors = nameColors(all);
		for (ScrolledList.Line line : list.visible()) {
			PanelData.Row row = all.get(line.item());
			PanelText.left(graphics, font, nameLines(row).get(line.part()), nameX, y, colors[line.item()], bold().rest());
			if (line.part() == 0) {
				int iconY = y + (LETTER_HEIGHT - PanelStyle.ICON_SIZE) / 2;
				if (row.icon() != null) ItemPicture.draw(graphics, icons.get(Minecraft.getInstance(), row.icon()), 0, iconY, PanelStyle.ICON_SIZE);
				PanelText.right(graphics, font, amount(row), amountRight, y, PanelStyle.AMOUNT.at(line.item()), bold().rest());
				drawCoins(graphics, font, row, right, y, line.item());
			}
			y += PanelStyle.LIST_LINE;
		}
		if (list.hint() == null) return;
		PanelText.left(graphics, font, canScroll ? list.hint() : PanelData.REST, nameX, y, PanelStyle.LABEL, bold().rest());
		if (!canScroll) drawCoins(graphics, font, data().rows().getLast(), right, y, list.itemsShown());
	}

	/** Pointing at a row with logs shows where the number comes from, and what the sacks say. */
	private void drawLogCheck(GuiGraphicsExtractor graphics, Font font, int y, Mouse mouse) {
		int line = (int) Math.floor((mouse.y() - y) / PanelStyle.LIST_LINE);
		if (line < 0 || line >= list.visible().size() || mouse.x() < 0 || mouse.x() > PanelStyle.WIDTH) return;
		String item = data().allRows().get(list.visible().get(line).item()).label();
		for (TreeType type : TreeType.values()) {
			if (type.enchantedLogName().equals(item)) {
				graphics.setComponentTooltipForNextFrame(font, logCheck(type, tracker.logsPerBlock(type), tracker.check(type)), mouse.screenX(), mouse.screenY());
			}
		}
	}

	static List<Component> logCheck(TreeType type, Double perBlock, LogRates.Check check) {
		List<Component> lines = new ArrayList<>();
		lines.add(Component.literal(type.displayName() + " logs").withStyle(ChatFormatting.WHITE));
		if (perBlock == null) {
			lines.add(Component.literal("Not known yet how many a block gives.").withStyle(ChatFormatting.GRAY));
			lines.add(Component.literal("Fell a few whole trees, then wait for a [Sacks] message.").withStyle(ChatFormatting.GRAY));
			return lines;
		}
		lines.add(Component.literal(String.format(Locale.ROOT, "Tree size x cut %% x %.1f logs per block", perBlock)).withStyle(ChatFormatting.GRAY));
		if (check == null) {
			lines.add(Component.literal("The check with your sacks starts with new trees.").withStyle(ChatFormatting.GRAY));
			return lines;
		}
		lines.add(Component.literal(check.messages() == 1 ? "Last sacks message:" : "Last " + check.messages() + " sacks messages:").withStyle(ChatFormatting.GRAY));
		lines.add(Component.literal(String.format(Locale.ROOT, "  From trees: %,d", Math.round(check.estimated()))).withStyle(ChatFormatting.GREEN));
		lines.add(Component.literal(String.format(Locale.ROOT, "  In sacks: %,d", Math.round(check.sacks()))).withStyle(ChatFormatting.GREEN));
		double off = check.differencePercent();
		lines.add(Component.literal(String.format(Locale.ROOT, "  Difference: %+.1f%%", off)).withStyle(Math.abs(off) <= 5 ? ChatFormatting.GREEN : ChatFormatting.RED));
		return lines;
	}

	private void drawCoins(GuiGraphicsExtractor graphics, Font font, PanelData.Row row, int right, int y, int number) {
		String coins = (row.asking() ? "~" : "") + coins(row.coins());
		PanelText.right(graphics, font, coins, right, y, PanelStyle.COINS.at(number), bold().numbers());
	}

	/** By place in the whole list, so an item keeps its colour while I scroll. */
	private static int[] nameColors(List<PanelData.Row> rows) {
		Map<GameItem.Rarity, Integer> repeats = new HashMap<>();
		return rows.stream().mapToInt(row -> shades(row.rarity()).at(repeats.merge(row.rarity(), 1, Integer::sum) - 1)).toArray();
	}

	private void drawHeader(GuiGraphicsExtractor graphics, Font font, int right) {
		String trees = String.format(Locale.ROOT, "%,d", data().trees());
		graphics.pose().pushMatrix();
		graphics.pose().scale(PanelStyle.TREES_SCALE, PanelStyle.TREES_SCALE);
		PanelText.left(graphics, font, trees, 0, 0, PanelStyle.TITLE, bold().numbers());
		graphics.pose().popMatrix();

		int besideTrees = PanelText.width(font, trees, bold().numbers()) * PanelStyle.TREES_SCALE + PanelStyle.ICON_GAP;
		int lower = LETTER_HEIGHT - 1;
		if (data().session()) {
			PanelText.left(graphics, font, time(data().elapsedMs()) + (data().paused() ? " paused" : ""), besideTrees, -1, PanelStyle.LABEL, bold().rest());
			PanelText.left(graphics, font, String.format(Locale.ROOT, "%.1f TPM", data().treesPerMinute()), besideTrees, lower, PanelStyle.TITLE, bold().numbers());
		} else {
			PanelText.left(graphics, font, data().trees() == 1 ? "tree felled" : "trees felled", besideTrees, lower, PanelStyle.LABEL, bold().rest());
		}
		String rate = data().rate() == null ? "" : coins(data().rate()) + (data().session() ? "/h" : "/tree");
		PanelText.right(graphics, font, rate, right, lower, PanelStyle.COINS.first(), bold().numbers());
	}

	private static PanelStyle.Shades shades(GameItem.Rarity rarity) {
		return switch (rarity) {
			case COMMON -> PanelStyle.COMMON;
			case UNCOMMON -> PanelStyle.UNCOMMON;
			case RARE -> PanelStyle.RARE;
			case EPIC -> PanelStyle.EPIC;
			case LEGENDARY -> PanelStyle.LEGENDARY;
			case SPECIAL -> PanelStyle.SPECIAL;
		};
	}

	/** Such as x13,760. From ten million on it no longer fits, so then it is written like coins. */
	static String amount(PanelData.Row row) {
		if (row.amount() == null) return "";
		return "x" + (row.amount() >= 10_000_000 ? coins((double) row.amount()) : String.format(Locale.ROOT, "%,d", row.amount()));
	}

	/** Such as 0.1, 950, 12.4k, 53.5M or 1.28B. A dash if there is no price. */
	static String coins(Double coins) {
		if (coins == null) return "-";
		double size = Math.abs(coins);
		if (size >= 999_950_000) return String.format(Locale.ROOT, "%.2fB", coins / 1e9);
		if (size >= 999_950) return String.format(Locale.ROOT, "%.1fM", coins / 1e6);
		if (size >= 1000) return String.format(Locale.ROOT, "%.1fk", coins / 1e3);
		// Some books are sold for 0.1 coins. That isn't nothing.
		if (size > 0 && size < 1) return String.format(Locale.ROOT, "%.1f", coins);
		return String.valueOf(Math.round(coins));
	}

	/** Such as 12:40, or 1:02:40. */
	static String time(long ms) {
		long seconds = ms / 1000;
		String minutes = String.format(Locale.ROOT, "%02d:%02d", seconds / 60 % 60, seconds % 60);
		return seconds < 3600 ? minutes : seconds / 3600 + ":" + minutes;
	}

	/** Where a settings line is on the panel, or null. For the game test. */
	public Box find(String label) {
		return choiceLines.find(label);
	}

	/** For the game test. */
	public String hint() {
		data();
		return list.hint();
	}
}
