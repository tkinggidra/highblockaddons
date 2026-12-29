package ollie.highblock.core;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Comparator;
import java.util.Optional;
import java.util.function.Consumer;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import net.minecraft.network.chat.Component;

/**
 * Asks GitHub once per launch whether there is a newer version, and says so once per version. It never downloads or installs anything, and
 * the request says nothing about me. Without an answer (no internet, no release yet, too many questions) it just doesn't know.
 */
public final class Updates {
	/** Where the mod lives. The page for people, not for the check. */
	public static final String PAGE = "https://github.com/tkinggidra/highblockaddons";
	private static final String GITHUB = "https://api.github.com";
	private static final String RELEASES = "/repos/tkinggidra/highblockaddons/releases?per_page=30";
	private static final Duration TIMEOUT = Duration.ofSeconds(8);

	/** @param tag what the release is called on GitHub, such as "v1.1.0" */
	record Release(Version version, String tag) {
	}

	private enum State { NOT_ASKED, ASKING, NO_ANSWER, ANSWERED }

	private final String mine;
	private final String server;
	private final GeneralConfig config;
	private final Runnable save;
	// Volatile: written by the thread that asks, read by the game. The state comes last.
	private volatile Release newest;
	private volatile State state = State.NOT_ASKED;

	/**
	 * @param mine   the version that is running
	 * @param server instead of GitHub, for the tests, or null
	 */
	public Updates(String mine, String server, GeneralConfig config, Runnable save) {
		this.mine = mine;
		this.server = server == null ? GITHUB : server;
		this.config = config;
		this.save = save;
	}

	/** Call every tick while I'm on SkyBlock. */
	public void tick(Consumer<Component> chat) {
		if (!config.checkVersion) return;
		ask();
		if (!isOld() || newest.version().toString().equals(config.toldVersion)) return;
		config.toldVersion = newest.version().toString();
		save.run();
		chat.accept(ModChat.line("Version " + newest.version() + " is out. You have " + mine + ". ").copy()
				.append(ModChat.link("Download page", downloadPage())).append(" ").append(ModChat.settings("home")));
	}

	/** Only the first time. The home page asks too, so that it also works outside SkyBlock. */
	public void ask() {
		if (!config.checkVersion || state != State.NOT_ASKED) return;
		state = State.ASKING;
		Thread.ofVirtual().name("highblock-version").start(this::askNow);
	}

	private void askNow() {
		try (HttpClient client = HttpClient.newBuilder().connectTimeout(TIMEOUT).build()) {
			HttpRequest request = HttpRequest.newBuilder(URI.create(server + RELEASES)).timeout(TIMEOUT)
					.header("User-Agent", "minecraft-mod").header("Accept", "application/vnd.github+json").build();
			HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
			if (response.statusCode() != 200) throw new IOException("answer " + response.statusCode());
			newest = newest(JsonParser.parseString(response.body()).getAsJsonArray(), mine).orElse(null);
			state = newest == null ? State.NO_ANSWER : State.ANSWERED;
		} catch (IOException | RuntimeException e) {
			ModLog.LOGGER.debug("Could not look for a newer version", e); // Not worth a warning: nothing is broken.
			state = State.NO_ANSWER;
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
		}
	}

	/** Early versions only count for someone who has one. */
	static Optional<Release> newest(JsonArray releases, String mine) {
		boolean early = Version.parse(mine).map(Version::isEarly).orElse(false);
		return releases.asList().stream().map(JsonElement::getAsJsonObject).filter(one -> !is(one, "draft") && (early || !is(one, "prerelease")))
				.map(one -> one.get("tag_name").getAsString())
				.flatMap(tag -> Version.parse(tag).map(version -> new Release(version, tag.strip())).stream())
				.filter(one -> early || !one.version().isEarly())
				.max(Comparator.comparing(Release::version));
	}

	private static boolean is(JsonObject release, String what) {
		return release.has(what) && release.get(what).getAsBoolean();
	}

	/** Whether there is a newer one. */
	public boolean isOld() {
		return config.checkVersion && state == State.ANSWERED && Version.parse(mine).map(version -> version.compareTo(newest.version()) < 0).orElse(false);
	}

	public boolean knowsReleases() {
		return state == State.ANSWERED;
	}

	/** For the top of the home page. */
	public String title() {
		return isOld() ? "§c" + mine + " §7→ §a" + newest.version() : mine;
	}

	public String text() {
		if (!config.checkVersion) return "The version check is off";
		return switch (state) {
			case NOT_ASKED, ASKING -> "Looking for a newer version...";
			case NO_ANSWER -> "I can't see any releases on GitHub right now";
			case ANSWERED -> isOld() ? "A newer version is out" : "You have the newest version";
		};
	}

	/** Made here and not taken from the answer, so it can only lead to our own page. */
	public String downloadPage() {
		return newest == null ? changelog() : PAGE + "/releases/tag/" + newest.tag();
	}

	public String changelog() {
		return PAGE + "/releases";
	}
}
