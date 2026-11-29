package me.ryleu.reelmatcha.pattern;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.biome.Biome;

import java.util.List;

/**
 * How the reeling dial behaves in a set of biomes.
 *
 * @param biomes         biome ids, or biome tags prefixed with {@code #}
 * @param priority       higher is applied over lower
 * @param speed          degrees the pointer moves per tick
 * @param zones          the target arcs on the dial
 * @param reverseOnHit   whether the pointer changes direction after each hit
 * @param shuffleOnHit   whether the zones move after each hit
 * @param consumeZones   whether a zone vanishes once hit
 * @param zoneDrift      degrees the zones rotate per tick
 * @param speedWobble    how far the pointer speed swings, as a fraction of {@code speed}
 * @param wobblePeriod   ticks for one full swing of the pointer speed
 * @param startProgress  percent the catch starts at
 * @param decay          percent of the catch lost per second once the player has started reeling
 * @param hitProgress    percent gained by a hit
 * @param missPenalty    percent lost by a miss
 */
public record FishingPattern(
		List<String> biomes,
		int priority,
		float speed,
		List<Zone> zones,
		boolean reverseOnHit,
		boolean shuffleOnHit,
		boolean consumeZones,
		float zoneDrift,
		float speedWobble,
		int wobblePeriod,
		float startProgress,
		float decay,
		float hitProgress,
		float missPenalty
) {
	public static final Codec<FishingPattern> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			Codec.STRING.listOf().optionalFieldOf("biomes", List.of()).forGetter(FishingPattern::biomes),
			Codec.INT.optionalFieldOf("priority", 0).forGetter(FishingPattern::priority),
			Codec.floatRange(1, 40).optionalFieldOf("speed", 9f).forGetter(FishingPattern::speed),
			Zone.CODEC.listOf(1, 8).fieldOf("zones").forGetter(FishingPattern::zones),
			Codec.BOOL.optionalFieldOf("reverse_on_hit", false).forGetter(FishingPattern::reverseOnHit),
			Codec.BOOL.optionalFieldOf("shuffle_on_hit", false).forGetter(FishingPattern::shuffleOnHit),
			Codec.BOOL.optionalFieldOf("consume_zones", false).forGetter(FishingPattern::consumeZones),
			Codec.floatRange(-20, 20).optionalFieldOf("zone_drift", 0f).forGetter(FishingPattern::zoneDrift),
			Codec.floatRange(0, 0.9f).optionalFieldOf("speed_wobble", 0f).forGetter(FishingPattern::speedWobble),
			Codec.intRange(1, 1200).optionalFieldOf("wobble_period", 60).forGetter(FishingPattern::wobblePeriod),
			Codec.floatRange(1, 99).optionalFieldOf("start_progress", 30f).forGetter(FishingPattern::startProgress),
			Codec.floatRange(0, 100).optionalFieldOf("decay", 3f).forGetter(FishingPattern::decay),
			Codec.floatRange(0, 100).optionalFieldOf("hit_progress", 18f).forGetter(FishingPattern::hitProgress),
			Codec.floatRange(0, 100).optionalFieldOf("miss_penalty", 10f).forGetter(FishingPattern::missPenalty)
	).apply(instance, FishingPattern::new));

	/** Fallback dial. */
	public static final FishingPattern FALLBACK = new FishingPattern(
			List.of(), Integer.MIN_VALUE, 6f,
			List.of(new Zone(0, 20), new Zone(60, 20), new Zone(120, 20),
					new Zone(180, 20), new Zone(240, 20), new Zone(300, 20)),
			false, false, false, 0f, 0f, 60, 30f, 1.5f, 25f, 5f
	);

	public boolean matches(Holder<Biome> biome) {
		if (biomes.isEmpty())
			return true;
		for (String entry : biomes) {
			boolean isTag = entry.startsWith("#");
			Identifier id = Identifier.tryParse(isTag ? entry.substring(1) : entry);
			if (id == null)
				continue;
			if (isTag ? biome.is(TagKey.create(Registries.BIOME, id)) : biome.is(ResourceKey.create(Registries.BIOME, id)))
				return true;
		}
		return false;
	}

	/**
	 * @param angle center of the arc, in degrees clockwise from the top of the dial
	 * @param width arc length in degrees
	 */
	public record Zone(float angle, int width) {
		public static final Codec<Zone> CODEC = RecordCodecBuilder.create(instance -> instance.group(
				Codec.FLOAT.fieldOf("angle").forGetter(Zone::angle),
				Codec.INT.fieldOf("width").forGetter(Zone::width)
		).apply(instance, Zone::new));

		public Zone {
		    // we only have textures for multiples of 10 in [10, 350]
			width = Math.clamp((int) Math.round((double) width / 10) * 10, 10, 350);
		}
	}
}
