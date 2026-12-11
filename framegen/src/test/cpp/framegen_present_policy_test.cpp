#include "framegen_present_policy.hpp"

#include <cstdint>
#include <cstdio>
#include <vector>

#define CHECK(condition) if (!(condition)) { std::fprintf(stderr, "FAIL line %d: %s\n", __LINE__, #condition); return 1; }

int main() {
    using FramegenPipeline::selectInterpolationPresentBuffer;
    constexpr std::uint32_t kRgba8 = 1;
    constexpr std::uint32_t kFp16 = 0x16;
    constexpr std::uint32_t kRgb10a2 = 0x2b;
    int raw = 8;
    int converted = 4;
    std::vector<int*> queue;
    const auto enqueueIfPresentable = [&](bool convertedOk, std::uint32_t source, std::uint32_t present) {
        int* selected = selectInterpolationPresentBuffer(&raw, &converted, convertedOk, source, present);
        if (selected != nullptr) queue.push_back(selected);
        return selected != nullptr;
    };

    // SDR may retain the original matching-format interpolation on failure.
    CHECK(enqueueIfPresentable(false, kRgba8, kRgba8));
    CHECK(queue.size() == 1 && queue.back() == &raw);
    queue.clear();
    // HDR working FP16 pixels must never enter a RGB10A2 presentation queue.
    CHECK(!enqueueIfPresentable(false, kFp16, kRgb10a2));
    CHECK(queue.empty());
    // Successful HDR conversion still presents its correctly packed buffer.
    CHECK(enqueueIfPresentable(true, kFp16, kRgb10a2));
    CHECK(queue.size() == 1 && queue.back() == &converted);
    CHECK(selectInterpolationPresentBuffer(&raw, static_cast<int*>(nullptr), true, kFp16, kRgb10a2) == nullptr);
    std::puts("PASS: incompatible fallback is rejected before presentation enqueue");
    return 0;
}
