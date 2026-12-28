package com.kirisamepure.fxwsindustrialblocks.client.lighting;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.kirisamepure.fxwsindustrialblocks.lighting.ClearBlocks;
import com.kirisamepure.fxwsindustrialblocks.lighting.LampBeam;
import com.kirisamepure.fxwsindustrialblocks.lighting.LampBlock;
import com.kirisamepure.fxwsindustrialblocks.lighting.LampStyle;
import com.kirisamepure.fxwsindustrialblocks.lighting.LightTracer;
import com.kirisamepure.fxwsindustrialblocks.lighting.LightTracer.Hit;
import it.unimi.dsi.fastutil.floats.FloatArrayList;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * Which colour block light has near lamps. How bright a place is, and where it is in shadow, is left to the light of
 * Minecraft: this only follows it, from the surfaces a lamp shines on around corners, and tells whose light it is.
 * Everything here runs on one thread in the background, one job after another.
 */
final class LampField {
	private static final int RAYS = 1400;
	private static final int MAX_CELLS = 24000;
	/** Steps from the lit surface to where the light of the lamp has faded away. */
	private static final int REACH = 14;
	private static final byte OPEN = 1;
	/** Not a cube: light gets past, and it is drawn as its model says. */
	private static final byte MODEL = 2;
	private static final byte CUBE = 3;
	/** Leaves: shader packs move them. */
	private static final byte OTHER = 4;
	/** Before a corner is done: how much light has another colour. After that: how much white is added. */
	private static final int GLOW = 4;
	private static final int[][] STEPS = steps();

	/** Lamps that stand together and shine the same way count as one. */
	static final class Source {
		final LampBeam beam;
		final LampStyle style;
		/** How many lamps it stands for. */
		final int count;
		private volatile Map<Long, float[]> cells = Map.of();
		/** Written before the job is done, read after. */
		volatile double[] haze;

		Source(LampBeam beam, LampStyle style, int count) {
			this.count = count;
			this.beam = beam;
			this.style = style;
		}
	}

	/** Four corners with position, factor for the colour, sky light and how much white is added. */
	record Mesh(float[] vertices, int hash) {
		static final int STRIDE = 8;

		int quads() {
			return vertices.length / STRIDE / 4;
		}
	}

	private record Part(Source source, float strength, float[] cells) {
	}

	private final ClientLevel level;
	private final boolean shaders;
	private final BlockPos origin;
	private final Map<Source, Float> strengths;
	private final Map<Long, List<Part>> parts = new HashMap<>();
	private final Long2ObjectOpenHashMap<byte[]> kinds = new Long2ObjectOpenHashMap<>();
	private final Long2ObjectOpenHashMap<float[]> colors = new Long2ObjectOpenHashMap<>();
	private final List<Source> white = new ArrayList<>();
	private final BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();

	/**
	 * @param origin what positions in the meshes are relative to
	 * @param strengths all lamps that are on
	 */
	LampField(ClientLevel level, boolean shaders, BlockPos origin, Map<Source, Float> strengths) {
		this.level = level;
		this.shaders = shaders;
		this.origin = origin;
		this.strengths = strengths;
	}

	private static int[][] steps() {
		List<int[]> steps = new ArrayList<>();
		for (BlockPos pos : BlockPos.betweenClosed(-1, -1, -1, 1, 1, 1)) {
			int length = Math.abs(pos.getX()) + Math.abs(pos.getY()) + Math.abs(pos.getZ());
			if (length == 1 || length == 2) {
				steps.add(new int[] {pos.getX(), pos.getY(), pos.getZ()});
			}
		}
		return steps.toArray(int[][]::new);
	}

	/**
	 * @param traced lamps whose surroundings have changed
	 * @param touched other sections to draw anew
	 * @return new meshes by section, null for those that have none any more
	 */
	Map<Long, Mesh> run(Collection<Source> traced, Set<Long> touched) {
		Set<Long> sections = new HashSet<>(touched);
		for (Source source : traced) {
			sections.addAll(source.cells.keySet());
			source.cells = spread(source.beam, source.style == LampStyle.WHITE);
			source.haze = LampEffects.haze(level, source.beam);
			sections.addAll(source.cells.keySet());
		}
		strengths.forEach((source, strength) -> source.cells.forEach((key, cells) ->
				parts.computeIfAbsent(key, k -> new ArrayList<>()).add(new Part(source, strength, cells))));
		Map<Long, Mesh> meshes = new HashMap<>();
		for (long section : sections) {
			meshes.put(section, mesh(section));
		}
		return meshes;
	}

