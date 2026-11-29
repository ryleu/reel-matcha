package me.ryleu.reelmatcha;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/** reel input settings {@code config/reel_matcha.json}. */
public class ReelMatchaConfig {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static ReelMatchaConfig instance = new ReelMatchaConfig();

	/** stun duration when you miss */
	public int missStunTicks = 12;
	/** extra angle that is considered a hit even when it should miss */
	public float hitToleranceDegrees = 4.0f;

	public static ReelMatchaConfig get() {
		return instance;
	}

	public static void load() {
		Path path = FabricLoader.getInstance().getConfigDir().resolve(ReelMatcha.MOD_ID + ".json");
		try {
			if (Files.exists(path)) {
				ReelMatchaConfig loaded = GSON.fromJson(Files.readString(path), ReelMatchaConfig.class);
				if (loaded != null)
					instance = loaded;
			}
			instance.sanitize();
			// need to write back just in case i add more config options
			Files.writeString(path, GSON.toJson(instance));
		} catch (IOException | RuntimeException e) {
			ReelMatcha.LOGGER.error("Could not read {}, using defaults", path, e);
			instance = new ReelMatchaConfig();
		}
	}

	private void sanitize() {
		missStunTicks = Math.max(0, missStunTicks);
		hitToleranceDegrees = Math.max(0, hitToleranceDegrees);
	}
}
