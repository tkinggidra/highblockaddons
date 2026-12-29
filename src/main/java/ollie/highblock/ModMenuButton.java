package ollie.highblock;

import com.terraformersmc.modmenu.api.ConfigScreenFactory;
import com.terraformersmc.modmenu.api.ModMenuApi;

/** Puts a settings button in Mod Menu's list. Only Mod Menu loads this class, so nobody needs to have it. */
public class ModMenuButton implements ModMenuApi {
	@Override
	public ConfigScreenFactory<?> getModConfigScreenFactory() {
		return HighBlock::settingsScreen;
	}
}