	/** Sections with light of this lamp. */
	static Set<Long> sections(Source source) {
		return source.cells.keySet();
	}

	private byte kind(int x, int y, int z) {
		long key = SectionPos.asLong(x >> 4, y >> 4, z >> 4);
		byte[] section = kinds.get(key);
		if (section == null) {
			section = new byte[4096];
			kinds.put(key, section);
		}
		int index = index(x, y, z);
		if (section[index] == 0) {
			section[index] = find(cursor.set(x, y, z));
		}
		return section[index];
	}

	private byte find(BlockPos pos) {
		BlockState state = level.getBlockState(pos);
		if (state.isAir() || LampBlock.isInLight(state) || ClearBlocks.isClear(state)) {
			return OPEN;
		}
		if (state.getBlock() instanceof LeavesBlock) {
			return OTHER;
		}
		if (state.isCollisionShapeFullBlock(level, pos)) {
			return state.canOcclude() ? CUBE : MODEL;
		}
		return state.getCollisionShape(level, pos).isEmpty() ? OPEN : MODEL;
	}

	private boolean isOpen(int x, int y, int z) {
		return kind(x, y, z) <= MODEL;
	}

	private static int index(int x, int y, int z) {
		return (y & 15) << 8 | (z & 15) << 4 | x & 15;
	}

	/**
	 * From the surfaces that rays of the lamp meet along all surfaces nearby.
	 *
	 * @param white only tells where the light gets to, how strong it is there depends on the direction
	 */
	private Map<Long, float[]> spread(LampBeam beam, boolean white) {
		Map<Long, float[]> cells = new HashMap<>();
		ArrayDeque<int[]> open = new ArrayDeque<>();
		for (int i = 0; i < RAYS; i++) {
			double out = Math.sqrt((i + 0.5) / RAYS) * 0.97;
			double angle = i * 2.399963;
			Hit hit = LightTracer.trace(level, beam.origin(), beam.direction(Math.cos(angle) * out, Math.sin(angle) * out), beam.range());
			if (hit != null) {
				BlockPos pos = isOpen(hit.pos().getX(), hit.pos().getY(), hit.pos().getZ()) ? hit.pos() : hit.pos().relative(hit.side());
				// Dimmer towards the end of the range and the edge of the cone, so between two lamps the nearer one wins
				float light = white ? 1 : (float) (Math.min(1, 1.6 * (1 - hit.distance() / beam.range())) * (beam.isAllAround() ? 1 : 1 - 0.85 * out * out));
				add(cells, open, pos.getX(), pos.getY(), pos.getZ(), 0, light);
			}
		}
		int count = open.size();
		while (!open.isEmpty() && count < MAX_CELLS) {
			int[] cell = open.poll();
			if (cell[3] >= REACH) {
				continue;
			}
			float light = cells.get(SectionPos.asLong(cell[0] >> 4, cell[1] >> 4, cell[2] >> 4))[index(cell[0], cell[1], cell[2])];
			// Rays far from the lamp are several blocks apart, the gaps between them are lit too.
			float next = cell[3] < 3 ? light : light * (REACH - cell[3] - 1) / (REACH - cell[3]);
			for (int[] step : STEPS) {
				int x = cell[0] + step[0];
				int y = cell[1] + step[1];
				int z = cell[2] + step[2];
				if (reaches(cell, step) && isOpen(x, y, z) && isNearSurface(x, y, z) && add(cells, open, x, y, z, cell[3] + 1, next)) {
					count++;
				}
			}
		}
		return cells;
	}

	/** Around an edge, but not between two blocks that touch. */
	private boolean reaches(int[] cell, int[] step) {
		if (Math.abs(step[0]) + Math.abs(step[1]) + Math.abs(step[2]) == 1) {
			return true;
		}
		return step[0] != 0 && isOpen(cell[0] + step[0], cell[1], cell[2]) || step[1] != 0 && isOpen(cell[0], cell[1] + step[1], cell[2])
				|| step[2] != 0 && isOpen(cell[0], cell[1], cell[2] + step[2]);
	}

	private boolean isNearSurface(int x, int y, int z) {
		return kind(x, y, z) == MODEL || kind(x, y - 1, z) > OPEN || kind(x, y + 1, z) > OPEN || kind(x - 1, y, z) > OPEN
				|| kind(x + 1, y, z) > OPEN || kind(x, y, z - 1) > OPEN || kind(x, y, z + 1) > OPEN;
	}

