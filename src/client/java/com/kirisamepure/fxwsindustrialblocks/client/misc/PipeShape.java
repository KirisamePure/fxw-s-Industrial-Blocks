package com.kirisamepure.fxwsindustrialblocks.client.misc;

import com.kirisamepure.fxwsindustrialblocks.misc.PipeBlock;
import com.kirisamepure.fxwsindustrialblocks.misc.PipeSize;
import net.fabricmc.fabric.api.renderer.v1.mesh.MutableQuadView;
import net.fabricmc.fabric.api.renderer.v1.mesh.QuadEmitter;
import net.fabricmc.fabric.api.util.TriState;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;

/** Builds a pipe out of round parts, in sixteenths of a block from the middle of the block. */
final class PipeShape {
	private static final int WHITE = 0xFFFFFF;
	private static final int DARK = 0x2A2A2A;
	private static final int SCREW = 0x8A6848;
	/** Parts that cross are not equally thick, so that no two surfaces are at the same place. */
	private static final float THINNER = 0.04F;
	private static final int BEND_PARTS = 5;

	private final QuadEmitter emitter;
	private final PipeSize size;
	private final float radius;
	private final int sides;
	/** Whether to darken the sides like Minecraft does, but smoothly around the pipe. Shader packs do that on their own. */
	private final boolean shaded;
	private TextureAtlasSprite sprite;
	private Direction cull;
	/** Where the parts are built, from the middle of the block. */
	private final Vector3f shift = new Vector3f();

	PipeShape(QuadEmitter emitter, PipeSize size, boolean shaded) {
		this.emitter = emitter;
		this.size = size;
		this.radius = (float) size.radius();
		this.sides = size == PipeSize.SMALL ? 8 : 12;
		this.shaded = shaded;
	}

	/**
	 * @param joined the arms that go on in the next block, the others are open
	 * @param clamp whether there is a clamp
	 * @param mounts sides where the clamp is held by a block
	 * @param links sides where it is joined to another clamp
	 */
	void build(TextureAtlasSprite pipe, TextureAtlasSprite metal, TextureAtlasSprite light, int arms, int joined, @Nullable Direction valve, boolean clamp, int mounts, int links) {
		if (arms == 0) {
			return;
		}
		sprite = pipe;
		int count = Integer.bitCount(arms);
		Direction.Axis axis = PipeBlock.straight(arms);
		Direction first = Direction.values()[Integer.numberOfTrailingZeros(arms)];
		if (axis != null) {
			tube(axis.getPositive(), -8, 8, radius);
		} else if (count == 1) {
			// Only with a valve at the other end
			tube(first, -radius - 0.4F, 8, radius);
			disc(first.getOpposite(), radius + 0.4F, radius, WHITE);
		} else {
			Direction second = Direction.values()[31 - Integer.numberOfLeadingZeros(arms)];
			if (count == 2) {
				bend(first, second);
				if (valve != null && valve.getAxis() != first.getAxis() && valve.getAxis() != second.getAxis()) {
					// Onto the pipe, which cuts the corner
					shift.set(first.step().add(second.step())).mul(wide() * (1 - Mth.SQRT_OF_TWO / 2));
				}
			} else {
				crossing(arms);
			}
		}
		if (axis == null && count > 1 || axis != null && valve != null) {
			for (Direction side : Direction.values()) {
				if ((arms & PipeBlock.bit(side)) != 0) {
					ring(side, size == PipeSize.SMALL ? 6.5F : 6, 8, radius, radius + 0.6F);
				}
			}
		}
		for (Direction side : Direction.values()) {
			if ((arms & ~joined & PipeBlock.bit(side)) != 0) {
				opening(side);
			}
		}
		if (valve != null) {
			valve(valve);
			shift.zero();
		}
		if (clamp && axis != null) {
			clamp(axis, metal, light, mounts, links);
		}
	}

