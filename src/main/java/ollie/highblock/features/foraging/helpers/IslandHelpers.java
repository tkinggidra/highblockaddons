package ollie.highblock.features.foraging.helpers;

import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Queue;
import java.util.Set;
import java.util.function.BiPredicate;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.regex.Pattern;

import com.mojang.blaze3d.platform.InputConstants;

import ollie.highblock.core.Guard;
import ollie.highblock.core.ChatText;
import ollie.highblock.core.Core;
import ollie.highblock.core.Island;
import ollie.highblock.core.ModChat;
import ollie.highblock.core.Price;
import ollie.highblock.core.PriceTable;
import ollie.highblock.core.Sidebar;
import ollie.highblock.core.TabList;
import ollie.highblock.core.ToggleKey;
import ollie.highblock.core.panel.PanelStyle;
import ollie.highblock.features.foraging.GameItem;
import ollie.highblock.features.foraging.PanelLine;
import ollie.highblock.features.foraging.TreeType;

import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

/** Everything useful on the foraging islands that isn't a tree. It only draws and tells; it never does anything for me. */
public class IslandHelpers {
	private static final int DEMO_EVERY_TICKS = 60;
	private static final Pattern TIMBER = Pattern.compile("TIMBER! You felled the entire \\w+ Tree!");

	private static final int LOOK_EVERY_TICKS = 20;
	private static final int OTHER_DROP = 0xFF7AF0;

	private final Core core;
	private final BiPredicate<TreeType, BlockPos> isTree;
	private final Function<TreeType, String> cutFirst;
	private final Function<String, ItemStack> icons;
	private Contest contest;
	private int ticks;
	private final HiveGuide hives;
	private final PlantMarks plants;
	private final TreeProgress progress;
	private final Quiet quiet;
	private final BeaconHelper beacon;
	private final HelpersConfig config;
	private final DailyBuff buff = new DailyBuff();
	private final AxeTimers axe = new AxeTimers();
	private final BeaconBoost boost = new BeaconBoost();
	private final ChatNoise noise = new ChatNoise();
	private final SisterChat sisters = new SisterChat(ModChat::show);
	private String buffOf;
	private final Queue<Runnable> demo = new ArrayDeque<>();
	private int demoWait;

