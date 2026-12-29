package ollie.highblock.features.foraging.helpers;

import java.util.List;

import ollie.highblock.core.Guard;
import ollie.highblock.core.Moment;
import ollie.highblock.core.panel.ItemPicture;
import ollie.highblock.features.foraging.GameItem;
import ollie.highblock.features.foraging.GiftFormat;

import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;

/** A few words in the middle of the screen, for a moment. More at once go one after another, see AlertQueue. */
public class Alert {
	private static final long FADE_MS = 500;
	private static final float SCALE = 2, LEAST_SCALE = 1.5f;
	/** Of the screen, so it stays between the panels and the sidebar. */
	private static final int WIDEST_PERCENT = 60;
	private static final int BELOW_MIDDLE = 10;
	private static final int ITEM = 16;
	private static final int GAP = 4;

	/** What goes first when there are more at once. */
	static final int TIMBER = 0, BEACON = 1, HIVE = 2, MOB = 5;
	private static final int DROP = 3;

	private record Words(Component text, ItemStack item) {
	}

	private static final AlertQueue<Words> QUEUE = new AlertQueue<>();
	private static final Moment START = Moment.now();

	private Alert() {
	}

	/** Call once, when the game starts. */
	static void register() {
		HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("highblock", "alert"), (graphics, time) -> Guard.run("an alert", () -> draw(graphics)));
	}

	/** @param rank see the numbers above */
	public static void show(String words, int color, int rank) {
		show(Component.literal(words).withStyle(style -> style.withColor(color).withBold(true)), null, rank);
	}

	/** @param icon or null */
	public static void show(Component words, ItemStack icon, int rank) {
		QUEUE.add(new Words(words, icon), words.getString(), rank, now());
	}

	private static long now() {
		return Moment.now().msSince(START);
	}

	/** Of a drop with this rarity. */
	static int rank(GameItem.Rarity rarity) {
		return DROP + rarity.ordinal();
	}

	/** With letters that keep changing on both sides. */
	static Component timber() {
		String side = "<gradient:#ff2a2a:#ff2a2a>X</gradient>";
		Component middle = GiftFormat.render("<gradient:#ff2a2a:#ff7a5c><bold>TIMBER!</bold></gradient>", name -> null, name -> null).getFirst();
		Component scrambled = GiftFormat.render(side, name -> null, name -> null).getFirst().copy().withStyle(style -> style.withObfuscated(true).withBold(true));
		return Component.empty().append(scrambled).append(" ").append(middle).append(" ").append(scrambled);
	}

	/** Each in its own colour. */
	static Component drops(List<Component> names) {
		var all = Component.empty().withStyle(style -> style.withBold(true));
		for (int i = 0; i < names.size(); i++) {
			if (i > 0) all.append(", ");
			all.append(names.get(i));
		}
		return all.append("!");
	}

	private static void draw(GuiGraphicsExtractor graphics) {
		AlertQueue.Now<Words> now = QUEUE.now(now());
		if (now == null) return;
		var font = Minecraft.getInstance().font;
		ItemStack item = now.what().item();
		int beforeText = item == null ? 0 : ITEM + GAP;
		int room = graphics.guiWidth() * WIDEST_PERCENT / 100;
		// A long name first gets a little smaller, and then goes on on the next line.
		float scale = Math.clamp((float) room / (beforeText + font.width(now.what().text())), LEAST_SCALE, SCALE);
		List<FormattedCharSequence> lines = font.split(now.what().text(), (int) Math.ceil(room / scale) - beforeText);
		int width = beforeText + lines.stream().mapToInt(font::width).max().orElse(0);
		graphics.pose().pushMatrix();
		graphics.pose().translate(graphics.guiWidth() / 2f, graphics.guiHeight() / 2f + BELOW_MIDDLE);
		graphics.pose().scale(scale, scale);
		int alpha = Math.max(8, (int) Math.min(255, now.leftMs() * 255 / FADE_MS));
		if (item != null && now.leftMs() > FADE_MS / 2) ItemPicture.draw(graphics, item, -width / 2, -(ITEM - font.lineHeight) / 2, ITEM);
		int y = 0;
		for (FormattedCharSequence line : lines) {
			graphics.text(font, line, (beforeText - font.width(line)) / 2, y, ARGB.color(alpha, 0xFFFFFF), true);
			y += font.lineHeight + 1;
		}
		graphics.pose().popMatrix();
	}

	/** For the game test: what shows now, or null. */
	public static String shown() {
		AlertQueue.Now<Words> now = QUEUE.now(now());
		return now == null ? null : now.text();
	}
}
