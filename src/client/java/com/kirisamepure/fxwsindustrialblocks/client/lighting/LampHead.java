package com.kirisamepure.fxwsindustrialblocks.client.lighting;

import java.util.ArrayList;
import java.util.List;

import com.kirisamepure.fxwsindustrialblocks.IndustrialBlocks;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.resources.model.Material;
import org.joml.Vector3f;

/**
 * Round heads of lamps, which JSON models cannot do. Lengths are in pixels, the joint is at 0 and the lamp shines
 * towards positive z.
 */
final class LampHead {
	/** Left half: metal. Right half: from top to bottom reflector, yellow lens, white lens. */
	@SuppressWarnings("deprecation")
	static final Material TEXTURE = new Material(TextureAtlas.LOCATION_BLOCKS, IndustrialBlocks.id("block/lighting/sodium_lamp"));

	/** Seen from the front only. */
	record Quad(Vector3f[] corners, Vector3f[] normals, float[] us, float[] vs, boolean glowing) {
	}

	private static final int SIDES = 12;

	private final List<Quad> quads = new ArrayList<>();
	private final Vector3f[] corners = new Vector3f[4];
	private final Vector3f[] normals = new Vector3f[4];
	private final float[] us = new float[4];
	private final float[] vs = new float[4];
	private int count;
	private boolean glowing;

	private LampHead() {
	}

	static List<Quad> sodium(boolean yellow) {
		LampHead head = new LampHead();
		head.sodiumLamp(yellow);
		return head.quads;
	}

	static List<Quad> searchlight(boolean yellow, boolean on) {
		LampHead head = new LampHead();
		head.drum(yellow, on);
		return head.quads;
	}

	/** What holds the searchlight. It turns with the head, but does not tilt. */
	static List<Quad> yoke() {
		LampHead head = new LampHead();
		head.box(-5.8F, -7, -1.2F, 5.8F, -6, 1.2F);
		head.box(-5.8F, -6, -1.2F, -5, 1.2F, 1.2F);
		head.box(5, -6, -1.2F, 5.8F, 1.2F, 1.2F);
		return head.quads;
	}

	private void sodiumLamp(boolean yellow) {
		// Ballast housing with cooling fins
		box(-2.5F, -2.5F, -3, 2.5F, 2.5F, 1);
		for (float z = -2.5F; z < 1; z += 1.25F) {
			box(-3, -3, z, 3, 3, z + 0.5F);
		}
		// Cone, rim and the reflector inside
		cone(2.2F, 1, 5.6F, 7, 0, 0, 0.5F, 0.5F, true);
		cone(6.1F, 7, 6.1F, 8, 0, 0.5F, 0.5F, 0.75F, true);
		cone(5.6F, 7, 6.1F, 7, 0, 0.5F, 0.5F, 0.75F, true);
		cone(5.6F, 8, 6.1F, 8, 0, 0.5F, 0.5F, 0.75F, false);
		cone(3.6F, 4.5F, 5.6F, 8, 0.5F, 0, 1, 0.25F, false);
		// Lens
		glowing = true;
		disc(4.6F, 6, yellow ? 0.25F : 0.625F, 0.375F);
	}

	private void drum(boolean yellow, boolean on) {
		cone(2.6F, -5, 4.6F, -3.5F, 0, 0, 0.5F, 0.5F, true);
		cone(4.6F, -3.5F, 4.6F, 3, 0, 0, 0.5F, 0.5F, true);
		cone(4.6F, 3, 5, 3, 0, 0.5F, 0.5F, 0.75F, true);
		cone(5, 3, 5, 4, 0, 0.5F, 0.5F, 0.75F, true);
		cone(4.4F, 4, 5, 4, 0, 0.5F, 0.5F, 0.75F, false);
		cone(4.4F, 3.6F, 4.4F, 4, 0.5F, 0, 1, 0.25F, false);
		box(-2, -2, -5.6F, 2, 2, -5);
		// Cooling fins on top
		for (float z = -2.5F; z < 2.5F; z += 1.6F) {
			box(-1.5F, 4, z, 1.5F, 5.2F, z + 0.6F);
		}
		glowing = on;
		disc(4.4F, 3.6F, !on ? 0.05F : yellow ? 0.25F : 0.625F, on ? 0.375F : 0.15F);
	}