	/**
	 * @param cutFirst which part of a tree comes first, or null if we don't know
	 * @param icons    the item for a name
	 * @param backIn   when the tree I hit is back, or null if we don't know
	 * @param isTree   whether that log is part of a tree. Buildings have logs too
	 */
	public IslandHelpers(Core core, Path folder, HelpersConfig config, Function<TreeType, String> cutFirst, Function<String, ItemStack> icons, Supplier<String> backIn, BiPredicate<TreeType, BlockPos> isTree) {
		this.isTree = isTree;
		this.icons = icons;
		this.cutFirst = cutFirst;
		this.core = core;
		this.config = config;
		progress = new TreeProgress(config, backIn);
		Alert.register();
		quiet = new Quiet(config);
		beacon = new BeaconHelper(config);
		HeartIcons.register(config);
		new MenuHints(config, name -> {
			PriceTable prices = core.prices().latest();
			Price price = prices == null ? null : prices.price(name, core.general().prices);
			return price == null ? null : price.coins();
		});
		HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("highblock", "tree_progress"), (graphics, time) -> Guard.run("tree progress", () -> progress.draw(graphics)));
		hives = new HiveGuide(config, core.highlights().config(), folder.resolve("honeyhives.json"), core.profiles()::current);
		config.hiveKey = new ToggleKey("key.foraging.honeyhives", InputConstants.KEY_N, hives::toggle);
		plants = new PlantMarks(config, core.highlights().config());
		core.highlights().add(plants::addTo);
		core.highlights().add(hives::addTo);
		core.highlights().addText(hives::drawText);
		core.highlights().addLine(hives::line);
	}

	public void tick(Minecraft client) {
		Island island = client.player == null ? null : core.islands().current();
		BlockPos me = client.player == null ? BlockPos.ZERO : client.player.blockPosition();
		BlockPos aim = client.hitResult instanceof BlockHitResult at && at.getType() == HitResult.Type.BLOCK ? at.getBlockPos() : null;
		Guard.run("honeyhives", () -> hives.tick(client.level, island, me, aim));
		Guard.run("plants", () -> plants.tick(client.level, island, me));
		Guard.run("tree progress", () -> progress.tick(island == null ? null : client.level));
		Guard.run("the quiet", () -> quiet.tick(client.level, island));
		Guard.run("the beacon", () -> beacon.tick(client, island));
		if (island != null) aim(client, island);
		if (ticks++ % LOOK_EVERY_TICKS == 0) {
			List<String> tab = island == null ? List.of() : TabList.lines(client);
			boost.onTabList(tab);
			contest = island == null ? null : Contest.read(Sidebar.lines(client));
		}
		sisters.tick(System.currentTimeMillis());
		String profile = core.profiles().current();
		if (profile != null && !profile.equals(buffOf)) {
			if (buffOf != null) buff.clear();
			buffOf = profile;
		}
		if (demoWait > 0) demoWait--;
		else if (!demo.isEmpty()) {
			demo.remove().run();
			demoWait = DEMO_EVERY_TICKS;
		}
	}

	/** Returns whether we show this message ourselves, in a shorter way. */
	public boolean onMessage(Component message) {
		if (Minecraft.getInstance().player == null) return false;
		long now = System.currentTimeMillis();
		for (String line : ChatText.plain(message).split("\n")) {
			hives.onMessage(line.strip(), Minecraft.getInstance().player.blockPosition());
			if (core.islands().current() != null && TIMBER.matcher(line.strip()).matches()) {
				progress.onFelled();
				timber();
			}
			if (line.strip().equals(ChatNoise.REGROWING)) progress.onRegrowing();
			buff.onMessage(line.strip());
			axe.onMessage(line.strip(), now);
			boost.onMessage(line.strip(), now);
			progress.tip().onMessage(line.strip(), now);
		}
		if (noise.hides(ChatText.plain(message), config, core.islands().current() != null, now)) return true;
		return config.sisters && sisters.accept(message, now);
	}

	/** What goes on the buffs panel. */
	public List<PanelLine> lines() {
		List<PanelLine> lines = new ArrayList<>();
		if (config.buff) buff.lines().forEach(line -> lines.add(buffLine(line)));
		long now = System.currentTimeMillis();
		PanelLine beaconLine = config.beaconBoost ? boost.line(now) : null;
		if (beaconLine != null) lines.add(beaconLine);
		if (config.contestTimer && contest != null) lines.addAll(contest.lines());
		else if (config.contestTimer && core.islands().current() != Island.THE_PARK && Contests.countdown(now) != null) lines.add(new PanelLine("Contest ends in", Contests.countdown(now)));
		String ability = config.axe ? axe.text(now) : null;
		if (ability != null) lines.add(new PanelLine(ability.substring(0, ability.lastIndexOf(": ")), ability.substring(ability.lastIndexOf(": ") + 2)));
		return lines;
	}

	/** Such as "Lottery" and "+50 Fig Fortune". Only fortune has a colour. */
	static PanelLine buffLine(String buff) {
		int split = buff.indexOf(": ");
		if (split < 0) return new PanelLine(buff, "");
		return new PanelLine(buff.substring(0, split), buff.substring(split + 2), buff.endsWith(" Fortune") ? PanelStyle.FORTUNE : PanelLine.USUAL);
	}

	public void onHit(TreeType type, BlockPos pos) {
		progress.onHit(type, pos);
	}

	/**
	 * After each gift.
	 *
	 * @param rare the names of its rare drops
	 * @param text the gift as it was in chat
	 */
	public void onGift(List<String> rare, List<String> text) {
		if (config.dropAlert && !rare.isEmpty()) drops(rare);
		else RareAlerts.mob(text, config.mobAlert).ifPresent(this::mob);
	}

	private void drops(List<String> names) {
		config.rareSound.play();
		GameItem first = GameItem.fromName(names.getFirst());
		Alert.show(Alert.drops(names.stream().map(IslandHelpers::name).toList()), first == null ? null : icons.apply(first.displayName()),
				names.stream().map(GameItem::fromName).mapToInt(item -> item == null ? Alert.MOB : Alert.rank(item.rarity())).max().orElse(Alert.MOB));
	}

	/** In the colour of its rarity. */
	private static Component name(String drop) {
		GameItem item = GameItem.fromName(drop);
		int color = item == null ? OTHER_DROP : item.rarity().color();
		return Component.literal(item == null ? drop : item.displayName()).withStyle(style -> style.withColor(color));
	}

	private void mob(String name) {
		config.rareSound.play();
		Alert.show(name + "!", OTHER_DROP, Alert.MOB);
	}

	private void timber() {
		if (!config.timberAlert) return;
		config.timberSound.play();
		Alert.show(Alert.timber(), null, Alert.TIMBER);
	}

	/** Before the first hit is the moment to say which part comes first. */
	private void aim(Minecraft client, Island island) {
		if (!client.player.getMainHandItem().is(ItemTags.AXES) || !(client.hitResult instanceof BlockHitResult at) || at.getType() != HitResult.Type.BLOCK) return;
		TreeType type = TreeType.of(island, client.level.getBlockState(at.getBlockPos()).getBlock());
		if (type != null && isTree.test(type, at.getBlockPos())) progress.onAim(type, at.getBlockPos(), cutFirst.apply(type));
	}

	/** For /highblock demo: every signal once, one after the other. */
	public void demo(Runnable... others) {
		demo.clear();
		demo.addAll(List.of(hives::allBack, this::timber, beacon::alert, () -> drops(List.of(GameItem.CHAMELEON_SHARD.displayName())), () -> mob("Dreadwing")));
		demo.addAll(List.of(others));
	}

	/** For the game test. */
	public BlockPos nextHive() {
		return hives.target();
	}

	/** For the game test. */
	public String guide() {
		return hives.toggle();
	}

	/** For the game test. */
	public String regrowing() {
		return progress.regrowing();
	}

	/** For the game test: "FIG 88", or null. */
	public String progress() {
		return progress.shown() == null ? null : progress.shown().tree() + " " + progress.shown().percent();
	}

	/** For the game test. */
	public Set<BlockPos> plants() {
		return plants.places();
	}
}
