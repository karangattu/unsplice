#pragma once
#include <cstddef>
#include <cstdint>
#include <vector>

struct FingerprintPoint { uint32_t hash; uint32_t time_ms; };

std::vector<FingerprintPoint> fingerprint(const int16_t* samples, size_t sampleCount);
std::vector<FingerprintPoint> fingerprint(const std::vector<int16_t>& samples);

class StreamingAudioAnalyzer {
public:
    /**
     * startInputSample is the absolute position, in input samples, of the first sample that
     * will be fed. An analyzer started mid-stream lines its resampler, envelope bins and
     * fingerprint frames up with the ones a decode from sample zero would use, and reports
     * absolute times, so the kept parts of several ranges join without a seam.
     */
    StreamingAudioAnalyzer(int sampleRate, int channels, int targetRate = 8000, int envelopeRate = 0, bool enableFingerprint = true, int64_t startInputSample = 0);

    void configure(int sampleRate, int channels);
    void feedPcmBytes(const uint8_t* bytes, size_t byteLength);
    void finish();

    const std::vector<uint64_t>& fingerprints() const { return packed_; }
    const std::vector<int32_t>& envelope() const { return envelope_; }
    /** Absolute index of envelope()[0]; that first bin is partial unless the analyzer started at zero. */
    int64_t envelopeStartBin() const { return envStartBin_; }

private:
    void pushResampledSample(int16_t sample);
    void processChunk(size_t maxAnchorFrames);
    void alignToStart();

    int sampleRate_;
    int channels_;
    int targetRate_;
    int envelopeRate_;
    bool enableFingerprint_;
    int frameOffset_ = 0;
    int envPhase_ = 0;
    int32_t envPeak_ = 0;

    int64_t phase_ = 0;
    int64_t sum_ = 0;
    int count_ = 0;

    uint32_t timeOffsetMs_ = 0;
    uint32_t lastSec_ = UINT32_MAX;
    uint32_t secHashes_[8]{};
    int secCount_ = 0;
    bool finished_ = false;
    bool started_ = false;
    int64_t startInput_ = 0;
    int64_t envStartBin_ = 0;

    std::vector<int16_t> pcm_;
    std::vector<uint64_t> packed_;
    std::vector<int32_t> envelope_;
};