	private void crossing(int arms) {
		int crossed = 0;
		boolean through = false;
		for (Direction.Axis axis : Direction.Axis.VALUES) {
			int ahead = arms & PipeBlock.bit(axis.getPositive());
			int back = arms & PipeBlock.bit(axis.getNegative());
			if (ahead != 0 || back != 0) {
				tube(axis.getPositive(), back != 0 ? -8 : 0, ahead != 0 ? 8 : 0, radius - THINNER * crossed++);
				through |= ahead != 0 && back != 0;
			}
		}
		if (!through) {
			ball();
		}
	}

	/** Fills the outside of a corner with three arms. */
	private void ball() {
		int rings = sides / 2;
		for (int i = 0; i < rings; i++) {
			for (int j = 0; j < sides; j++) {
				Vector3f[] normals = {onBall(i, j, rings), onBall(i + 1, j, rings), onBall(i + 1, j + 1, rings), onBall(i, j + 1, rings)};
				Vector3f[] corners = new Vector3f[4];
				for (int k = 0; k < 4; k++) {
					corners[k] = new Vector3f(normals[k]).mul(radius);
				}
				quad(corners, normals, new float[] {j, j, j + 1, j + 1}, new float[] {i, i + 1, i + 1, i}, WHITE);
			}
		}
	}

	private Vector3f onBall(int i, int j, int rings) {
		double down = Math.PI * i / rings;
		double around = 2 * Math.PI * (j + 0.5) / sides;
		return new Vector3f((float) (Math.sin(down) * Math.cos(around)), (float) Math.cos(down), (float) (Math.sin(down) * Math.sin(around)));
	}

	/** The radius of a bend. */
	private float wide() {
		return switch (size) {
			case SMALL -> 4;
			case MEDIUM -> 5;
			case LARGE -> 6;
		};
	}

	/** A quarter of a circle between two arms. */
	private void bend(Direction from, Direction to) {
		float wide = wide();
		tube(from, wide, 8, radius);
		tube(to, wide, 8, radius);
		Vector3f a = from.step();
		Vector3f b = to.step();
		Vector3f across = new Vector3f(a).cross(b);
		for (int i = 0; i < BEND_PARTS; i++) {
			for (int j = 0; j < sides; j++) {
				Vector3f[] corners = new Vector3f[4];
				Vector3f[] normals = new Vector3f[4];
				for (int k = 0; k < 4; k++) {
					double turn = Math.PI / 2 * (i + (k == 1 || k == 2 ? 1 : 0)) / BEND_PARTS;
					double around = angle(j + (k >= 2 ? 1 : 0));
					// From the pipe towards the middle of the circle
					Vector3f inwards = new Vector3f(b).mul((float) Math.cos(turn)).add(new Vector3f(a).mul((float) Math.sin(turn)));
					normals[k] = new Vector3f(inwards).mul((float) Math.cos(around)).add(new Vector3f(across).mul((float) Math.sin(around)));
					corners[k] = new Vector3f(a).add(b).mul(wide).sub(inwards.mul(wide)).add(new Vector3f(normals[k]).mul(radius));
				}
				float v = 3 + 10.0F * i / BEND_PARTS;
				float next = 3 + 10.0F * (i + 1) / BEND_PARTS;
				quad(corners, normals, around(j), new float[] {v, next, next, v}, WHITE);
			}
		}
	}

	/** The end of a pipe that is not joined to anything. */
	private void opening(Direction side) {
		cull = side;
		float inside = radius * 0.8F;
		washer(side, 8, inside, radius);
		inner(side, 7, 8, inside);
		disc(side, 7, inside, DARK);
		cull = null;
	}

	/** A short branch with a cap that can be screwed off. */
	private void valve(Direction side) {
		float start = (float) size.capStart();
		float end = (float) size.capEnd();
		float wide = (float) size.capRadius();
		tube(side, 0, start, wide - 0.5F);
		ring(side, start, end, wide - 0.6F, wide);
		disc(side, end, wide, WHITE);
		disc(side, end + 0.05F, wide * 0.6F, 0xB4B4B4);
		// To grip it
		Vector3f along = side.step();
		for (int i = 0; i < 8; i++) {
			double around = Math.PI / 4 * i;
			Vector3f out = out(side, around);
			Vector3f across = new Vector3f(along).cross(out);
			box(along, out, across, start + 0.2F, end + 0.09F, wide - 0.5F, wide + 0.45F, wide * 0.17F, WHITE);
		}
	}

