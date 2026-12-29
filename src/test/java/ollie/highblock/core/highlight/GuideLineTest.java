package ollie.highblock.core.highlight;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

class GuideLineTest {
	/** Looking up, down, sideways and away from it. The line has to start at my crosshair and never go behind the camera. */
	@Test
	void startsAtTheCrosshairWhereverILook() {
		Vector3f hive = new Vector3f(12, 5, -30);
		for (int up = -90; up <= 90; up += 15) {
			for (int around = 0; around < 360; around += 15) {
				Quaternionf camera = new Quaternionf().rotationYXZ((float) Math.toRadians(around), (float) Math.toRadians(up), 0);
				Vector3f seen = camera.conjugate(new Quaternionf()).transform(new Vector3f(hive));
				List<Vector3f> line = GuideLine.ends(new Vector3f(seen));
				Vector3f from = line.get(0), to = line.get(1);
				assertEquals(0, from.x);
				assertEquals(0, from.y);
				assertTrue(to.z <= -0.099f, "behind the camera at " + up + ", " + around);
				if (seen.z < -0.1f) assertEquals(seen, to, "ends at the hive");
				// Otherwise it still goes to the right side of the screen.
				else if (Math.abs(seen.x) > 1) assertEquals(Math.signum(seen.x), Math.signum(to.x));
			}
		}
		assertEquals(List.of(), GuideLine.ends(new Vector3f(0.01f, 0, -20)), "I look straight at it");
	}
}
