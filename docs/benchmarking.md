# Benchmarking ad detection

`PipelineBenchmarkTest` times each stage of ad detection on a long episode, so an
optimization can be checked against real numbers instead of guessed.

## Run it

1. Build and install the debug app and its test APK on a connected device or emulator:

   ```sh
   ./gradlew :app:assembleDebug :app:assembleDebugAndroidTest
   adb install -r app/build/outputs/apk/debug/app-debug.apk
   adb install -r app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
   ```

2. Push a long episode (an hour is ideal) into the app's external files dir:

   ```sh
   adb shell mkdir -p /sdcard/Android/data/com.unsplice/files
   adb push episode.mp3 /sdcard/Android/data/com.unsplice/files/bench.mp3
   ```

3. Run the benchmark and read the results from logcat:

   ```sh
   adb shell am instrument -w -e class com.unsplice.PipelineBenchmarkTest \
     com.unsplice.test/androidx.test.runner.AndroidJUnitRunner
   adb logcat -d -s UnspliceBench:*
   ```

The full run measures duration probing, raw MediaCodec decode, decode plus the native
fingerprint analyzer, native analysis alone, fingerprint matching (intra-episode and
against 40 episodes), the MP3 splice scan and marker alignment.
`benchmarkParallelAccuracy` is a shorter run that compares serial analysis against the
parallel decode path.

## Interpreting results

- Absolute numbers from an emulator say little about a phone. A multi-vCPU emulator in
  particular can be much slower per core than real hardware.
- Use the same device before and after a change; compare ratios, not milliseconds.
- Decoding dominates: on a 58-minute episode the native fingerprint analysis is a few
  hundred milliseconds, while MediaCodec decode is tens of seconds. Optimize the decoder
  path before anything else.