	private void clamp(Direction.Axis axis, TextureAtlasSprite metal, TextureAtlasSprite light, int mounts, int links) {
		sprite = metal;
		Direction ahead = axis.getPositive();
		float wide = (float) size.clampRadius();
		ring(ahead, -1, 1, radius, wide);
		Vector3f along = ahead.step();
		for (Direction side : Direction.values()) {
			boolean mount = (mounts & PipeBlock.bit(side)) != 0;
			if (side.getAxis() == axis || !mount && (links & PipeBlock.bit(side)) == 0) {
				continue;
			}
			Vector3f out = side.step();
			Vector3f across = new Vector3f(along).cross(out);
			float half = 0.8F + radius * 0.25F;
			box(along, out, across, -0.8F, 0.8F, radius, 8, half, WHITE);
			if (mount) {
				box(along, out, across, -1.2F, 1.2F, 7.4F, 8, half + 1.6F, WHITE);
				sprite = light;
				for (int i = -1; i <= 1; i += 2) {
					Vector3f middle = new Vector3f(across).mul(i * (half + 0.8F));
					box(middle, along, out, across, -0.4F, 0.4F, 7.1F, 7.4F, 0.4F, SCREW);
				}
				sprite = metal;
			}
		}
	}

	private double angle(int side) {
		return 2 * Math.PI * (side + 0.5) / sides;
	}

	private float[] around(int side) {
		float u = 16.0F * side / sides;
		float next = 16.0F * (side + 1) / sides;
		return new float[] {u, u, next, next};
	}

	/** Away from the line to that side. */
	private static Vector3f out(Direction side, double around) {
		Vector3f along = side.step();
		Vector3f first = side.getAxis().isVertical() ? new Vector3f(1, 0, 0) : new Vector3f(0, 1, 0);
		Vector3f second = along.cross(first);
		return new Vector3f(first).mul((float) Math.cos(around)).add(second.mul((float) Math.sin(around)));
	}

	private void tube(Direction side, float from, float to, float radius) {
		tube(side, from, to, radius, 1);
	}

	/** The wall of a pipe as seen from inside. */
	private void inner(Direction side, float from, float to, float radius) {
		tube(side, from, to, radius, -1);
	}

	private void tube(Direction side, float from, float to, float radius, int facing) {
		Vector3f along = side.step();
		for (int i = 0; i < sides; i++) {
			Vector3f a = out(side, angle(i));
			Vector3f b = out(side, angle(i + 1));
			Vector3f[] corners = {point(along, from, a, radius), point(along, to, a, radius), point(along, to, b, radius), point(along, from, b, radius)};
			Vector3f[] normals = {new Vector3f(a).mul(facing), new Vector3f(a).mul(facing), new Vector3f(b).mul(facing), new Vector3f(b).mul(facing)};
			quad(corners, normals, around(i), new float[] {8 + from, 8 + to, 8 + to, 8 + from}, WHITE);
		}
	}

	/** A thicker piece around the pipe. */
	private void ring(Direction side, float from, float to, float inside, float wide) {
		tube(side, from, to, wide);
		washer(side, to, inside, wide);
		washer(side.getOpposite(), -from, inside, wide);
	}

	/** Flat, with a hole, seen from that side. */
	private void washer(Direction side, float at, float inside, float outside) {
		Vector3f along = side.step();
		Vector3f[] normals = {along, along, along, along};
		for (int i = 0; i < sides; i++) {
			Vector3f a = out(side, angle(i));
			Vector3f b = out(side, angle(i + 1));
			quad(new Vector3f[] {point(along, at, a, inside), point(along, at, a, outside), point(along, at, b, outside), point(along, at, b, inside)}, normals,
					around(i), new float[] {1, 3, 3, 1}, WHITE);
		}
	}

