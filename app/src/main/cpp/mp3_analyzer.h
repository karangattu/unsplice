#pragma once
#include "fingerprint.h"
#include <cstddef>
#include <cstdint>
#include <memory>
#include <vector>

/**
 * Decodes an MP3 byte stream in-process and feeds the PCM to a StreamingAudioAnalyzer.
 *
 * Bytes arrive in pieces, in order, so the same class serves a file read from disk, one
 * range of a file decoded beside other ranges, and a download that is still growing.
 * Positions are counted in ticks, a unit every MPEG sample rate divides evenly, so a
 * stream whose sample rate changes at a spliced ad still has one exact clock.
 */
class Mp3Analyzer {
public:
    static constexpr int64_t kTicksPerSecond = 14112000;
    static constexpr int64_t kNotMp3 = INT64_MIN;

    /**
     * startTicks and baseOffset say where in the whole stream the first fed byte sits; both
     * are zero for a stream fed from its beginning, otherwise they come from seekPoints().
     * scanOnly walks the frame headers without decoding, to index a file cheaply.
     * leadingSkip drops that many samples at the start of the stream (the decoder's delay);
     * when it is set, the encoder delay a LAME-style header declares is dropped as well.
     */
    Mp3Analyzer(int targetRate, int envelopeRate, bool fingerprint, int64_t startTicks, int64_t baseOffset, bool scanOnly, int leadingSkip);
    ~Mp3Analyzer();

    /** Room for size more input bytes; fill it, then call decode(). */
    uint8_t* appendSpace(size_t size);
    /** Decodes what is buffered. Returns the position in ticks, or kNotMp3 if this is not MP3 audio. */
    int64_t decode(bool last);
    void finish();

    /** Flat (ticks, byteOffset) pairs of frames a later decode can start from, about two per second. */
    const std::vector<int64_t>& seekPoints() const { return seekPoints_; }
    /** Null until the first frame is decoded, and always in scan-only mode. */
    StreamingAudioAnalyzer* analyzer() { return analyzer_.get(); }

private:
    struct Decoder;
    void failAsNotMp3();

    std::unique_ptr<Decoder> decoder_;
    std::unique_ptr<StreamingAudioAnalyzer> analyzer_;
    std::vector<uint8_t> buffer_;
    size_t head_ = 0;
    std::vector<int64_t> seekPoints_;

    const int targetRate_;
    const int envelopeRate_;
    const bool fingerprint_;
    const bool scanOnly_;
    const bool fromStreamStart_;
    int64_t ticks_;
    int64_t streamPos_;
    int64_t lastPointTicks_ = INT64_MIN;
    int64_t id3Skip_ = 0;
    int64_t junkBytes_ = 0;
    int64_t frames_ = 0;
    int skipSamples_;
    int rate_ = 0;
    int channels_ = 0;
    bool headerChecked_ = false;
    bool clockStarted_ = false;
    bool failed_ = false;
};
