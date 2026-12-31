package com.kirisamepure.fxwsindustrialblocks.client.lighting;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import com.mojang.blaze3d.buffers.GpuBuffer;
import com.kirisamepure.fxwsindustrialblocks.IndustrialBlocks;
import com.kirisamepure.fxwsindustrialblocks.client.lighting.BlockQuads.Quad;
import com.kirisamepure.fxwsindustrialblocks.lighting.ClearBlocks;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * All surfaces around flashlights, one mesh for each section. They do not depend on where a light points, so they are
 * made once in the background and stay on the graphics card until a block there changes.
 */
final class FlashlightMeshes {
	/** Half the diagonal of a section. */
	static final double RADIUS = 13.9;
	private static final int BATCH = 32;
	/** Ticks until a section is made again, if its blocks keep changing. */
	private static final int INTERVAL = 4;
	private static final int KEEP = 600;
	/** Not shared with the lamps: whoever switches a flashlight on is waiting for it. */
	private static final ExecutorService WORKER = Executors.newSingleThreadExecutor(task -> {
		Thread thread = new Thread(task, "fxwsib flashlight");
		thread.setDaemon(true);
		thread.setPriority(Thread.MIN_PRIORITY);
		return thread;
	});

	static final class Section {
		final BlockPos middle;
		final AABB box;
		GpuBuffer buffer;
		int indices;
		private boolean changed = true;
		private long made = -INTERVAL;
		private long used;

		private Section(long key) {
			middle = SectionPos.of(key).center();
			box = AABB.encapsulatingFullBlocks(SectionPos.of(key).origin(), SectionPos.of(key).origin().offset(15, 15, 15));
		}

		private void close() {
			if (buffer != null) {
				buffer.close();
				buffer = null;
			}
		}
	}

	private record Wanted(long key, double order) {
	}

	private final Long2ObjectOpenHashMap<Section> sections = new Long2ObjectOpenHashMap<>();
	private BlockPos origin = BlockPos.ZERO;
	private CompletableFuture<Map<Long, ByteBuffer>> job;
	private List<Long> making = List.of();
	private long ticks;

	/** What positions in the meshes are relative to. */
	BlockPos origin() {
		return origin;
	}

	int count() {
		return (int) sections.values().stream().filter(section -> section.buffer != null).count();
	}

	int quads() {
		return sections.values().stream().mapToInt(section -> section.buffer == null ? 0 : section.indices / 6).sum();
	}

	boolean isBusy() {
		return job != null;
	}

	void clear() {
		if (job != null) {
			job.cancel(false);
			job = null;
		}
		sections.values().forEach(Section::close);
		sections.clear();
	}

	void blockChanged(BlockPos pos) {
		if (sections.isEmpty()) {
			return;
		}
		change(SectionPos.asLong(pos));
		for (Direction side : Direction.values()) {
			long next = SectionPos.asLong(pos.relative(side));
			if (next != SectionPos.asLong(pos)) {
				change(next);
			}
		}
	}

	private void change(long key) {
		Section section = sections.get(key);
		if (section != null) {
			section.changed = true;
		}
	}

	void chunkLoaded(ChunkPos chunk) {
		sections.forEach((key, section) -> section.changed |= Math.abs(SectionPos.x(key) - chunk.x) + Math.abs(SectionPos.z(key) - chunk.z) <= 1);
	}

	/** @param lights those that are on, near the camera */
	void tick(ClientLevel level, List<Flashlights.Light> lights) {
		ticks++;
		finish();
		if (job == null && !lights.isEmpty()) {
			start(level, lights);
		}
		if (ticks % 100 == 0) {
			for (Iterator<Section> all = sections.values().iterator(); all.hasNext();) {
				Section section = all.next();
				if (ticks - section.used > KEEP) {
					section.close();
					all.remove();
				}
			}
		}
	}

	private void start(ClientLevel level, List<Flashlights.Light> lights) {
		if (!lights.getFirst().origin().closerThan(Vec3.atLowerCornerOf(origin), 1024)) {
			clear();
			origin = BlockPos.containing(lights.getFirst().origin());
		}
		List<Wanted> wanted = new ArrayList<>();
		for (Flashlights.Light light : lights) {
			Vec3 from = light.origin();
			double reach = light.near() + RADIUS;
			SectionPos center = SectionPos.of(BlockPos.containing(from));
			int size = (int) Math.ceil(light.near() / 16);
			for (int y = Math.max(-size, level.getMinSectionY() - center.y()); y <= Math.min(size, level.getMaxSectionY() - center.y()); y++) {
				for (int x = -size; x <= size; x++) {
					for (int z = -size; z <= size; z++) {
						long key = SectionPos.asLong(center.x() + x, center.y() + y, center.z() + z);
						Section section = sections.get(key);
						Vec3 middle = section != null ? section.box.getCenter() : Vec3.atLowerCornerOf(SectionPos.of(key).center());
						double distance = middle.distanceTo(from);
						if (distance > reach) {
							continue;
						}
						if (section == null) {
							section = new Section(key);
							sections.put(key, section);
						}
						section.used = ticks;
						if (section.changed && ticks - section.made >= INTERVAL) {
							// Where the light points comes first, then what it would show after turning around.
							wanted.add(new Wanted(key, distance + (light.reaches(middle, RADIUS) ? 0 : 1000)));
						}
					}
				}
			}
		}
		if (wanted.isEmpty()) {
			return;
		}
		wanted.sort(java.util.Comparator.comparingDouble(Wanted::order));
		making = wanted.stream().map(Wanted::key).distinct().limit(BATCH).toList();
		for (long key : making) {
			Section section = sections.get(key);
			section.changed = false;
			section.made = ticks;
		}
		List<Long> keys = making;
		BlockPos from = origin;
		job = CompletableFuture.supplyAsync(() -> {
			Map<Long, ByteBuffer> made = new HashMap<>();
			for (long key : keys) {
				made.put(key, make(level, SectionPos.of(key), from));
			}
			return made;
		}, WORKER);
	}