	private static boolean add(Map<Long, float[]> cells, ArrayDeque<int[]> open, int x, int y, int z, int step, float light) {
		float[] section = cells.computeIfAbsent(SectionPos.asLong(x >> 4, y >> 4, z >> 4), key -> new float[4096]);
		int index = index(x, y, z);
		if (section[index] > 0 || light <= 0) {
			return false;
		}
		section[index] = light;
		open.add(new int[] {x, y, z, step});
		return true;
	}

	private Mesh mesh(long section) {
		List<Part> lamps = parts.get(section);
		findWhite(section);
		if (lamps == null) {
			return null;
		}
		FloatArrayList out = new FloatArrayList();
		int x0 = SectionPos.sectionToBlockCoord(SectionPos.x(section));
		int y0 = SectionPos.sectionToBlockCoord(SectionPos.y(section));
		int z0 = SectionPos.sectionToBlockCoord(SectionPos.z(section));
		for (int index = 0; index < 4096; index++) {
			float total = 0;
			for (Part part : lamps) {
				total += part.cells[index];
			}
			if (total == 0) {
				continue;
			}
			int x = x0 + (index & 15);
			int y = y0 + (index >> 8);
			int z = z0 + (index >> 4 & 15);
			BlockPos cell = new BlockPos(x, y, z);
			if (kind(x, y, z) == MODEL) {
				Set<List<Vec3>> drawn = new HashSet<>();
				for (BlockQuads.Quad quad : BlockQuads.of(level, cell, false)) {
					// Layers on top of each other must not be tinted twice.
					if (drawn.add(Arrays.asList(quad.corners()))) {
						add(out, quad.corners(), quad.normal());
					}
				}
			}
			for (Direction side : Direction.values()) {
				if (kind(x + side.getStepX(), y + side.getStepY(), z + side.getStepZ()) == CUBE && !isCovered(cell, side)) {
					add(out, face(cell, side), Vec3.atLowerCornerOf(side.getOpposite().getUnitVec3i()));
				}
			}
		}
		return out.isEmpty() ? null : mesh(out.toFloatArray());
	}

	/** Whether the block in the cell hides that side. Tinted all the same, it would show as a line along the edge. */
	private boolean isCovered(BlockPos cell, Direction side) {
		return kind(cell.getX(), cell.getY(), cell.getZ()) == MODEL && Block.isFaceFull(level.getBlockState(cell).getCollisionShape(level, cell), side);
	}

	private static Mesh mesh(float[] vertices) {
		return new Mesh(vertices, Arrays.hashCode(vertices));
	}

	/** The side of a block that is seen from the cell next to it. */
	private static Vec3[] face(BlockPos cell, Direction side) {
		int axis = side.getAxis().ordinal();
		double[] at = {cell.getX(), cell.getY(), cell.getZ()};
		if (side.getAxisDirection() == Direction.AxisDirection.POSITIVE) {
			at[axis]++;
		}
		Vec3[] corners = new Vec3[4];
		for (int i = 0; i < 4; i++) {
			double[] corner = at.clone();
			corner[(axis + 1) % 3] += i == 1 || i == 2 ? 1 : 0;
			corner[(axis + 2) % 3] += i >= 2 ? 1 : 0;
			corners[i] = new Vec3(corner[0], corner[1], corner[2]);
		}
		return corners;
	}

	private void add(FloatArrayList out, Vec3[] corners, Vec3 normal) {
		if (corners[2].subtract(corners[0]).cross(corners[3].subtract(corners[1])).dot(normal) < 0) {
			// Only drawn when seen from the front
			corners = new Vec3[] {corners[3], corners[2], corners[1], corners[0]};
		}
		float[] quad = new float[4 * Mesh.STRIDE];
		boolean seen = false;
		for (int i = 0; i < 4; i++) {
			float[] color = smooth(corners[i].x + normal.x * 0.5 - 0.5, corners[i].y + normal.y * 0.5 - 0.5, corners[i].z + normal.z * 0.5 - 0.5);
			addWhite(color, corners[i], normal);
			int at = i * Mesh.STRIDE;
			quad[at] = (float) (corners[i].x - origin.getX());
			quad[at + 1] = (float) (corners[i].y - origin.getY());
			quad[at + 2] = (float) (corners[i].z - origin.getZ());
			for (int j = 0; j < 3; j++) {
				seen |= Math.abs(color[j]) > 0.01F;
				quad[at + 3 + j] = 1 + color[j];
			}
			quad[at + 6] = color[3];
			quad[at + 7] = color[GLOW];
		}
		if (seen) {
			out.addElements(out.size(), quad);
		}
	}

