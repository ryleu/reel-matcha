package me.ryleu.reelmatcha.spot;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import me.ryleu.reelmatcha.ReelMatcha;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/**
 * rer-dimension record of how many fish each chunk has left.
 * <p>
 * roll to replenish when a player goes fishing again.
 */
public class FishingSpots extends SavedData {
	private record Saved(long chunk, int stock, long checked, boolean rich) {
		static final Codec<Saved> CODEC = RecordCodecBuilder.create(instance -> instance.group(
				Codec.LONG.fieldOf("chunk").forGetter(Saved::chunk),
				Codec.INT.fieldOf("stock").forGetter(Saved::stock),
				Codec.LONG.fieldOf("checked").forGetter(Saved::checked),
				Codec.BOOL.fieldOf("rich").forGetter(Saved::rich)
		).apply(instance, Saved::new));
	}

	private static final Codec<FishingSpots> CODEC = Saved.CODEC.listOf()
			.fieldOf("chunks").codec()
			.xmap(FishingSpots::new, FishingSpots::save);

	// don't need a data fixer
	public static final SavedDataType<FishingSpots> TYPE = new SavedDataType<>(ReelMatcha.id("fishing_stock"), FishingSpots::new, CODEC, null);

	private static final class Spot {
		int stock;
		/** last time a player fished (last time we checked to replenish) */
		long checked;
		/** whether the biome is rich. */
		boolean rich;
	}

	private final Long2ObjectMap<Spot> spots = new Long2ObjectOpenHashMap<>();

	public FishingSpots() {
	}

	private FishingSpots(List<Saved> saved) {
		for (Saved entry : saved) {
			Spot spot = new Spot();
			spot.stock = entry.stock();
			spot.checked = entry.checked();
			spot.rich = entry.rich();
			spots.put(entry.chunk(), spot);
		}
	}

	private List<Saved> save() {
		List<Saved> saved = new ArrayList<>(spots.size());
		for (Long2ObjectMap.Entry<Spot> entry : spots.long2ObjectEntrySet()) {
			Spot spot = entry.getValue();
			saved.add(new Saved(entry.getLongKey(), spot.stock, spot.checked, spot.rich));
		}
		return saved;
	}

	public static FishingSpots get(ServerLevel level) {
		return level.getDataStorage().computeIfAbsent(TYPE);
	}

	/** max fish capacity of chunks within radius of bobber */
	public static int capacity(ServerLevel level, BlockPos pos) {
		SpotSettings settings = SpotSettings.get();
		int total = 0;
		for (ChunkPos chunk : area(pos, settings))
			total += settings.capacity(isRich(level, chunk, settings));
		return total;
	}

	/** current fish within radius of bobber */
	public int stock(ServerLevel level, BlockPos pos) {
		SpotSettings settings = SpotSettings.get();
		int total = 0;
		for (ChunkPos chunk : area(pos, settings)) {
			Spot spot = refresh(level, chunk.pack(), settings);
			total += spot != null ? spot.stock : settings.capacity(isRich(level, chunk, settings));
		}
		return total;
	}

	/** whether the area is out of fish */
	public boolean isDepleted(ServerLevel level, BlockPos pos) {
		SpotSettings settings = SpotSettings.get();
		for (ChunkPos chunk : area(pos, settings)) {
			Spot spot = refresh(level, chunk.pack(), settings);
			// if we aren't tracking a chunk, consider it full
			if (spot != null ? spot.stock > 0 : settings.stock() > 0 || settings.capacity(isRich(level, chunk, settings)) > 0)
				return false;
		}
		return true;
	}

	/**
	 * take one fish from current chunk first then randomly from chunks in radius
	 *
	 * @return the fish left within reach afterwards
	 */
	public int takeOne(ServerLevel level, BlockPos pos) {
		SpotSettings settings = SpotSettings.get();
		List<ChunkPos> area = area(pos, settings);
		Collections.shuffle(area.subList(1, area.size()), new Random(level.getRandom().nextLong()));
		for (ChunkPos chunk : area) {
			long key = chunk.pack();
			Spot spot = refresh(level, key, settings);
			if (spot == null) {
				boolean rich = isRich(level, chunk, settings);
				if (settings.capacity(rich) <= 0)
					continue;
				spot = new Spot();
				spot.stock = settings.capacity(rich);
				spot.checked = period(level, settings);
				spot.rich = rich;
				spots.put(key, spot);
			}
			if (spot.stock > 0) {
				spot.stock--;
				setDirty();
				break;
			}
		}
		return stock(level, pos);
	}

	/** list of chunks in radius, starting with current chunk */
	private static List<ChunkPos> area(BlockPos pos, SpotSettings settings) {
		ChunkPos centre = ChunkPos.containing(pos);
		int radius = settings.radius();
		List<ChunkPos> area = new ArrayList<>((2 * radius + 1) * (2 * radius + 1));
		area.add(centre);
		for (int dx = -radius; dx <= radius; dx++) {
			for (int dz = -radius; dz <= radius; dz++) {
				if (dx != 0 || dz != 0)
					area.add(new ChunkPos(centre.x() + dx, centre.z() + dz));
			}
		}
		return area;
	}

	/** determine richness based on sea level */
	private static boolean isRich(ServerLevel level, ChunkPos chunk, SpotSettings settings) {
		BlockPos middle = new BlockPos(chunk.getMiddleBlockX(), level.getSeaLevel(), chunk.getMiddleBlockZ());
		return level.getBiome(middle).is(settings.richBiomeTag());
	}

	private static long period(ServerLevel level, SpotSettings settings) {
		return Math.floorDiv(level.getOverworldClockTime(), (long) settings.replenishInterval());
	}

	/** replenishes a spot based on the time it's been left alone. returns null if it ends up full */
	private Spot refresh(ServerLevel level, long chunk, SpotSettings settings) {
		Spot spot = spots.get(chunk);
		if (spot == null)
			return null;
		int capacity = settings.capacity(spot.rich);
		long period = period(level, settings);
		if (period != spot.checked) {
			// don't try rolls if someone reverses time with /time
			long owed = period - spot.checked;
			float chance = settings.replenishChance(spot.rich);
			if (owed >= settings.rollsUntilCertain(chance, capacity - spot.stock)) {
				// pretty sure that it'll restock if we were to roll
				spot.stock = capacity;
			} else {
				for (long roll = period - owed + 1; roll <= period && spot.stock < capacity; roll++) {
					if (roll(level.getSeed(), chunk, roll) < chance)
						spot.stock++;
				}
			}
			spot.checked = period;
			setDirty();
		}
		if (spot.stock >= capacity) {
			spots.remove(chunk);
			setDirty();
			return null;
		}
		return spot;
	}

	/** number between [0, 1) from the world, the chunk, and the replenish interval. */
	private static float roll(long seed, long chunk, long period) {
		long mixed = seed ^ chunk * 0x9E3779B97F4A7C15L ^ period * 0xC2B2AE3D27D4EB4FL;
		mixed = (mixed ^ mixed >>> 30) * 0xBF58476D1CE4E5B9L;
		mixed = (mixed ^ mixed >>> 27) * 0x94D049BB133111EBL;
		mixed ^= mixed >>> 31;
		return (mixed >>> 40) / (float) (1 << 24);
	}
}
