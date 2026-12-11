#pragma once

#include <cstdint>

namespace FramegenPipeline {

/**
 * A raw LSFG output may be presented only when its storage format matches the
 * configured presentation format. Otherwise the presenter would interpret the
 * source bytes with the wrong bytes-per-pixel and channel packing.
 */
template <typename Buffer>
Buffer* selectInterpolationPresentBuffer(
    Buffer* rawBuffer,
    Buffer* convertedBuffer,
    bool conversionSucceeded,
    std::uint32_t sourceAhbFormat,
    std::uint32_t presentAhbFormat) noexcept {
    if (conversionSucceeded) return convertedBuffer;
    return sourceAhbFormat == presentAhbFormat ? rawBuffer : nullptr;
}

} // namespace FramegenPipeline
