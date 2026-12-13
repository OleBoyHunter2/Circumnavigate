/*
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package com.fexl.circumnavigate.processing.worldgen;

import com.fexl.circumnavigate.core.DimensionTransformer;
import com.fexl.circumnavigate.mixin.worldgen.SmearedPerlinNoiseAccessor;
import com.fexl.circumnavigate.storage.TransformerRequests;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.levelgen.densityfunction.DensityBuffer;
import net.minecraft.world.level.levelgen.densityfunction.DensityVolume;
import net.minecraft.world.level.levelgen.synth.Noise;
import net.minecraft.world.level.levelgen.synth.NoiseStack;
import net.minecraft.world.level.levelgen.synth.SmearedPerlinNoise;

/**
 * Toroidal ("wrapped") noise sampling.
 * <p>
 * Minecraft's noise is a sum of octaves, each sampled at {@code (x * frequency, y * frequency, z * frequency)}.
 * To make a finite world wrap seamlessly, the horizontal axes are projected onto a torus: the block coordinate
 * becomes an angle around the world, and the octave is evaluated with 4D OpenSimplex2S using
 * {@code (sin(angleX), cos(angleX), sin(angleZ), cos(angleZ))}. The vertical axis keeps its own independent
 * 2D noise so terrain still varies with height.
 * <p>
 * The horizontal frequency of an octave is deliberately <b>not</b> applied, because the torus angle must be
 * related to the actual block coordinate for the wrap point to line up. This mirrors the behaviour of the
 * upstream 1.21.1 implementation, which re-implemented the per-octave samplers with the unscaled X/Z.
 * <p>
 * Every noise instance gets a stable 64-bit seed derived from its permutation table and offsets, so worlds are
 * reproducible across restarts without consuming additional {@code RandomSource} values (which would shift the
 * vanilla worldgen seed stream).
 */
public final class WrappedWorldgen {
	public static final double TAU = Math.PI * 2.0;

	private static final double ROUND_OFF = 3.3554432E7;
	private static final double HALF_ROUND_OFF = Math.nextDown(1.6777216E7);
	private static final double FUDGE_EPSILON = 1.0E-7;

	/**
	 * Memoised guard, keyed on the active transformer. {@link TransformerRequests#noiseLevel} is re-assigned at
	 * the start of every chunk generation step, so this only saves the repeated record comparison for the hot path.
	 * Settings are immutable records, so a live settings change always produces a different transformer.
	 */
	private static Guard cachedGuard = new Guard(null, false);

	/** Read and replaced as a whole, as several worldgen threads use it at once. */
	private record Guard(DimensionTransformer transformer, boolean enabled) {}

	private WrappedWorldgen() {
	}

	public static boolean isEnabled() {
		DimensionTransformer transformer = transformer();
		Guard guard = cachedGuard;
		if (transformer == guard.transformer()) {
			return guard.enabled();
		}

		boolean enabled = transformer != null
			&& transformer.isWrapped()
			&& transformer.wrappingSettings.useWrappedWorldGen();
		cachedGuard = new Guard(transformer, enabled);
		return enabled;
	}

	public static void invalidate() {
		cachedGuard = new Guard(null, false);
	}

	private static DimensionTransformer transformer() {
		ServerLevel level = TransformerRequests.noiseLevel;
		return level != null ? level.getTransformer() : null;
	}

	private static double angleX(double x) {
		DimensionTransformer transformer = transformer();
		double width = transformer.xWidth * 16.0;
		if (width == 0.0) {
			return 0.0;
		}
		return TAU * ((x + transformer.wrappingSettings.xChunkBoundMin() * 16.0) / width);
	}

	private static double angleZ(double z) {
		DimensionTransformer transformer = transformer();
		double width = transformer.zWidth * 16.0;
		if (width == 0.0) {
			return 0.0;
		}
		return TAU * ((z + transformer.wrappingSettings.zChunkBoundMin() * 16.0) / width);
	}

	/**
	 * Seamless wrap period for a horizontal axis, in blocks.
	 */
	public static double periodX() {
		DimensionTransformer transformer = transformer();
		return transformer == null ? 0.0 : transformer.xWidth * 16.0;
	}

	public static double periodZ() {
		DimensionTransformer transformer = transformer();
		return transformer == null ? 0.0 : transformer.zWidth * 16.0;
	}

	private static float torus(long seed, double x, double z) {
		double rxa = angleX(x);
		double rza = angleZ(z);
		return OpenSimplex2S.noise4_Fallback(seed, Math.sin(rxa), Math.cos(rxa), Math.sin(rza), Math.cos(rza));
	}

	/**
	 * Vertical component of a 2D torus sample. Smeared noises push their own Y offset through the same
	 * fudge logic vanilla applies, so the smeared layer keeps its characteristic vertical banding.
	 */
	private static float vertical(long seed, Noise noise, double y) {
		return OpenSimplex2S.noise2(seed, 0.0, fudgedY(noise, y));
	}

