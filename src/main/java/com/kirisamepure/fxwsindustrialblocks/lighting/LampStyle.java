package com.kirisamepure.fxwsindustrialblocks.lighting;

/**
 * How light looks. The tints are factors (up to 2) for the colour a lit surface already has, a second set is for
 * shader packs, which show block light much brighter. Haze is the colour of the beam and the glare.
 */
public enum LampStyle {
	YELLOW(new float[] {1.98F, 1.3F, 0.45F}, new float[] {1.45F, 0.98F, 0.4F}, new float[] {1.0F, 0.66F, 0.22F}),
	WHITE(new float[] {1.6F, 1.75F, 1.95F}, new float[] {0.98F, 1.08F, 1.24F}, new float[] {0.82F, 0.92F, 1.0F}),
	LED_COOL(new float[] {0.98F, 1.2F, 1.6F}, new float[] {0.86F, 1.02F, 1.34F}, new float[] {0.75F, 0.88F, 1.0F}),
	LED_NEUTRAL(new float[] {1.12F, 1.16F, 1.26F}, new float[] {0.96F, 1.0F, 1.08F}, new float[] {1.0F, 0.97F, 0.9F}),
	LED_WARM(new float[] {1.35F, 1.05F, 0.72F}, new float[] {1.15F, 0.94F, 0.66F}, new float[] {1.0F, 0.8F, 0.55F});

	public final float[] tint;
	public final float[] shaderTint;
	public final float[] haze;

	LampStyle(float[] tint, float[] shaderTint, float[] haze) {
		this.tint = tint;
		this.shaderTint = shaderTint;
		this.haze = haze;
	}
}
