package ollie.highblock.features.foraging.insights;

import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

import ollie.highblock.core.mods.KnownMods;
import ollie.highblock.core.mods.OtherMod;
import ollie.highblock.features.foraging.ForagingConfig;
import ollie.highblock.features.foraging.SweepMessages;

/** Which features of other mods do the same as ours, so I can turn them off there. */
public final class Overlap {
	/**
	 * @param mod   its id
	 * @param path  of the switch in its settings
	 * @param name  what that mod calls it, about
	 * @param place of our own on the settings screen, as in Menu.find
	 * @param ours  whether we do it now
	 * @param more  it does more than foraging, so it is never turned off together with the others
	 */
	public record Same(String mod, String path, String name, String place, Predicate<ForagingConfig> ours, boolean more) {
		/** Both do it now. */
		public boolean isTwice(Map<String, OtherMod> mods, ForagingConfig config) {
			OtherMod other = mods.get(mod);
			return other != null && ours.test(config) && Boolean.TRUE.equals(other.isOn(path));
		}
	}

	private static final List<Same> ALL = List.of(
			skyHanni("foraging.tracker.enabled", "Foraging tracker", "panels/show", c -> c.tracker.show),
			skyHanni("foraging.trees.progress.enabled", "Tree progress", "trees/treeProgress", c -> c.helpers.treeProgress),
			skyHanni("foraging.trees.compactSweepDetails", "Compact sweep details", "chat/sweep", c -> c.chat.sweep != SweepMessages.FULL),
			skyHanni("foraging.trees.muteBreaking", "Mute tree breaking", "chat/mute", c -> c.helpers.mute),
			skyHanni("foraging.mutePhantoms", "Mute phantoms", "chat/mute", c -> c.helpers.mute),
			skyHanni("foraging.muteFusionMachine", "Mute fusion machine", "chat/mute", c -> c.helpers.mute),
			skyHanni("foraging.trees.cleanView.hideTreeBlocks", "Clean view: tree blocks", "chat/hideFallingLogs", c -> c.helpers.hideFallingLogs),
			skyHanni("foraging.starlynContest.compactResults", "Compact contest results", "chat/sisters", c -> c.helpers.sisters),
			skyHanni("foraging.starlynContest.starlynCouponProfitEnabled", "Coupon profit", "islands/couponPrices", c -> c.helpers.couponPrices),
			skyHanni("foraging.foragingBeacon.enabled", "Beacon solver", "islands/beaconTuning", c -> c.helpers.beaconTuning),
			skyHanni("foraging.foragingBeacon.beaconAlert", "Beacon alert", "islands/beaconAlert", c -> c.helpers.beaconAlert),
			skyHanni("foraging.honeyhiveReminder.enabled", "Honeyhive reminder", "chat/hiveSound", c -> c.helpers.hiveSound.on),
			skyHanni("foraging.honeyhiveReminder.queenBeeNotification", "Queen Bee title", "islands/queenBee", c -> c.helpers.queenBee),
			skyHanni("foraging.hotf.levelStackSize", "Heart of the Forest: level stack", "islands/heartLevels", c -> c.helpers.heartLevels),
			new Same(KnownMods.SKYHANNI, "skillProgress.overflowConfig.enableInChat", "Overflow level up in chat, for all skills", "levels/levelUp", c -> c.levels.levelUp, true),
			skyblocker("foraging.enableTreeFelledNotification", "Tree felled notification", "islands/timberAlert", c -> c.helpers.timberAlert),
			skyblocker("foraging.sweepOverlay.enableSweepOverlay", "Sweep overlay", "trees/Sweep border", c -> c.sweepArea.show),
			skyblocker("foraging.moongladeMarsh.enableLushlilacHighlighter", "Lushlilac highlighter", "islands/lushlilac", c -> c.helpers.lushlilac),
			skyblocker("foraging.moongladeMarsh.enableSeaLumiesHighlighter", "Sea lumies highlighter", "islands/seaLumies", c -> c.helpers.seaLumies),
			skyblocker("foraging.moongladeMarsh.enableTunerSolver", "Beacon tuner solver", "islands/beaconTuning", c -> c.helpers.beaconTuning),
			skyblocker("foraging.torrhusCanyon.enableRubyVeilshroomHighlighter", "Ruby veilshroom highlighter", "islands/veilshrooms", c -> c.helpers.veilshrooms),
			skyblocker("foraging.torrhusCanyon.enableHoneyhiveHighlighter", "Honeyhive highlighter", "islands/hiveLine", c -> c.helpers.hiveLine),
			skyblocker("hunting.moongladeMobs.silencePhantoms", "Silence phantoms", "chat/mute", c -> c.helpers.mute),
			new Same(KnownMods.SCT, "foraging.hotfConfig.axeAbilityConfig.displayAxeAbility", "Axe ability", "panels/axe", c -> c.helpers.axe, false),
			new Same(KnownMods.SCT, "foraging.hotfConfig.lotteryConfig.enableLottery", "Lottery", "panels/buff", c -> c.helpers.buff, false),
			new Same(KnownMods.SCT, "foraging.hotfConfig.beekeeperConfig.enableBeekeeper", "Beekeeper", "panels/buff", c -> c.helpers.buff, false),
			new Same(KnownMods.SKYOCEAN, "galatea.muteThePhantoms", "Mute the phantoms", "chat/mute", c -> c.helpers.mute, false),
			new Same(KnownMods.SKYOCEAN, "foraging.hotfStackSize", "Heart of the Forest: level stack", "islands/heartLevels", c -> c.helpers.heartLevels, false),
			new Same(KnownMods.SKYSOFT, "foraging.honeyhiveHelper.enabled", "Honeyhive helper", "chat/hiveSound", c -> c.helpers.hiveSound.on, false));

	private Overlap() {
	}

	private static Same skyHanni(String path, String name, String place, Predicate<ForagingConfig> ours) {
		return new Same(KnownMods.SKYHANNI, path, name, place, ours, false);
	}

	private static Same skyblocker(String path, String name, String place, Predicate<ForagingConfig> ours) {
		return new Same(KnownMods.SKYBLOCKER, path, name, place, ours, false);
	}

	public static List<Same> all() {
		return ALL;
	}
}
