#pragma once

#if defined(__ANDROID__) && defined(__aarch64__)
#include <arm_neon.h>
#include <stddef.h>
#include <string.h>

// Both renderers store four XYZ vectors with one flags/padding word each.
// A deinterleaving load transposes those columns for the GLES bone palette.
// LD4 operates on words and discards the fourth vector without floating-point math.
template<class Matrix>
inline void packAndroidBone(void *rows, const Matrix &bone)
{
    static_assert(sizeof(Matrix) == 64 && offsetof(Matrix, right) == 0 &&
                  offsetof(Matrix, up) == 16 && offsetof(Matrix, at) == 32 &&
                  offsetof(Matrix, pos) == 48, "Unexpected bone layout");
    const uint32x4x4_t columns = vld4q_u32(reinterpret_cast<const uint32_t *>(&bone));
    memcpy(rows, &columns, 3 * sizeof(uint32x4_t));
}
#endif
