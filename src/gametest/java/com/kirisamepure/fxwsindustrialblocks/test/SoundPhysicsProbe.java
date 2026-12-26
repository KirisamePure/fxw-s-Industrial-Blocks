package com.kirisamepure.fxwsindustrialblocks.test;

import java.lang.reflect.Field;
import java.util.concurrent.CompletableFuture;

import com.kirisamepure.fxwsindustrialblocks.client.sound.SoundBlockSounds;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import org.lwjgl.openal.EXTEfx;

/** Reads how strongly Sound Physics filtered the sound it evaluated last (with one block, that is our loop). */
final class SoundPhysicsProbe {
	private SoundPhysicsProbe() {
	}

	static float directCutoff(ClientGameTestContext context) {
		CompletableFuture<Float> result = new CompletableFuture<>();
		context.runOnClient(client -> SoundBlockSounds.INSTANCE.anyChannel(client).execute(source -> {
			try {
				Field filter = Class.forName("com.sonicether.soundphysics.SoundPhysics").getDeclaredField("directFilter0");
				filter.setAccessible(true);
				result.complete(EXTEfx.alGetFilterf(filter.getInt(null), EXTEfx.AL_LOWPASS_GAINHF));
			} catch (ReflectiveOperationException e) {
				result.completeExceptionally(e);
			}
		}));
		context.waitFor(client -> result.isDone());
		return result.join();
	}
}
