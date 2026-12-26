package com.kirisamepure.fxwsindustrialblocks.client.sound;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.reflect.Method;
import java.util.function.Supplier;

import com.kirisamepure.fxwsindustrialblocks.IndustrialBlocks;
import com.kirisamepure.fxwsindustrialblocks.client.mixin.ChannelAccessor;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.sounds.ChannelAccess;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;

/**
 * Optional link to Sound Physics Remastered, by reflection so that the mod is not needed to build or run.
 *
 * <p>Sound Physics works out occlusion and reverb once, when a sound starts. That is fine for a footstep but wrong
 * for a machine that hums for hours: whoever walks behind a wall would keep hearing it as before. So the loops are
 * evaluated again while they play. If the user turned on its own "update_moving_sounds", it already does this.
 */
public final class SoundPhysicsCompat {
	private static final String MOD_ID = "sound_physics_remastered";
	/** Refresh interval while the listener moves; the default of Sound Physics itself. */
	private static final int MOVING_INTERVAL = 5;
	/** Refresh interval while they stand still, to notice opened doors and new walls. */
	private static final int STILL_INTERVAL = 20;
	/** Each evaluation casts over a hundred rays, so a hall full of machines is spread over several ticks. */
	static final int MAX_PER_TICK = 8;

	private static final boolean INSTALLED = FabricLoader.getInstance().isModLoaded(MOD_ID);
	private static final Link LINK = INSTALLED ? Link.create() : null;

	private static Vec3 lastListener = Vec3.ZERO;
	private static int ticks;
	private static int lastMoved;
	private static boolean refreshing;
	private static volatile boolean failed;
	private static volatile long evaluations;

	private SoundPhysicsCompat() {
	}

	private record Link(MethodHandle process, Supplier<Object> enabled, Supplier<Object> updatesItself, Supplier<Object> attenuationFactor) {
		static Link create() {
			try {
				MethodHandle process = MethodHandles.publicLookup().findStatic(
						Class.forName("com.sonicether.soundphysics.SoundPhysics"), "processSound",
						MethodType.methodType(Vec3.class, int.class, double.class, double.class, double.class, SoundSource.class, ResourceLocation.class));
				Object config = Class.forName("com.sonicether.soundphysics.SoundPhysicsMod").getField("CONFIG").get(null);
				Link link = new Link(process, entry(config, "enabled"), entry(config, "updateMovingSounds"), entry(config, "attenuationFactor"));
				IndustrialBlocks.LOGGER.info("Linked with Sound Physics Remastered");
				return link;
			} catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
				IndustrialBlocks.LOGGER.warn("This version of Sound Physics Remastered is not supported; machine loops keep the acoustics they started with", e);
				return null;
			}
		}

		private static Supplier<Object> entry(Object config, String name) throws ReflectiveOperationException {
			var field = config.getClass().getField(name);
			Object entry = field.get(config);
			Method get = field.getType().getMethod("get");
			return () -> {
				try {
					return get.invoke(entry);
				} catch (ReflectiveOperationException e) {
					throw new IllegalStateException(e);
				}
			};
		}
	}

	private static boolean enabled() {
		return LINK != null && !failed && Boolean.TRUE.equals(LINK.enabled.get());
	}

	/** Last part of a translation key: active, disabled, incompatible or missing. */
	public static String status() {
		if (!INSTALLED) {
			return "missing";
		}
		if (LINK == null || failed) {
			return "incompatible";
		}
		return enabled() ? "active" : "disabled";
	}

	/** Number of evaluations done for our loops, for tests and debugging. */
	public static long evaluations() {
		return evaluations;
	}

	/** Below 1 if the user lets sounds carry further than normal. */
	static double attenuationFactor() {
		return enabled() ? ((Number) LINK.attenuationFactor.get()).doubleValue() : 1.0;
	}

	static void beginTick(Vec3 listener) {
		ticks++;
		refreshing = enabled() && !Boolean.TRUE.equals(LINK.updatesItself.get());
		if (listener.distanceToSqr(lastListener) > 0.01) {
			lastListener = listener;
			lastMoved = ticks;
		}
	}

	static boolean isDue(MachineLoop loop) {
		int interval = ticks - lastMoved <= MOVING_INTERVAL ? MOVING_INTERVAL : STILL_INTERVAL;
		return refreshing && ticks - loop.lastEvaluated >= interval;
	}

	/** Evaluates the acoustics of a playing loop again. */
	static void refresh(MachineLoop loop, ChannelAccess.ChannelHandle channel) {
		loop.lastEvaluated = ticks;
		channel.execute(source -> {
			// Back to the block first: the last evaluation may have moved the source towards an opening.
			source.setSelfPosition(loop.position);
			process(((ChannelAccessor) source).fxwsib$source(), loop.position, loop.getSource(), loop.getLocation());
		});
	}

	/** Runs on the sound thread, like Sound Physics' own calls. */
	private static void process(int source, Vec3 pos, SoundSource category, ResourceLocation sound) {
		if (failed) {
			return;
		}
		try {
			Vec3 ignored = (Vec3) LINK.process.invokeExact(source, pos.x, pos.y, pos.z, category, sound);
			evaluations++;
		} catch (Throwable t) {
			failed = true;
			IndustrialBlocks.LOGGER.error("Sound Physics Remastered failed to evaluate a machine loop; not trying again", t);
		}
	}
}