	/** White lamps with light in this section or next to it. What is known about cells depends on them. */
	private void findWhite(long section) {
		colors.clear();
		white.clear();
		for (int i = 0; i < 27; i++) {
			for (Part part : parts.getOrDefault(SectionPos.offset(section, i % 3 - 1, i / 3 % 3 - 1, i / 9 - 1), List.of())) {
				if (part.source.style == LampStyle.WHITE && !white.contains(part.source)) {
					white.add(part.source);
				}
			}
		}
	}

	/** White light is bright: it falls on a surface like that of a real floodlight, and lamps that stand together add up. */
	private void addWhite(float[] color, Vec3 at, Vec3 normal) {
		float one = 0;
		float all = 0;
		for (int i = 0; i < white.size(); i++) {
			if (color[5 + i] > 0) {
				float light = color[5 + i] * (float) white.get(i).beam.brightness(at, normal);
				one += light;
				all += light * white.get(i).count;
			}
		}
		float share = one == 0 ? 0 : one / (one + color[GLOW]);
		float amount = (float) (1 - Math.exp(-2.2 * all)) * share;
		float[] tint = shaders ? LampStyle.WHITE.shaderTint : LampStyle.WHITE.tint;
		for (int j = 0; j < 3; j++) {
			color[j] = color[j] * (1 - share) + amount * (tint[j] - 1);
		}
		color[GLOW] = amount;
	}

	/** The mean of the cells around a point, without those inside blocks: like the smooth lighting of Minecraft. */
	private float[] smooth(double x, double y, double z) {
		int x0 = Mth.floor(x + 1.0E-3);
		int y0 = Mth.floor(y + 1.0E-3);
		int z0 = Mth.floor(z + 1.0E-3);
		float[] sum = new float[5 + white.size()];
		float weights = 0;
		for (int i = 0; i < 8; i++) {
			int dx = i & 1;
			int dy = i >> 1 & 1;
			int dz = i >> 2;
			float weight = (float) (Math.abs(1 - dx - (x - x0)) * Math.abs(1 - dy - (y - y0)) * Math.abs(1 - dz - (z - z0)));
			if (weight > 0.01F && isOpen(x0 + dx, y0 + dy, z0 + dz)) {
				float[] color = color(x0 + dx, y0 + dy, z0 + dz);
				for (int j = 0; j < sum.length; j++) {
					sum[j] += weight * color[j];
				}
				weights += weight;
			}
		}
		for (int j = 0; j < sum.length && weights > 0; j++) {
			sum[j] /= weights;
		}
		return sum;
	}

	/**
	 * How much the colour in a cell differs from plain block light, without that of white lamps. Then its sky light, the
	 * amount of coloured light, and how much of the light of each white lamp gets there.
	 */
	private float[] color(int x, int y, int z) {
		long key = BlockPos.asLong(x, y, z);
		float[] known = colors.get(key);
		if (known != null) {
			return known;
		}
		float[] color = new float[5 + white.size()];
		colors.put(key, color);
		cursor.set(x, y, z);
		color[3] = level.getBrightness(LightLayer.SKY, cursor) / 15.0F;
		List<Part> lamps = parts.get(SectionPos.asLong(x >> 4, y >> 4, z >> 4));
		int light = lamps == null ? 0 : level.getBrightness(LightLayer.BLOCK, cursor);
		if (light == 0) {
			return color;
		}
		float total = 0;
		for (Part part : lamps) {
			float amount = part.cells[index(x, y, z)] * part.strength;
			int number = white.indexOf(part.source);
			if (number >= 0) {
				color[5 + number] = amount * Math.min(1, light / 8.0F);
				continue;
			}
			total += amount;
			float[] tint = shaders ? part.source.style.shaderTint : part.source.style.tint;
			for (int j = 0; j < 3; j++) {
				// Dim block light is brown, so cold light needs more help there.
				float factor = tint[j] > 1 && !shaders ? (float) Math.pow(tint[j], 2.2 - 1.2 * light / 15) : tint[j];
				color[j] += amount * (Math.min(factor, 2) - 1);
			}
		}
		float share = total == 0 ? 0 : (float) (1 - Math.exp(-3 * total)) / total * Math.min(1, light / 8.0F);
		for (int j = 0; j < 3; j++) {
			color[j] *= share;
		}
		color[GLOW] = total;
		return color;
	}
}
