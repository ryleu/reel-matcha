package me.ryleu.reelmatcha;

import me.ryleu.reelmatcha.minigame.FishingSessions;
import me.ryleu.reelmatcha.pattern.PatternManager;
import me.ryleu.reelmatcha.spot.SpotSettings;
import eu.pb4.polymer.resourcepack.api.PolymerResourcePackUtils;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.resource.v1.ResourceLoader;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class ReelMatcha implements ModInitializer {
	public static final String MOD_ID = "reel_matcha";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	@Override
	public void onInitialize() {
		ReelMatchaConfig.load();

		// textures are required for the dial
		PolymerResourcePackUtils.addModAssets(MOD_ID);
		PolymerResourcePackUtils.markAsRequired();

		ResourceLoader.get(PackType.SERVER_DATA).registerReloadListener(id("fishing_patterns"), PatternManager.INSTANCE);
		ResourceLoader.get(PackType.SERVER_DATA).registerReloadListener(id("fishing_spots"), SpotSettings.LOADER);

		ServerTickEvents.END_SERVER_TICK.register(server -> FishingSessions.tick());
		ServerLifecycleEvents.SERVER_STOPPING.register(server -> FishingSessions.clear());
	}

	public static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath(MOD_ID, path);
	}
}