	private static double fudgedY(Noise noise, double y) {
		if (!(noise instanceof SmearedPerlinNoise)) {
			return y;
		}

		double fudgeYScale = ((SmearedPerlinNoiseAccessor) noise).circumnavigate$fudgeYScale();
		if (fudgeYScale == 0.0) {
			return y;
		}

		double offsetY = ((GradientNoiseSeed) noise).circumnavigate$offsetY();
		double wrapped = wrap(y) + offsetY;
		double relativeY = wrapped - Math.floor(wrapped);
		double limit = y >= 0.0 && y < relativeY ? y : relativeY;
		return y - Math.floor(limit / fudgeYScale + FUDGE_EPSILON) * fudgeYScale;
	}

	private static double wrap(double x) {
		return x >= -HALF_ROUND_OFF && x < HALF_ROUND_OFF ? x : x - Math.floor(x / ROUND_OFF + 0.5) * ROUND_OFF;
	}

	/**
	 * Stable per-instance seed. Falls back to a fixed constant for the (currently unused) non-gradient noises so
	 * that worlds stay reproducible.
	 */
	public static long seed(Noise noise) {
		if (noise instanceof GradientNoiseSeed seedProvider) {
			return seedProvider.circumnavigate$seed();
		}
		return 0L;
	}

	/**
	 * Toroidal 2D sample, used for the two-argument {@link Noise#get(double, double)}.
	 * <p>
	 * Mirrors upstream's {@code SimplexNoiseMixin}, which returns the raw 4D torus sample for 2D lookups
	 * (there is no vertical axis to blend in).
	 */
	public static float sample2d(long seed, double x, double z) {
		return torus(seed, x, z);
	}

	/**
	 * Toroidal 3D sample where {@code x}/{@code z} are block coordinates and {@code y} is already scaled.
	 */
	public static float sample3d(long seed, Noise noise, double x, double y, double z) {
		return (torus(seed, x, z) + vertical(seed, noise, y)) * 0.5F;
	}

	public static float sampleStack(NoiseStack stack, double x, double y, double z) {
		float value = 0.0F;
		for (NoiseStack.Layer layer : stack.layers) {
			double frequency = layer.frequency();
			Noise noise = layer.noise();
			value += layer.amplitude() * sampleLayer(noise, frequency, x, y, z);
		}
		return value;
	}

	private static float sampleLayer(Noise noise, double frequency, double x, double y, double z) {
		if (noise instanceof NoiseStack nested) {
			return sampleStack(nested, x * frequency, y * frequency, z * frequency);
		}
		// X/Z stay unscaled so the torus angle always maps to the true block coordinate.
		return sample3d(seed(noise), noise, x, y * frequency, z);
	}

	public static float sampleStack2d(NoiseStack stack, double x, double z) {
		float value = 0.0F;
		for (NoiseStack.Layer layer : stack.layers) {
			double frequency = layer.frequency();
			Noise noise = layer.noise();
			if (noise instanceof NoiseStack nested) {
				value += layer.amplitude() * sampleStack2d(nested, x * frequency, z * frequency);
			} else {
				value += layer.amplitude() * sample2d(seed(noise), x, z);
			}
		}
		return value;
	}

	/**
	 * Bulk variant used by the fast noise paths. The torus term only depends on (x, z) and the vertical term only
	 * on y, so each layer is evaluated {@code sizeX * sizeZ + sizeY} times instead of once per block.
	 */
	public static void addToVolume(NoiseStack stack, DensityBuffer buffer, DensityVolume volume, double xzScale, double yScale, float amplitude) {
		int sizeX = volume.sizeX();
		int sizeY = volume.sizeY();
		int sizeZ = volume.sizeZ();
		float[] torusCache = new float[sizeX * sizeZ];

		for (NoiseStack.Layer layer : stack.layers) {
			Noise noise = layer.noise();
			double frequency = layer.frequency();
			float layerAmplitude = amplitude * layer.amplitude();
			long seed = seed(noise);

			if (noise instanceof NoiseStack nested) {
				// Nested stacks are flattened by the builder, but stay correct if that ever changes.
				int index = 0;
				for (int iz = 0; iz < sizeZ; iz++) {
					for (int ix = 0; ix < sizeX; ix++) {
						for (int iy = 0; iy < sizeY; iy++) {
							buffer.addTo(index, layerAmplitude * sampleStack(
								nested,
								volume.blockX(ix) * xzScale * frequency,
								volume.blockY(iy) * yScale * frequency,
								volume.blockZ(iz) * xzScale * frequency
							));
							index++;
						}
					}
				}
				continue;
			}

			for (int iz = 0; iz < sizeZ; iz++) {
				double z = volume.blockZ(iz);
				int row = iz * sizeX;
				for (int ix = 0; ix < sizeX; ix++) {
					torusCache[row + ix] = torus(seed, volume.blockX(ix), z);
				}
			}

			int index = 0;
			for (int iz = 0; iz < sizeZ; iz++) {
				int row = iz * sizeX;
				for (int ix = 0; ix < sizeX; ix++) {
					float torus = torusCache[row + ix];
					for (int iy = 0; iy < sizeY; iy++) {
						double y = volume.blockY(iy) * yScale * frequency;
						buffer.addTo(index, layerAmplitude * (torus + vertical(seed, noise, y)) * 0.5F);
						index++;
					}
				}
			}
		}
	}
}
