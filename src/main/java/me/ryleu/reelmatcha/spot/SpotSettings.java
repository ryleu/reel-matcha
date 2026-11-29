package me.ryleu.reelmatcha.spot;

import com.google.gson.JsonElement;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import me.ryleu.reelmatcha.ReelMatcha;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimplePreparableReloadListener;
import net.minecraft.tags.TagKey;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.level.biome.Biome;

import java.io.IOException;
import java.io.Reader;
import java.util.Optional;

/**
 * stock and replenishment rules / config
 * {@code data/reel_matcha/reel_matcha/fishing_spots.json}.
 *
 * @param radius              chunk radius that is depleted when fishing
 * @param stock               fish an ordinary chunk carries
 * @param richStock           fish a chunk in a rich biome carries
 * @param richBiomes          biome tag marking the rich chunks
 * @param replenishInterval   ticks before attempting a replenish
 * @param replenishChance     chance that a regular chunk will replenish
 * @param richReplenishChance chance that a rich chunk will replenish
 * @param restockCertainty    how certain we must be that the chunk will replenish from all of the rolls before we skip rolling
 */
public record SpotSettings(
		int radius,
		int stock,
		int richStock,
		Identifier richBiomes,
		int replenishInterval,
		float replenishChance,
		float richReplenishChance,
		float restockCertainty
) {
	public static final Codec<SpotSettings> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			Codec.intRange(0, 4).optionalFieldOf("radius", 1).forGetter(SpotSettings::radius),
			Codec.intRange(0, 64).optionalFieldOf("stock", 1).forGetter(SpotSettings::stock),
			Codec.intRange(0, 64).optionalFieldOf("rich_stock", 1).forGetter(SpotSettings::richStock),
			Identifier.CODEC.optionalFieldOf("rich_biomes", ReelMatcha.id("rich_waters")).forGetter(SpotSettings::richBiomes),
			Codec.intRange(1, Integer.MAX_VALUE).optionalFieldOf("replenish_interval", 24000).forGetter(SpotSettings::replenishInterval),
			Codec.floatRange(0, 1).optionalFieldOf("replenish_chance", 0.3f).forGetter(SpotSettings::replenishChance),
			Codec.floatRange(0, 1).optionalFieldOf("rich_replenish_chance", 0.5f).forGetter(SpotSettings::richReplenishChance),
			Codec.floatRange(0.5f, 0.9999f).optionalFieldOf("restock_certainty", 0.99f).forGetter(SpotSettings::restockCertainty)
	).apply(instance, SpotSettings::new));

	public static final SpotSettings DEFAULT = new SpotSettings(1, 1, 1, ReelMatcha.id("rich_waters"), 24000, 0.3f, 0.5f, 0.99f);

	private static final Identifier FILE = ReelMatcha.id("reel_matcha/fishing_spots.json");
	private static volatile SpotSettings current = DEFAULT;

	public static SpotSettings get() {
		return current;
	}

	public TagKey<Biome> richBiomeTag() {
		return TagKey.create(Registries.BIOME, richBiomes);
	}

	public int capacity(boolean rich) {
		return rich ? richStock : stock;
	}

	public float replenishChance(boolean rich) {
		return rich ? richReplenishChance : replenishChance;
	}

	/**
	 * figure out how many rolls we'd need to be `chance` certain that we will restcok `missing` fish
	 */
	public long rollsUntilCertain(float chance, int missing) {
		if (chance <= 0)
			return Long.MAX_VALUE;
		if (chance >= 1)
			return missing;
		return missing * (long) Math.ceil(Math.log(1 - restockCertainty) / Math.log(1 - chance));
	}

	/** Read settings when datapack reloads. */
	public static final SimplePreparableReloadListener<SpotSettings> LOADER = new SimplePreparableReloadListener<>() {
		@Override
		protected SpotSettings prepare(ResourceManager manager, ProfilerFiller profiler) {
			Optional<Resource> resource = manager.getResource(FILE);
			if (resource.isEmpty())
				return DEFAULT;
			try (Reader reader = resource.get().openAsReader()) {
				JsonElement json = JsonParser.parseReader(reader);
				return CODEC.parse(JsonOps.INSTANCE, json)
						.resultOrPartial(error -> ReelMatcha.LOGGER.error("Invalid {}: {}", FILE, error))
						.orElse(DEFAULT);
			} catch (IOException | JsonParseException e) {
				ReelMatcha.LOGGER.error("Could not read {}", FILE, e);
				return DEFAULT;
			}
		}

		@Override
		protected void apply(SpotSettings settings, ResourceManager manager, ProfilerFiller profiler) {
			current = settings;
		}
	};
}