	private void disc(Direction side, float at, float radius, int color) {
		Vector3f along = side.step();
		Vector3f[] normals = {along, along, along, along};
		for (int i = 1; i < sides - 1; i += 2) {
			Vector3f[] corners = new Vector3f[4];
			float[] u = new float[4];
			float[] v = new float[4];
			for (int j = 0; j < 4; j++) {
				double around = angle(j == 0 ? 0 : i + j - 1);
				corners[j] = point(along, at, out(side, around), radius);
				u[j] = 8 + radius * (float) Math.cos(around);
				v[j] = 8 + radius * (float) Math.sin(around);
			}
			quad(corners, normals, u, v, color);
		}
	}

	private static Vector3f point(Vector3f along, float at, Vector3f out, float far) {
		return new Vector3f(along).mul(at).add(new Vector3f(out).mul(far));
	}

	private void box(Vector3f along, Vector3f out, Vector3f across, float from, float to, float near, float far, float half, int color) {
		box(new Vector3f(), along, out, across, from, to, near, far, half, color);
	}

	/** Reaches from one distance to another in two directions, and equally far to both sides in the third. */
	private void box(Vector3f middle, Vector3f along, Vector3f out, Vector3f across, float from, float to, float near, float far, float half, int color) {
		Vector3f[] axes = {along, out, across};
		float[][] ends = {{from, to}, {near, far}, {-half, half}};
		for (int i = 0; i < 3; i++) {
			int j = (i + 1) % 3;
			int k = (i + 2) % 3;
			for (int end = 0; end < 2; end++) {
				Vector3f normal = new Vector3f(axes[i]).mul(end * 2 - 1);
				Vector3f[] corners = new Vector3f[4];
				float[] u = new float[4];
				float[] v = new float[4];
				for (int c = 0; c < 4; c++) {
					float a = ends[j][c == 1 || c == 2 ? 1 : 0];
					float b = ends[k][c / 2];
					corners[c] = new Vector3f(middle).add(new Vector3f(axes[i]).mul(ends[i][end])).add(new Vector3f(axes[j]).mul(a)).add(new Vector3f(axes[k]).mul(b));
					u[c] = 8 + a;
					v[c] = 8 + b;
				}
				quad(corners, new Vector3f[] {normal, normal, normal, normal}, u, v, color);
			}
		}
	}

	/** The corners in either order: they are turned to where the normals point. */
	private void quad(Vector3f[] corners, Vector3f[] normals, float[] u, float[] v, int color) {
		Vector3f facing = new Vector3f(corners[2]).sub(corners[0]).cross(new Vector3f(corners[3]).sub(corners[1]));
		boolean turned = facing.dot(new Vector3f(normals[0]).add(normals[2])) < 0;
		for (int i = 0; i < 4; i++) {
			int from = turned ? 3 - i : i;
			Vector3f corner = corners[from];
			Vector3f normal = normals[from];
			emitter.pos(i, (corner.x + shift.x) / 16 + 0.5F, (corner.y + shift.y) / 16 + 0.5F, (corner.z + shift.z) / 16 + 0.5F).normal(i, normal.x, normal.y, normal.z)
					.uv(i, Math.clamp(u[from], 0, 16) / 16, Math.clamp(v[from], 0, 16) / 16).color(i, 0xFF000000 | scale(color, shaded ? shade(normal) : 1));
		}
		emitter.spriteBake(sprite, MutableQuadView.BAKE_NORMALIZED);
		emitter.cullFace(cull);
		emitter.ambientOcclusion(TriState.TRUE).diffuseShade(!shaded);
		emitter.emit();
	}

	/** As dark as Minecraft draws the sides of blocks, for all directions in between. */
	private static float shade(Vector3f normal) {
		return normal.x * normal.x * 0.6F + normal.z * normal.z * 0.8F + normal.y * normal.y * (normal.y > 0 ? 1 : 0.5F);
	}

	private static int scale(int color, float by) {
		return Math.round((color >> 16 & 255) * by) << 16 | Math.round((color >> 8 & 255) * by) << 8 | Math.round((color & 255) * by);
	}
}
