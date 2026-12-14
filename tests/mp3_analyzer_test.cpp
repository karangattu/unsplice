#include "../app/src/main/cpp/mp3_analyzer.h"
#include <algorithm>
#include <cassert>
#include <cstring>
#include <fstream>
#include <iterator>
#include <set>
#include <vector>

// Run from the repository root: the test reads the MP3 the instrumented tests use.
static std::vector<uint8_t> readAll(const char* path) {
    std::ifstream file(path, std::ios::binary);
    assert(file && "run from the repository root");
    return std::vector<uint8_t>((std::istreambuf_iterator<char>(file)), std::istreambuf_iterator<char>());
}

static int64_t feedAll(Mp3Analyzer& mp3, const std::vector<uint8_t>& data, size_t from, size_t chunk, int64_t until = INT64_MAX) {
    for (size_t off = from;; off += chunk) {
        size_t n = off < data.size() ? std::min(chunk, data.size() - off) : 0;
        if (n) memcpy(mp3.appendSpace(n), data.data() + off, n);
        bool last = off + n >= data.size();
        int64_t position = mp3.decode(last);
        if (position == Mp3Analyzer::kNotMp3 || last || position >= until) return position;
    }
}

int main() {
    const int64_t second = Mp3Analyzer::kTicksPerSecond;
    const int envelopeRate = 16;
    auto data = readAll("app/src/androidTest/assets/hops.mp3");

    // The whole 40 s file, fed in pieces of an awkward size.
    Mp3Analyzer whole(8000, envelopeRate, true, 0, 0, false, 0);
    int64_t end = feedAll(whole, data, 0, 4099);
    whole.finish();
    assert(end >= 40 * second && end < 41 * second);
    const auto& fingerprints = whole.analyzer()->fingerprints();
    const auto& envelope = whole.analyzer()->envelope();
    assert(fingerprints.size() > 100);
    assert(envelope.size() >= 40 * envelopeRate && envelope.size() <= 41 * envelopeRate);
    assert(whole.analyzer()->envelopeStartBin() == 0);

    // The piece size must not change the result.
    Mp3Analyzer large(8000, envelopeRate, true, 0, 0, false, 0);
    assert(feedAll(large, data, 0, 65536) == end);
    large.finish();
    assert(large.analyzer()->fingerprints() == fingerprints);
    assert(large.analyzer()->envelope() == envelope);

    // A header-only scan sees the same frames as a decode.
    Mp3Analyzer scan(8000, 0, false, 0, 0, true, 0);
    assert(feedAll(scan, data, 0, 32768) == end);
    assert(scan.analyzer() == nullptr);
    assert(scan.seekPoints() == whole.seekPoints());
    const auto& points = scan.seekPoints();
    assert(points.size() >= 2 * 60);

    // A decode started mid-file reproduces the whole-file output once its 5 s lead-in has passed.
    std::set<uint64_t> reference(fingerprints.begin(), fingerprints.end());
    for (size_t pair : {points.size() / 8, points.size() / 4}) {
        int64_t ticks = points[pair * 2], offset = points[pair * 2 + 1];
        assert(ticks > 0 && offset > 0);
        Mp3Analyzer part(8000, envelopeRate, true, ticks, offset, false, 0);
        feedAll(part, data, static_cast<size_t>(offset), 32768, ticks + 20 * second);
        part.finish();
        uint32_t fromMs = static_cast<uint32_t>(ticks * 1000 / second) + 5000;
        uint32_t toMs = fromMs + 10000;
        size_t kept = 0, expected = 0;
        for (uint64_t p : part.analyzer()->fingerprints()) {
            uint32_t ms = static_cast<uint32_t>(p & 0xffffffffu);
            if (ms < fromMs || ms >= toMs) continue;
            kept++;
            assert(reference.count(p) == 1);
        }
        for (uint64_t p : fingerprints) {
            uint32_t ms = static_cast<uint32_t>(p & 0xffffffffu);
            if (ms >= fromMs && ms < toMs) expected++;
        }
        assert(kept == expected && kept > 0);
        int64_t startBin = part.analyzer()->envelopeStartBin();
        assert(startBin > 0);
        const auto& partEnvelope = part.analyzer()->envelope();
        for (size_t k = 5 * envelopeRate; k < 15 * envelopeRate; ++k) {
            assert(partEnvelope[k] == envelope[static_cast<size_t>(startBin) + k]);
        }
    }

    // Leading samples can be dropped; the clock then starts that much before zero. The
    // test file's header declares an encoder delay of 576 samples, which is dropped too.
    Mp3Analyzer skipped(8000, envelopeRate, true, 0, 0, false, 529);
    assert(feedAll(skipped, data, 0, 32768) == end - (529 + 576) * (second / 44100));

    // Anything that is not MP3 is refused, so the caller can use another decoder.
    std::vector<uint8_t> junk(400000, 0x41);
    Mp3Analyzer notAudio(8000, 0, true, 0, 0, false, 0);
    assert(feedAll(notAudio, junk, 0, 32768) == Mp3Analyzer::kNotMp3);
    std::vector<uint8_t> mp4(64, 0);
    memcpy(mp4.data() + 4, "ftypM4A ", 8);
    Mp3Analyzer container(8000, 0, true, 0, 0, false, 0);
    assert(feedAll(container, mp4, 0, 32768) == Mp3Analyzer::kNotMp3);
}
