package com.kirisamepure.fxwsindustrialblocks.lighting;

/**
 * How light looks. The tints are factors for the colour a surface has in ordinary block light, near 1 so that it still
 * looks like Minecraft. A second set is for shader packs, whose block light has its own colour. Haze is the colour of
 * the beam and the glare.
 */
public enum LampStyle {
	YELLOW(new float[] {1.2F, 0.98F, 0.56F}, new float[] {1.22F, 1.04F, 0.7F}, new float[] {1.0F, 0.76F, 0.42F}),
	WHITE(new float[] {1.63F, 1.73F, 1.87F}, new float[] {1.27F, 1.42F, 1.64F}, new float[] {0.82F, 0.92F, 1.0F}),
	LED_COOL(new float[] {0.94F, 1.07F, 1.32F}, new float[] {0.86F, 1.02F, 1.28F}, new float[] {0.75F, 0.88F, 1.0F}),
	LED_NEUTRAL(new float[] {1.0F, 1.05F, 1.16F}, new float[] {0.95F, 1.01F, 1.12F}, new float[] {1.0F, 0.97F, 0.9F}),
	LED_WARM(new float[] {1.05F, 0.98F, 0.82F}, new float[] {1.04F, 0.97F, 0.82F}, new float[] {1.0F, 0.8F, 0.55F});

	public final float[] tint;
	public final float[] shaderTint;
	public final float[] haze;

	LampStyle(float[] tint, float[] shaderTint, float[] haze) {
		this.tint = tint;
		this.shaderTint = shaderTint;
		this.haze = haze;
	}
}
