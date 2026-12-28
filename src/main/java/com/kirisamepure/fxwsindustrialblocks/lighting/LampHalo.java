package com.kirisamepure.fxwsindustrialblocks.lighting;

import net.minecraft.world.phys.Vec3;

/**
 * The glow in the air around a lamp that shines to all sides.
 *
 * @param halfLength of a long lamp that stands upright, 0 for a round one
 * @param strength from 0 to 1
 * @param grounded fades out towards the lower end, where the lamp stands on the ground
 */
public record LampHalo(Vec3 center, double radius, double halfLength, float strength, boolean grounded) {
}
