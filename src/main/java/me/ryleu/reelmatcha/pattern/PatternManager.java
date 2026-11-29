package me.ryleu.reelmatcha.pattern;

import me.ryleu.reelmatcha.ReelMatcha;
import net.minecraft.core.Holder;
import net.minecraft.resources.FileToIdConverter;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.level.biome.Biome;

import java.util.Comparator;
import java.util.List;
import java.util.Map;

/** Loads {@code data/<namespace>/reel_matcha/fishing_pattern/*.json} from datapacks. */
public class PatternManager extends SimpleJsonResourceReloadListener<FishingPattern> {
	public static final PatternManager INSTANCE = new PatternManager();

	private record Entry(Identifier id, FishingPattern pattern) {
	}

	// keep track of entries
	private volatile List<Entry> patterns = List.of();

	private PatternManager() {
		super(FishingPattern.CODEC, FileToIdConverter.json("reel_matcha/fishing_pattern"));
	}

	@Override
	protected void apply(Map<Identifier, FishingPattern> loaded, ResourceManager manager, ProfilerFiller profiler) {
		patterns = loaded.entrySet().stream()
				.map(entry -> new Entry(entry.getKey(), entry.getValue()))
				// sort first by priority and then by id
				.sorted(Comparator.comparingInt((Entry entry) -> entry.pattern().priority()).reversed().thenComparing(Entry::id))
				.toList();
		ReelMatcha.LOGGER.info("Loaded {} fishing patterns", patterns.size());
	}

	public FishingPattern forBiome(Holder<Biome> biome) {
		for (Entry entry : patterns) {
			if (entry.pattern().matches(biome))
				return entry.pattern();
		}
		return FishingPattern.FALLBACK;
	}
}
