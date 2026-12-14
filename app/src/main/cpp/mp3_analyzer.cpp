#include "mp3_analyzer.h"
#include <algorithm>
#include <cstring>

#define MINIMP3_IMPLEMENTATION
#include "third_party/minimp3/minimp3.h"

namespace {

// minimp3 confirms a frame by finding the headers that follow it, so it needs this much
// lookahead before a frame at the front of the buffer can be trusted.
constexpr size_t kMinDecodeBytes = 16384;
// When no frame is found, this much of the tail is kept: a real frame may start there and
// only become verifiable once more bytes arrive.
constexpr size_t kKeepTailBytes = 4096;
constexpr int64_t kMaxLeadingJunk = 256 * 1024;

bool hasTag(const uint8_t* p, const char* tag) { return memcmp(p, tag, 4) == 0; }

/**
 * The Xing, Info or VBRI frame an encoder puts first: metadata in the shape of a silent
 * frame. Returns -1 when the frame is ordinary audio, otherwise the encoder delay in
 * samples that a LAME-style tag declares, or 0 when it declares none.
 */
int vbrInfoFrameDelay(const uint8_t* frame, size_t size) {
    if (size < 4 + 32 + 4) return -1;
    if (hasTag(frame + 4 + 32, "VBRI")) return 0;
    const bool mpeg1 = HDR_TEST_MPEG1(frame);
    const bool mono = HDR_IS_MONO(frame);
    const size_t sideInfo = mpeg1 ? (mono ? 17 : 32) : (mono ? 9 : 17);
    const uint8_t* tag = frame + 4 + sideInfo;
    if (!hasTag(tag, "Xing") && !hasTag(tag, "Info")) return -1;
    // Optional fields named by the flags, then the encoder's own block: a version string
    // and, 21 bytes in, 12 bits of delay and 12 bits of padding.
    const int flags = tag[7];
    size_t at = 4 + sideInfo + 8 + ((flags & 1) ? 4 : 0) + ((flags & 2) ? 4 : 0) + ((flags & 4) ? 100 : 0) + ((flags & 8) ? 4 : 0);
    if (at + 24 > size || frame[at] == 0) return 0;
    return (frame[at + 21] << 4) | (frame[at + 22] >> 4);
}

bool isOtherContainer(const uint8_t* p) {
    return hasTag(p, "OggS") || hasTag(p, "fLaC") || hasTag(p, "RIFF") || hasTag(p + 4, "ftyp");
}

int nominalFrameSamples(const mp3dec_frame_info_t& info) {
    if (info.layer == 1) return 384;
    if (info.layer == 3 && info.hz < 32000) return 576;
    return 1152;
}

}  // namespace

struct Mp3Analyzer::Decoder {
    mp3dec_t dec;
    mp3d_sample_t pcm[MINIMP3_MAX_SAMPLES_PER_FRAME];
};

Mp3Analyzer::Mp3Analyzer(int targetRate, int envelopeRate, bool fingerprint, int64_t startTicks, int64_t baseOffset, bool scanOnly, int leadingSkip)
    : decoder_(new Decoder),
      targetRate_(targetRate),
      envelopeRate_(envelopeRate),
      fingerprint_(fingerprint),
      scanOnly_(scanOnly),
      fromStreamStart_(startTicks == 0 && baseOffset == 0),
      ticks_(startTicks),
      streamPos_(baseOffset),
      skipSamples_(fromStreamStart_ && leadingSkip > 0 ? leadingSkip : 0) {
    mp3dec_init(&decoder_->dec);
    buffer_.reserve(kMinDecodeBytes + 65536);
}

Mp3Analyzer::~Mp3Analyzer() = default;

uint8_t* Mp3Analyzer::appendSpace(size_t size) {
    if (head_ > 0) {
        buffer_.erase(buffer_.begin(), buffer_.begin() + static_cast<std::ptrdiff_t>(head_));
        head_ = 0;
    }
    const size_t old = buffer_.size();
    buffer_.resize(old + size);
    return buffer_.data() + old;
}

void Mp3Analyzer::failAsNotMp3() {
    failed_ = true;
    buffer_.clear();
    head_ = 0;
}

