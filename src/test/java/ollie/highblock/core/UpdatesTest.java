package ollie.highblock.core;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;

import com.google.gson.JsonParser;

import org.junit.jupiter.api.Test;

class UpdatesTest {
	@Test
	void versionsInOrder() {
		List<Version> order = java.util.stream.Stream.of("0.9.9", "1.0.0-beta", "1.0.0-rc4", "1.0.0-rc5", "v1.0.0-rc10", "1.0.0", "1.0.1", "1.2", "1.10.0", "v2.0.0").map(text -> Version.parse(text).orElseThrow()).toList();
		for (int i = 0; i < order.size(); i++) {
			for (int j = 0; j < order.size(); j++) assertEquals(Integer.compare(i, j), Integer.signum(order.get(i).compareTo(order.get(j))), order.get(i) + " and " + order.get(j));
		}
		for (String wrong : List.of("", "latest", "1", "1.0.0/../x", "1.0.0 beta")) assertTrue(Version.parse(wrong).isEmpty(), wrong);
	}

	@Test
	void earlyVersionsOnlyForWhoHasOne() {
		var releases = JsonParser.parseString("""
				[{"tag_name": "v1.2.0", "draft": true}, {"tag_name": "v1.1.0-rc1", "prerelease": true}, {"tag_name": "nightly"}, {"tag_name": "v1.0.1"}, {"tag_name": "v1.0.0"}]""").getAsJsonArray();
		assertEquals("v1.0.1", Updates.newest(releases, "1.0.0").orElseThrow().tag());
		assertEquals("v1.1.0-rc1", Updates.newest(releases, "1.0.0-rc5").orElseThrow().tag());
		assertTrue(Updates.newest(JsonParser.parseString("[]").getAsJsonArray(), "1.0.0").isEmpty());
	}
}
