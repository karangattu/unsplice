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
fingerprint analyzer through MediaCodec and through the in-process MP3 decoder, native
analysis alone, fingerprint matching (intra-episode and against 40 episodes), the MP3
splice scan and marker alignment.
`benchmarkParallelAccuracy` is a shorter run. It times MediaCodec and the in-process MP3
decoder on one worker and on four, and reports how closely their fingerprints and
envelopes agree.

## Interpreting results

- Absolute numbers from an emulator say little about a phone. A multi-vCPU emulator in
  particular can be much slower per core than real hardware.
- Use the same device before and after a change; compare ratios, not milliseconds.
- Decoding dominated while every episode went through MediaCodec: on a 58-minute episode
  the native fingerprint analysis is a few hundred milliseconds, while MediaCodec decode
  is tens of seconds. MP3 episodes are now decoded in-process (`mp3_analyzer.cpp`), and
  MediaCodec is left for other formats.
- The two decoders must keep agreeing, because fingerprints stored by one are matched
  against episodes analysed by the other. `benchmarkParallelAccuracy` should report nearly
  all fingerprints identical between them. They agree only because the in-process decoder
  drops the same leading samples MediaCodec does: 529 for the decoder's delay plus the
  encoder delay the file's header declares.

## Reference numbers

A one-hour 128 kbps stereo MP3 on a four-core arm64 emulator (API 36), December 2026:

| Path | 1 worker | 4 workers |
| --- | --- | --- |
| MediaCodec | 129 s | 63 s |
| In-process MP3 | 1.9 s | 0.5 s |

Four workers gave the same fingerprints as one on both paths. Between the two decoders,
28,760 of 28,800 fingerprints were identical and every envelope bin was within one level.
These are emulator numbers; they have not been measured on a phone.