int64_t Mp3Analyzer::decode(bool last) {
    if (failed_) return kNotMp3;
    for (;;) {
        size_t avail = buffer_.size() - head_;
        if (avail == 0) break;
        const uint8_t* p = buffer_.data() + head_;

        if (!headerChecked_) {
            if (avail < 10 && !last) break;
            headerChecked_ = true;
            if (fromStreamStart_ && avail >= 10) {
                if (isOtherContainer(p)) { failAsNotMp3(); return kNotMp3; }
                if (memcmp(p, "ID3", 3) == 0) {
                    const int64_t size = ((p[6] & 0x7f) << 21) | ((p[7] & 0x7f) << 14) | ((p[8] & 0x7f) << 7) | (p[9] & 0x7f);
                    id3Skip_ = 10 + size + ((p[5] & 0x10) ? 10 : 0);
                }
            }
        }
        if (id3Skip_ > 0) {
            const size_t n = static_cast<size_t>(std::min<int64_t>(id3Skip_, static_cast<int64_t>(avail)));
            head_ += n;
            streamPos_ += static_cast<int64_t>(n);
            id3Skip_ -= static_cast<int64_t>(n);
            continue;
        }
        if (avail < kMinDecodeBytes && !last) break;

        mp3dec_frame_info_t info{};
        const int decoded = mp3dec_decode_frame(
            &decoder_->dec, p, static_cast<int>(std::min<size_t>(avail, 1 << 20)),
            scanOnly_ ? nullptr : decoder_->pcm, &info);

        if (info.hz == 0) {
            // No frame here: info.frame_bytes is how much can be skipped as junk.
            size_t skip = static_cast<size_t>(info.frame_bytes);
            if (!last) skip = std::min(skip, avail > kKeepTailBytes ? avail - kKeepTailBytes : 0);
            head_ += skip;
            streamPos_ += static_cast<int64_t>(skip);
            if (frames_ == 0) {
                junkBytes_ += static_cast<int64_t>(skip);
                if (junkBytes_ > kMaxLeadingJunk) { failAsNotMp3(); return kNotMp3; }
            }
            if (!last || skip == 0) break;
            continue;
        }

        const int64_t frameOffset = streamPos_ + info.frame_offset;
        const uint8_t* frame = p + info.frame_offset;
        const size_t frameSize = static_cast<size_t>(info.frame_bytes - info.frame_offset);
        head_ += static_cast<size_t>(info.frame_bytes);
        streamPos_ += info.frame_bytes;
        const bool first = frames_ == 0;
        frames_++;
        if (first && fromStreamStart_) {
            const int encoderDelay = vbrInfoFrameDelay(frame, frameSize);
            if (encoderDelay >= 0) {
                // The platform trims the encoder's delay as well as the decoder's.
                if (skipSamples_ > 0) skipSamples_ += encoderDelay;
                continue;
            }
        }

        const int64_t ticksPerSample = kTicksPerSecond / info.hz;
        const int samples = decoded > 0 ? decoded : nominalFrameSamples(info);
        if (!clockStarted_) {
            clockStarted_ = true;
            ticks_ -= skipSamples_ * ticksPerSample;
        }
        if (lastPointTicks_ == INT64_MIN || ticks_ - lastPointTicks_ >= kTicksPerSecond / 2) {
            seekPoints_.push_back(ticks_);
            seekPoints_.push_back(frameOffset);
            lastPointTicks_ = ticks_;
        }

        if (!scanOnly_) {
            // A frame that cannot be decoded (its bit reservoir is missing right after a
            // mid-stream start, or it is damaged) still takes its time on the clock.
            if (decoded <= 0) memset(decoder_->pcm, 0, sizeof(mp3d_sample_t) * static_cast<size_t>(samples) * info.channels);
            if (!analyzer_) {
                analyzer_.reset(new StreamingAudioAnalyzer(
                    info.hz, info.channels, targetRate_, envelopeRate_, fingerprint_,
                    ticks_ > 0 ? ticks_ / ticksPerSample : 0));
            } else if (info.hz != rate_ || info.channels != channels_) {
                analyzer_->configure(info.hz, info.channels);
            }
            int from = 0;
            if (skipSamples_ > 0) {
                from = std::min(skipSamples_, samples);
                skipSamples_ -= from;
            }
            if (samples > from) {
                analyzer_->feedPcmBytes(
                    reinterpret_cast<const uint8_t*>(decoder_->pcm + from * info.channels),
                    static_cast<size_t>(samples - from) * info.channels * sizeof(mp3d_sample_t));
            }
        }
        rate_ = info.hz;
        channels_ = info.channels;
        ticks_ += samples * ticksPerSample;
    }
    if (last && frames_ == 0) { failAsNotMp3(); return kNotMp3; }
    return ticks_;
}

void Mp3Analyzer::finish() {
    if (analyzer_) analyzer_->finish();
}
