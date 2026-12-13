package gg.moonflower.etched.gametest;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import org.spongepowered.asm.mixin.MixinEnvironment;
import gg.moonflower.etched.api.sound.AbstractOnlineSoundInstance;
import gg.moonflower.etched.api.sound.StopListeningSound;
import gg.moonflower.etched.api.sound.source.AudioSource;
import net.minecraft.sounds.SoundSource;
import gg.moonflower.etched.api.util.DownloadProgressListener;
import gg.moonflower.etched.client.sound.EmptyAudioStream;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

@SuppressWarnings("UnstableApiUsage")
public final class EtchedClientGameTests implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		MixinEnvironment.getCurrentEnvironment().audit();
		checkOnlineSoundResolution();
		checkEmptyLocalSoundEvent(context);
		try (TestSingleplayerContext singleplayer = context.worldBuilder().create()) {
			context.waitFor(client -> client.level != null);
			context.waitTicks(40);
			context.takeScreenshot("etched-client-smoke-test");
		}
	}

	private static void checkEmptyLocalSoundEvent(ClientGameTestContext context) {
		// 26.4 selects null from an event with no sounds; playback must fail cleanly, not throw.
		boolean[] failed = {false};
		DownloadProgressListener listener = new DownloadProgressListener() {
			@Override public void progressStartRequest(Component component) {}
			@Override public void progressStartDownload(float size) {}
			@Override public void progressStagePercentage(int percentage) {}
			@Override public void progressStartLoading() {}
			@Override public void onSuccess() {}
			@Override public void onFail() { failed[0] = true; }
		};
		var sound = new AbstractOnlineSoundInstance("etched-gametest:empty", null, 16, SoundSource.RECORDS,
				listener, AudioSource.AudioFileType.FILE, false);
		if (!sound.resolveAndSelectSound(null)) {
			throw new AssertionError("Local sound did not resolve");
		}
		// Local playback looks the event up through Minecraft, which must run on the client thread.
		var stream = context.computeOnClient(client ->
				sound.getAudioStream(null, Identifier.parse("etched-gametest:empty"), false)).join();
		if (stream != EmptyAudioStream.INSTANCE || !failed[0]) {
			throw new AssertionError("Empty local sound event should fail to an empty stream");
		}
	}

	private static void checkOnlineSoundResolution() {
		// Resolution must retain our synthetic event without a resource-pack lookup or download.
		var sound = new AbstractOnlineSoundInstance("https://example.invalid/test.ogg", "Test track",
				16, SoundSource.RECORDS, null, AudioSource.AudioFileType.FILE, false);
		int[] stopped = {0};
		var wrapper = StopListeningSound.create(sound, () -> stopped[0]++);
		if (!wrapper.resolveAndSelectSound(null)) {
			throw new AssertionError("Online sound did not resolve without a resource-pack lookup");
		}
		var event = wrapper.getSoundEvent();
		if (event == null || sound.getSoundEvent() != event
				|| !(wrapper.getSound() instanceof AbstractOnlineSoundInstance.OnlineSound)) {
			throw new AssertionError("Online sound resolution lost its event or stream source");
		}
		wrapper.onStop();
		wrapper.stopListening();
		wrapper.onStop();
		if (stopped[0] != 1) throw new AssertionError("Sound stop listener was not forwarded/suppressed correctly");
	}
}