	private void finish() {
		if (job == null || !job.isDone()) {
			return;
		}
		CompletableFuture<Map<Long, ByteBuffer>> done = job;
		job = null;
		if (done.isCompletedExceptionally()) {
			// The world changed while it was being read. That is rare, so just look again.
			IndustrialBlocks.LOGGER.debug("Surfaces for flashlights are made again", done.exceptionNow());
			making.forEach(this::change);
			return;
		}
		done.join().forEach((key, data) -> {
			Section section = sections.get((long) key);
			if (section == null) {
				return;
			}
			section.close();
			section.indices = data.remaining() / LampRenderTypes.SURFACE_FORMAT.getVertexSize() / 4 * 6;
			if (section.indices > 0) {
				section.buffer = LampMeshes.create("flashlight surfaces", data);
			}
		});
	}

	private static ByteBuffer make(ClientLevel level, SectionPos at, BlockPos origin) {
		List<Quad> quads = new ArrayList<>();
		List<Integer> sky = new ArrayList<>();
		Map<BlockPos, List<Quad>> known = new HashMap<>();
		if (level.hasChunk(at.x(), at.z())) {
			LevelChunk chunk = level.getChunk(at.x(), at.z());
			LevelChunkSection section = chunk.getSection(level.getSectionIndexFromSectionY(at.y()));
			if (!section.hasOnlyAir()) {
				for (int i = 0; i < 4096; i++) {
					BlockState state = section.getBlockState(i & 15, i >> 8, i >> 4 & 15);
					if (state.getRenderShape() == RenderShape.MODEL && !ClearBlocks.isClear(state)) {
						BlockPos pos = new BlockPos(at.minBlockX() + (i & 15), at.minBlockY() + (i >> 8), at.minBlockZ() + (i >> 4 & 15));
						add(level, pos, state, quads, sky, known);
					}
				}
			}
		}
		ByteBuffer data = ByteBuffer.allocateDirect(quads.size() * 4 * LampRenderTypes.SURFACE_FORMAT.getVertexSize()).order(ByteOrder.nativeOrder());
		for (int i = 0; i < quads.size(); i++) {
			Quad quad = quads.get(i);
			Vec3 normal = quad.normal();
			for (int j = 0; j < 4; j++) {
				Vec3 corner = quad.corners()[j];
				data.putFloat((float) (corner.x - origin.getX())).putFloat((float) (corner.y - origin.getY())).putFloat((float) (corner.z - origin.getZ()));
				data.putFloat(quad.u()[j]).putFloat(quad.v()[j]);
				data.put(LampMeshes.part(quad.red())).put(LampMeshes.part(quad.green())).put(LampMeshes.part(quad.blue())).put(LampMeshes.part(sky.get(i) / 15.0F));
				data.put((byte) Math.round(normal.x * 127)).put((byte) Math.round(normal.y * 127)).put((byte) Math.round(normal.z * 127)).put((byte) 0);
			}
		}
		return data.flip();
	}

	private static void add(ClientLevel level, BlockPos pos, BlockState state, List<Quad> quads, List<Integer> sky, Map<BlockPos, List<Quad>> known) {
		if (state.isSolidRender()) {
			boolean buried = true;
			for (Direction side : Direction.values()) {
				buried &= level.getBlockState(pos.relative(side)).isSolidRender();
			}
			if (buried) {
				return;
			}
		}
		boolean leaves = state.getBlock() instanceof LeavesBlock;
		for (Quad quad : BlockQuads.uncovered(level, pos, known)) {
			// The inside of a tree is hardly seen, but has most of its faces.
			if (!leaves || !(level.getBlockState(pos.relative(quad.side())).getBlock() instanceof LeavesBlock)) {
				quads.add(quad);
				sky.add(level.getBrightness(LightLayer.SKY, state.isSolidRender() ? pos.relative(quad.side()) : pos));
			}
		}
	}

	/** What a light shines on and the camera sees. */
	List<Section> find(Flashlights.Light light, Frustum frustum) {
		List<Section> found = new ArrayList<>();
		for (Section section : sections.values()) {
			if (section.buffer != null && light.reaches(section.box.getCenter(), RADIUS) && section.box.getCenter().closerThan(light.origin(), light.near() + RADIUS)
					&& (frustum == null || frustum.isVisible(section.box)) && Minecraft.getInstance().levelRenderer.isSectionCompiled(section.middle)) {
				found.add(section);
			}
		}
		return found;
	}
}