	/** Every fourth vertex completes a quad. */
	private void vertex(float x, float y, float z, float u, float v, float nx, float ny, float nz) {
		corners[count] = new Vector3f(x, y, z);
		normals[count] = new Vector3f(nx, ny, nz).normalize();
		us[count] = u;
		vs[count] = v;
		if (++count < 4) {
			return;
		}
		count = 0;
		// Chunks only show the front of a quad
		Vector3f front = corners[2].sub(corners[0], new Vector3f()).cross(corners[3].sub(corners[1], new Vector3f()));
		boolean turned = front.dot(normals[0]) < 0;
		Vector3f[] at = new Vector3f[4];
		Vector3f[] to = new Vector3f[4];
		float[] turnedU = new float[4];
		float[] turnedV = new float[4];
		for (int i = 0; i < 4; i++) {
			int from = turned ? 3 - i : i;
			at[i] = corners[from];
			to[i] = normals[from];
			turnedU[i] = us[from];
			turnedV[i] = vs[from];
		}
		quads.add(new Quad(at, to, turnedU, turnedV, glowing));
	}

	private static float sin(int side) {
		return (float) Math.sin(Math.PI * 2 * side / SIDES);
	}

	private static float cos(int side) {
		return (float) Math.cos(Math.PI * 2 * side / SIDES);
	}

	/** Side of a cone between two circles, seen from outside or from inside. */
	private void cone(float r0, float z0, float r1, float z1, float u0, float v0, float u1, float v1, boolean outside) {
		float length = (float) Math.hypot(r1 - r0, z1 - z0);
		float out = (z1 - z0) / length * (outside ? 1 : -1);
		float along = -(r1 - r0) / length * (outside ? 1 : -1);
		for (int i = 0; i < SIDES; i++) {
			float left = u0 + (u1 - u0) * i / SIDES;
			float right = u0 + (u1 - u0) * (i + 1) / SIDES;
			vertex(cos(i) * r0, sin(i) * r0, z0, left, v0, cos(i) * out, sin(i) * out, along);
			vertex(cos(i + 1) * r0, sin(i + 1) * r0, z0, right, v0, cos(i + 1) * out, sin(i + 1) * out, along);
			vertex(cos(i + 1) * r1, sin(i + 1) * r1, z1, right, v1, cos(i + 1) * out, sin(i + 1) * out, along);
			vertex(cos(i) * r1, sin(i) * r1, z1, left, v1, cos(i) * out, sin(i) * out, along);
		}
	}

	private void disc(float radius, float z, float v, float size) {
		for (int i = 0; i < SIDES; i += 2) {
			discVertex(0, 0, z, v, size);
			for (int side = i; side <= i + 2; side++) {
				discVertex(cos(side) * radius, sin(side) * radius, z, v, size, radius);
			}
		}
	}

	private void discVertex(float x, float y, float z, float v, float size) {
		discVertex(x, y, z, v, size, 1);
	}

	private void discVertex(float x, float y, float z, float v, float size, float radius) {
		vertex(x, y, z, 0.75F + x / radius * 0.24F, v + size * (0.5F + y / radius * 0.48F), 0, 0, 1);
	}

	private void box(float x0, float y0, float z0, float x1, float y1, float z1) {
		face(x0, y0, z0, x0, y1, z0, x1, y1, z0, x1, y0, z0, 0, 0, -1);
		face(x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1, 0, 0, 1);
		face(x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1, 0, -1, 0);
		face(x0, y1, z0, x0, y1, z1, x1, y1, z1, x1, y1, z0, 0, 1, 0);
		face(x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0, -1, 0, 0);
		face(x1, y0, z0, x1, y1, z0, x1, y1, z1, x1, y0, z1, 1, 0, 0);
	}

	private void face(float ax, float ay, float az, float bx, float by, float bz, float cx, float cy, float cz, float dx, float dy, float dz, float nx, float ny, float nz) {
		vertex(ax, ay, az, 0, 0.75F, nx, ny, nz);
		vertex(bx, by, bz, 0, 1, nx, ny, nz);
		vertex(cx, cy, cz, 0.5F, 1, nx, ny, nz);
		vertex(dx, dy, dz, 0.5F, 0.75F, nx, ny, nz);
	}
}
