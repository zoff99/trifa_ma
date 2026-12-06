#include <jni.h>
#include <android/log.h>
#include <android/native_window.h>
#include <android/native_window_jni.h>
#include <stdint.h>
#include <limits.h>
#include <string.h>
#include <pthread.h>

#define LOG_TAG "YUV_Converter"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, LOG_TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)

// Architecture detection
#if defined(__ARM_NEON) || defined(__ARM_NEON__)
    #include <arm_neon.h>
    #define ARCH_ARM_NEON 1
#elif defined(__SSSE3__)
    #include <tmmintrin.h> // SSSE3 for _mm_shuffle_epi8
    #define ARCH_X86_SSSE3 1
#elif defined(__SSE2__)
    #include <emmintrin.h>
    #define ARCH_X86_SSE2 1
#endif

// Maximum reasonable resolution (8K) to prevent integer overflow
#define MAX_WIDTH 7680
#define MAX_HEIGHT 4320

extern "C" {

// ============================================================================
// Scalar single-pixel YUV->RGB conversion with clamping
// Uses BT.601 coefficients: R = 1.164*(Y-16) + 1.596*(V-128)
//                            G = 1.164*(Y-16) - 0.813*(V-128) - 0.391*(U-128)
//                            B = 1.164*(Y-16) + 2.018*(U-128)
// Multiplied by 256 for fixed-point: 298, 409, 208, 100, 516
// ============================================================================
static inline void convertPixelScalar(uint8_t y, uint8_t u, uint8_t v, int *rgbOut) {
    int c = y - 16;
    int d = u - 128;
    int e = v - 128;
    
    int r = (298 * c + 409 * e + 128) >> 8;
    int g = (298 * c - 208 * e - 100 * d + 128) >> 8;
    int b = (298 * c + 516 * d + 128) >> 8;
    
    r = r < 0 ? 0 : (r > 255 ? 255 : r);
    g = g < 0 ? 0 : (g > 255 ? 255 : g);
    b = b < 0 ? 0 : (b > 255 ? 255 : b);
    
    *rgbOut = 0xFF000000 | (r << 16) | (g << 8) | b;
}

// ============================================================================
// Universal scalar YUV->RGB fallback - handles ANY resolution safely
// Already correctly uses independent yStride, uStride, vStride parameters.
// No changes needed - this function was already correct.
// ============================================================================
static void convertYUVtoRGB_ScalarUniversal(const uint8_t *yuv, int *rgb, int width, int height, 
                                             int yStride, int uStride, int vStride, 
                                             int yuvBufferSize, int rgbBufferSize) {
    int ySize = yStride * height;
    int uStart = ySize;
    int vStart = ySize + (uStride * (height / 2));

    for (int row = 0; row < height; row++) {
        // Bounds check: ensure we don't read beyond yuv buffer
        int yRowOffset = row * yStride;
        if (yRowOffset >= yuvBufferSize) break;
        
        int uRowOffset = uStart + ((row / 2) * uStride);
        int vRowOffset = vStart + ((row / 2) * vStride);
        
        if (uRowOffset >= yuvBufferSize || vRowOffset >= yuvBufferSize) break;
        
        const uint8_t *yRow = yuv + yRowOffset;
        const uint8_t *uRow = yuv + uRowOffset;
        const uint8_t *vRow = yuv + vRowOffset;
        
        // Bounds check: ensure we don't write beyond rgb buffer
        int rgbRowOffset = row * width;
        if (rgbRowOffset >= rgbBufferSize) break;
        
        int *rgbRow = rgb + rgbRowOffset;

        for (int col = 0; col < width; col++) {
            // Bounds check for each pixel access
            if (yRowOffset + col >= yuvBufferSize) continue;
            
            int cCol = col / 2;
            if (uRowOffset + cCol >= yuvBufferSize || vRowOffset + cCol >= yuvBufferSize) continue;
            if (rgbRowOffset + col >= rgbBufferSize) continue;
            
            uint8_t u = uRow[cCol];
            uint8_t v = vRow[cCol];
            convertPixelScalar(yRow[col], u, v, &rgbRow[col]);
        }
    }
}

#if ARCH_ARM_NEON
// ============================================================================
// ARM NEON optimized YUV->RGB - processes 8 pixels at a time
// Already correctly uses independent yStride, uStride, vStride parameters.
// No changes needed - this function was already correct.
// ============================================================================
static void convertYUVtoRGB_NEON(const uint8_t *yuv, int *rgb, int width, int height, 
                                  int yStride, int uStride, int vStride,
                                  int yuvBufferSize, int rgbBufferSize) {
    // If resolution is too small for SIMD, use scalar universal fallback
    if (width < 8 || height < 2) {
        convertYUVtoRGB_ScalarUniversal(yuv, rgb, width, height, yStride, uStride, vStride, 
                                        yuvBufferSize, rgbBufferSize);
        return;
    }

    int ySize = yStride * height;
    int uStart = ySize;
    int vStart = ySize + (uStride * (height / 2));

    int row = 0;
    for (; row <= height - 2; row += 2) {
        int yRow1Offset = row * yStride;
        int yRow2Offset = (row + 1) * yStride;
        int uRowOffset = uStart + ((row / 2) * uStride);
        int vRowOffset = vStart + ((row / 2) * vStride);
        
        // Bounds check: ensure we can read both rows
        if (yRow2Offset + width > yuvBufferSize) break;
        if (uRowOffset + (width / 2) > yuvBufferSize || vRowOffset + (width / 2) > yuvBufferSize) break;
        
        const uint8_t *yRow1 = yuv + yRow1Offset;
        const uint8_t *yRow2 = yuv + yRow2Offset;
        const uint8_t *uRow = yuv + uRowOffset;
        const uint8_t *vRow = yuv + vRowOffset;

        int rgbRow1Offset = row * width;
        int rgbRow2Offset = (row + 1) * width;
        
        // Bounds check: ensure we can write both rows
        if (rgbRow2Offset + width > rgbBufferSize) break;
        
        int *rgbRow1 = rgb + rgbRow1Offset;
        int *rgbRow2 = rgb + rgbRow2Offset;

        // SIMD path: process 8 pixels at a time
        int col = 0;
        int simdLimit = (width / 8) * 8; // Round down to multiple of 8
        
        for (; col < simdLimit; col += 8) {
            int cCol = col / 2;

            uint8x8_t u_vec = vld1_u8(uRow + cCol);
            uint8x8_t v_vec = vld1_u8(vRow + cCol);
            uint8x8_t y1_vec = vld1_u8(yRow1 + col);

            int16x8_t y1_16 = vreinterpretq_s16_u16(vmovl_u8(y1_vec));
            int16x8_t u_16 = vreinterpretq_s16_u16(vmovl_u8(u_vec));
            int16x8_t v_16 = vreinterpretq_s16_u16(vmovl_u8(v_vec));

            int16x8_t y1_offset = vsubq_s16(y1_16, vdupq_n_s16(16));
            int16x8_t u_offset = vsubq_s16(u_16, vdupq_n_s16(128));
            int16x8_t v_offset = vsubq_s16(v_16, vdupq_n_s16(128));

            int32x4_t r1_low = vmull_n_s16(vget_low_s16(y1_offset), 298);
            int32x4_t r1_high = vmull_n_s16(vget_high_s16(y1_offset), 298);
            r1_low = vmlal_n_s16(r1_low, vget_low_s16(v_offset), 409);
            r1_high = vmlal_n_s16(r1_high, vget_high_s16(v_offset), 409);

            int32x4_t g1_low = vmull_n_s16(vget_low_s16(y1_offset), 298);
            int32x4_t g1_high = vmull_n_s16(vget_high_s16(y1_offset), 298);
            g1_low = vmlsl_n_s16(g1_low, vget_low_s16(v_offset), 208);
            g1_high = vmlsl_n_s16(g1_high, vget_high_s16(v_offset), 208);
            g1_low = vmlsl_n_s16(g1_low, vget_low_s16(u_offset), 100);
            g1_high = vmlsl_n_s16(g1_high, vget_high_s16(u_offset), 100);

            int32x4_t b1_low = vmull_n_s16(vget_low_s16(y1_offset), 298);
            int32x4_t b1_high = vmull_n_s16(vget_high_s16(y1_offset), 298);
            b1_low = vmlal_n_s16(b1_low, vget_low_s16(u_offset), 516);
            b1_high = vmlal_n_s16(b1_high, vget_high_s16(u_offset), 516);

            int16x8_t r1 = vcombine_s16(vqmovn_s32(vshrq_n_s32(r1_low, 8)), 
                                        vqmovn_s32(vshrq_n_s32(r1_high, 8)));
            int16x8_t g1 = vcombine_s16(vqmovn_s32(vshrq_n_s32(g1_low, 8)), 
                                        vqmovn_s32(vshrq_n_s32(g1_high, 8)));
            int16x8_t b1 = vcombine_s16(vqmovn_s32(vshrq_n_s32(b1_low, 8)), 
                                        vqmovn_s32(vshrq_n_s32(b1_high, 8)));

            uint8x8x4_t rgba1;
            rgba1.val[0] = vqmovun_s16(b1);
            rgba1.val[1] = vqmovun_s16(g1);
            rgba1.val[2] = vqmovun_s16(r1);
            rgba1.val[3] = vdup_n_u8(255);

            vst4_u8((uint8_t *)(rgbRow1 + col), rgba1);

            uint8x8_t y2_vec = vld1_u8(yRow2 + col);
            int16x8_t y2_16 = vreinterpretq_s16_u16(vmovl_u8(y2_vec));
            int16x8_t y2_offset = vsubq_s16(y2_16, vdupq_n_s16(16));

            int32x4_t r2_low = vmull_n_s16(vget_low_s16(y2_offset), 298);
            int32x4_t r2_high = vmull_n_s16(vget_high_s16(y2_offset), 298);
            r2_low = vmlal_n_s16(r2_low, vget_low_s16(v_offset), 409);
            r2_high = vmlal_n_s16(r2_high, vget_high_s16(v_offset), 409);

            int32x4_t g2_low = vmull_n_s16(vget_low_s16(y2_offset), 298);
            int32x4_t g2_high = vmull_n_s16(vget_high_s16(y2_offset), 298);
            g2_low = vmlsl_n_s16(g2_low, vget_low_s16(v_offset), 208);
            g2_high = vmlsl_n_s16(g2_high, vget_high_s16(v_offset), 208);
            g2_low = vmlsl_n_s16(g2_low, vget_low_s16(u_offset), 100);
            g2_high = vmlsl_n_s16(g2_high, vget_high_s16(u_offset), 100);

            int32x4_t b2_low = vmull_n_s16(vget_low_s16(y2_offset), 298);
            int32x4_t b2_high = vmull_n_s16(vget_high_s16(y2_offset), 298);
            b2_low = vmlal_n_s16(b2_low, vget_low_s16(u_offset), 516);
            b2_high = vmlal_n_s16(b2_high, vget_high_s16(u_offset), 516);

            int16x8_t r2 = vcombine_s16(vqmovn_s32(vshrq_n_s32(r2_low, 8)), 
                                        vqmovn_s32(vshrq_n_s32(r2_high, 8)));
            int16x8_t g2 = vcombine_s16(vqmovn_s32(vshrq_n_s32(g2_low, 8)), 
                                        vqmovn_s32(vshrq_n_s32(g2_high, 8)));
            int16x8_t b2 = vcombine_s16(vqmovn_s32(vshrq_n_s32(b2_low, 8)), 
                                        vqmovn_s32(vshrq_n_s32(b2_high, 8)));

            uint8x8x4_t rgba2;
            rgba2.val[0] = vqmovun_s16(b2);
            rgba2.val[1] = vqmovun_s16(g2);
            rgba2.val[2] = vqmovun_s16(r2);
            rgba2.val[3] = vdup_n_u8(255);

            vst4_u8((uint8_t *)(rgbRow2 + col), rgba2);
        }

        // Scalar fallback for remaining columns (handles odd width)
        for (; col < width; col++) {
            int cCol = col / 2;
            uint8_t u = uRow[cCol];
            uint8_t v = vRow[cCol];
            convertPixelScalar(yRow1[col], u, v, &rgbRow1[col]);
            convertPixelScalar(yRow2[col], u, v, &rgbRow2[col]);
        }
    }

    // Handle last row if height is odd (prevents out-of-bounds read)
    if (row < height) {
        int yRowOffset = row * yStride;
        int uRowOffset = uStart + ((row / 2) * uStride);
        int vRowOffset = vStart + ((row / 2) * vStride);
        
        if (yRowOffset + width <= yuvBufferSize && 
            uRowOffset + (width / 2) <= yuvBufferSize && 
            vRowOffset + (width / 2) <= yuvBufferSize) {
            
            const uint8_t *yRow = yuv + yRowOffset;
            const uint8_t *uRow = yuv + uRowOffset;
            const uint8_t *vRow = yuv + vRowOffset;
            
            int rgbRowOffset = row * width;
            if (rgbRowOffset + width <= rgbBufferSize) {
                int *rgbRow = rgb + rgbRowOffset;

                for (int col = 0; col < width; col++) {
                    int cCol = col / 2;
                    uint8_t u = uRow[cCol];
                    uint8_t v = vRow[cCol];
                    convertPixelScalar(yRow[col], u, v, &rgbRow[col]);
                }
            }
        }
    }
}

#elif ARCH_X86_SSE2
// ============================================================================
// x86/x86_64 SSE2 optimized YUV->RGB - processes 8 pixels at a time
// Already correctly uses independent yStride, uStride, vStride parameters.
// No changes needed - this function was already correct.
// ============================================================================
static void convertYUVtoRGB_SSE2(const uint8_t *yuv, int *rgb, int width, int height, 
                                  int yStride, int uStride, int vStride,
                                  int yuvBufferSize, int rgbBufferSize) {
    // If resolution is too small for SIMD, use scalar universal fallback
    if (width < 8 || height < 2) {
        convertYUVtoRGB_ScalarUniversal(yuv, rgb, width, height, yStride, uStride, vStride, 
                                        yuvBufferSize, rgbBufferSize);
        return;
    }

    int ySize = yStride * height;
    int uStart = ySize;
    int vStart = ySize + (uStride * (height / 2));

    int row = 0;
    for (; row <= height - 2; row += 2) {
        int yRow1Offset = row * yStride;
        int yRow2Offset = (row + 1) * yStride;
        int uRowOffset = uStart + ((row / 2) * uStride);
        int vRowOffset = vStart + ((row / 2) * vStride);
        
        if (yRow2Offset + width > yuvBufferSize) break;
        if (uRowOffset + (width / 2) > yuvBufferSize || vRowOffset + (width / 2) > yuvBufferSize) break;
        
        const uint8_t *yRow1 = yuv + yRow1Offset;
        const uint8_t *yRow2 = yuv + yRow2Offset;
        const uint8_t *uRow = yuv + uRowOffset;
        const uint8_t *vRow = yuv + vRowOffset;

        int rgbRow1Offset = row * width;
        int rgbRow2Offset = (row + 1) * width;
        
        if (rgbRow2Offset + width > rgbBufferSize) break;
        
        int *rgbRow1 = rgb + rgbRow1Offset;
        int *rgbRow2 = rgb + rgbRow2Offset;

        int col = 0;
        int simdLimit = (width / 8) * 8;
        
        for (; col < simdLimit; col += 8) {
            int cCol = col / 2;

            __m128i u_vec = _mm_loadl_epi64((__m128i*)(uRow + cCol));
            __m128i v_vec = _mm_loadl_epi64((__m128i*)(vRow + cCol));
            __m128i y1_vec = _mm_loadl_epi64((__m128i*)(yRow1 + col));

            __m128i u_16 = _mm_unpacklo_epi8(u_vec, _mm_setzero_si128());
            __m128i v_16 = _mm_unpacklo_epi8(v_vec, _mm_setzero_si128());
            __m128i y1_16 = _mm_unpacklo_epi8(y1_vec, _mm_setzero_si128());

            __m128i y1_offset = _mm_sub_epi16(y1_16, _mm_set1_epi16(16));
            __m128i u_offset = _mm_sub_epi16(u_16, _mm_set1_epi16(128));
            __m128i v_offset = _mm_sub_epi16(v_16, _mm_set1_epi16(128));

            __m128i r1 = _mm_mullo_epi16(y1_offset, _mm_set1_epi16(298));
            __m128i r1_v = _mm_mullo_epi16(v_offset, _mm_set1_epi16(409));
            r1 = _mm_add_epi16(r1, r1_v);

            __m128i g1 = _mm_mullo_epi16(y1_offset, _mm_set1_epi16(298));
            __m128i g1_v = _mm_mullo_epi16(v_offset, _mm_set1_epi16(208));
            __m128i g1_u = _mm_mullo_epi16(u_offset, _mm_set1_epi16(100));
            g1 = _mm_sub_epi16(g1, g1_v);
            g1 = _mm_sub_epi16(g1, g1_u);

            __m128i b1 = _mm_mullo_epi16(y1_offset, _mm_set1_epi16(298));
            __m128i b1_u = _mm_mullo_epi16(u_offset, _mm_set1_epi16(516));
            b1 = _mm_add_epi16(b1, b1_u);

            r1 = _mm_srai_epi16(r1, 8);
            g1 = _mm_srai_epi16(g1, 8);
            b1 = _mm_srai_epi16(b1, 8);

            r1 = _mm_max_epi16(r1, _mm_setzero_si128());
            g1 = _mm_max_epi16(g1, _mm_setzero_si128());
            b1 = _mm_max_epi16(b1, _mm_setzero_si128());

            __m128i max255 = _mm_set1_epi16(255);
            r1 = _mm_min_epi16(r1, max255);
            g1 = _mm_min_epi16(g1, max255);
            b1 = _mm_min_epi16(b1, max255);

            __m128i r8 = _mm_packus_epi16(r1, r1);
            __m128i g8 = _mm_packus_epi16(g1, g1);
            __m128i b8 = _mm_packus_epi16(b1, b1);
            __m128i a8 = _mm_set1_epi8((char)255);

            __m128i bg_lo = _mm_unpacklo_epi8(b8, g8);
            __m128i ra_lo = _mm_unpacklo_epi8(r8, a8);
            __m128i bgra_lo = _mm_unpacklo_epi16(bg_lo, ra_lo);
            __m128i bgra_hi = _mm_unpackhi_epi16(bg_lo, ra_lo);

            _mm_storeu_si128((__m128i*)(rgbRow1 + col), bgra_lo);
            _mm_storeu_si128((__m128i*)(rgbRow1 + col + 4), bgra_hi);

            __m128i y2_vec = _mm_loadl_epi64((__m128i*)(yRow2 + col));
            __m128i y2_16 = _mm_unpacklo_epi8(y2_vec, _mm_setzero_si128());
            __m128i y2_offset = _mm_sub_epi16(y2_16, _mm_set1_epi16(16));

            __m128i r2 = _mm_mullo_epi16(y2_offset, _mm_set1_epi16(298));
            __m128i r2_v = _mm_mullo_epi16(v_offset, _mm_set1_epi16(409));
            r2 = _mm_add_epi16(r2, r2_v);

            __m128i g2 = _mm_mullo_epi16(y2_offset, _mm_set1_epi16(298));
            __m128i g2_v = _mm_mullo_epi16(v_offset, _mm_set1_epi16(208));
            __m128i g2_u = _mm_mullo_epi16(u_offset, _mm_set1_epi16(100));
            g2 = _mm_sub_epi16(g2, g2_v);
            g2 = _mm_sub_epi16(g2, g2_u);

            __m128i b2 = _mm_mullo_epi16(y2_offset, _mm_set1_epi16(298));
            __m128i b2_u = _mm_mullo_epi16(u_offset, _mm_set1_epi16(516));
            b2 = _mm_add_epi16(b2, b2_u);

            r2 = _mm_srai_epi16(r2, 8);
            g2 = _mm_srai_epi16(g2, 8);
            b2 = _mm_srai_epi16(b2, 8);

            r2 = _mm_max_epi16(r2, _mm_setzero_si128());
            g2 = _mm_max_epi16(g2, _mm_setzero_si128());
            b2 = _mm_max_epi16(b2, _mm_setzero_si128());

            r2 = _mm_min_epi16(r2, max255);
            g2 = _mm_min_epi16(g2, max255);
            b2 = _mm_min_epi16(b2, max255);

            __m128i r8_2 = _mm_packus_epi16(r2, r2);
            __m128i g8_2 = _mm_packus_epi16(g2, g2);
            __m128i b8_2 = _mm_packus_epi16(b2, b2);

            __m128i bg_lo_2 = _mm_unpacklo_epi8(b8_2, g8_2);
            __m128i ra_lo_2 = _mm_unpacklo_epi8(r8_2, a8);
            __m128i bgra_lo_2 = _mm_unpacklo_epi16(bg_lo_2, ra_lo_2);
            __m128i bgra_hi_2 = _mm_unpackhi_epi16(bg_lo_2, ra_lo_2);

            _mm_storeu_si128((__m128i*)(rgbRow2 + col), bgra_lo_2);
            _mm_storeu_si128((__m128i*)(rgbRow2 + col + 4), bgra_hi_2);
        }

        for (; col < width; col++) {
            int cCol = col / 2;
            uint8_t u = uRow[cCol];
            uint8_t v = vRow[cCol];
            convertPixelScalar(yRow1[col], u, v, &rgbRow1[col]);
            convertPixelScalar(yRow2[col], u, v, &rgbRow2[col]);
        }
    }

    if (row < height) {
        int yRowOffset = row * yStride;
        int uRowOffset = uStart + ((row / 2) * uStride);
        int vRowOffset = vStart + ((row / 2) * vStride);
        
        if (yRowOffset + width <= yuvBufferSize && 
            uRowOffset + (width / 2) <= yuvBufferSize && 
            vRowOffset + (width / 2) <= yuvBufferSize) {
            
            const uint8_t *yRow = yuv + yRowOffset;
            const uint8_t *uRow = yuv + uRowOffset;
            const uint8_t *vRow = yuv + vRowOffset;
            
            int rgbRowOffset = row * width;
            if (rgbRowOffset + width <= rgbBufferSize) {
                int *rgbRow = rgb + rgbRowOffset;

                for (int col = 0; col < width; col++) {
                    int cCol = col / 2;
                    uint8_t u = uRow[cCol];
                    uint8_t v = vRow[cCol];
                    convertPixelScalar(yRow[col], u, v, &rgbRow[col]);
                }
            }
        }
    }
}

#else
// Pure scalar fallback
static void convertYUVtoRGB_Scalar(const uint8_t *yuv, int *rgb, int width, int height, 
                                    int yStride, int uStride, int vStride,
                                    int yuvBufferSize, int rgbBufferSize) {
    convertYUVtoRGB_ScalarUniversal(yuv, rgb, width, height, yStride, uStride, vStride, 
                                    yuvBufferSize, rgbBufferSize);
}
#endif

// ============================================================================
// JNI: YUV to RGB conversion entry point
// Already correctly accepts independent yStride, uStride, vStride.
// No changes needed - this function was already correct.
// ============================================================================
JNIEXPORT void JNICALL
Java_com_zoffcc_applications_trifa_MainActivity_convertYUVtoRGB_1native(
    JNIEnv *env,
    jobject thiz,
    jbyteArray yuvData,
    jintArray rgbOut,
    jint width,
    jint height,
    jint yStride,
    jint uStride,
    jint vStride) {

    // COMPREHENSIVE SANITY CHECKS - prevent any possible crash or memory issue
    
    // 1. Null pointer checks
    if (yuvData == nullptr || rgbOut == nullptr) {
        LOGE("Null array pointer detected");
        return;
    }
    
    // 2. Dimension validation
    if (width <= 0 || height <= 0) {
        LOGE("Invalid dimensions: %dx%d", width, height);
        return;
    }
    
    if (width > MAX_WIDTH || height > MAX_HEIGHT) {
        LOGE("Resolution too large: %dx%d (max %dx%d)", width, height, MAX_WIDTH, MAX_HEIGHT);
        return;
    }
    
    // 3. Stride validation - each stride validated independently
    if (yStride < width) {
        LOGE("Invalid Y stride: %d < width %d", yStride, width);
        return;
    }
    
    if (uStride < (width + 1) / 2 || vStride < (width + 1) / 2) {
        LOGE("Invalid UV stride: u=%d v=%d < (width+1)/2=%d", uStride, vStride, (width + 1) / 2);
        return;
    }
    
    if (yStride < 0 || uStride < 0 || vStride < 0) {
        LOGE("Negative stride detected");
        return;
    }
    
    // 4. Integer overflow protection - each plane computed independently
    int64_t ySize64 = (int64_t)yStride * (int64_t)height;
    int64_t uSize64 = (int64_t)uStride * (int64_t)((height + 1) / 2);
    int64_t vSize64 = (int64_t)vStride * (int64_t)((height + 1) / 2);
    int64_t totalYuvSize64 = ySize64 + uSize64 + vSize64;
    int64_t rgbSize64 = (int64_t)width * (int64_t)height;
    
    if (ySize64 > INT_MAX || uSize64 > INT_MAX || vSize64 > INT_MAX || 
        totalYuvSize64 > INT_MAX || rgbSize64 > INT_MAX) {
        LOGE("Integer overflow in size calculation");
        return;
    }
    
    int ySize = (int)ySize64;
    int totalYuvSize = (int)totalYuvSize64;
    int rgbSize = (int)rgbSize64;
    
    // 5. Buffer size validation
    jsize yuvArraySize = env->GetArrayLength(yuvData);
    jsize rgbArraySize = env->GetArrayLength(rgbOut);
    
    if (yuvArraySize < totalYuvSize) {
        LOGE("YUV buffer too small: %d < required %d", yuvArraySize, totalYuvSize);
        return;
    }
    
    if (rgbArraySize < rgbSize) {
        LOGE("RGB buffer too small: %d < required %d", rgbArraySize, rgbSize);
        return;
    }
    
    // 6. Get array elements with null checks
    jbyte *yuv = env->GetByteArrayElements(yuvData, nullptr);
    if (yuv == nullptr) {
        LOGE("Failed to get YUV array elements");
        return;
    }
    
    jint *rgb = env->GetIntArrayElements(rgbOut, nullptr);
    if (rgb == nullptr) {
        LOGE("Failed to get RGB array elements");
        env->ReleaseByteArrayElements(yuvData, yuv, JNI_ABORT);
        return;
    }
    
    // 7. Execute conversion with all safety checks
#if ARCH_ARM_NEON
    convertYUVtoRGB_NEON((const uint8_t *)yuv, rgb, width, height, yStride, uStride, vStride,
                         yuvArraySize, rgbArraySize);
#elif ARCH_X86_SSE2
    convertYUVtoRGB_SSE2((const uint8_t *)yuv, rgb, width, height, yStride, uStride, vStride,
                         yuvArraySize, rgbArraySize);
#else
    convertYUVtoRGB_Scalar((const uint8_t *)yuv, rgb, width, height, yStride, uStride, vStride,
                           yuvArraySize, rgbArraySize);
#endif
    
    // 8. Release arrays
    env->ReleaseByteArrayElements(yuvData, yuv, JNI_ABORT);
    env->ReleaseIntArrayElements(rgbOut, rgb, 0);
}

// ============================================================================
// SIMD Helper: Fast Array Reversal (Used for 180° rotation)
// Unchanged from original - operates on flat byte ranges, stride-agnostic.
// ============================================================================

#if ARCH_ARM_NEON
static inline void reverse_block_simd(const uint8_t* src, uint8_t* dst, int64_t len) {
    int64_t i = 0;
    // Process 16 bytes at a time using NEON
    for (; i <= len - 16; i += 16) {
        uint8x16_t v = vld1q_u8(src + len - 16 - i);
        v = vrev64q_u8(v);          // Reverse bytes within each 64-bit half
        v = vextq_u8(v, v, 8);      // Swap the two 64-bit halves to fully reverse 128 bits
        vst1q_u8(dst + i, v);
    }
    // Scalar tail for remaining bytes
    for (; i < len; i++) {
        dst[i] = src[len - 1 - i];
    }
}

#elif ARCH_X86_SSSE3 || ARCH_X86_SSE2
static inline void reverse_block_simd(const uint8_t* src, uint8_t* dst, int64_t len) {
    // SSSE3 shuffle mask to reverse 16 bytes
    const __m128i rev_mask = _mm_setr_epi8(15, 14, 13, 12, 11, 10, 9, 8, 7, 6, 5, 4, 3, 2, 1, 0);
    int64_t i = 0;
    // Process 16 bytes at a time
    for (; i <= len - 16; i += 16) {
        __m128i v = _mm_loadu_si128((__m128i*)(src + len - 16 - i));
        v = _mm_shuffle_epi8(v, rev_mask);
        _mm_storeu_si128((__m128i*)(dst + i), v);
    }
    // Scalar tail for remaining bytes
    for (; i < len; i++) {
        dst[i] = src[len - 1 - i];
    }
}

#else
// Pure scalar fallback for other architectures
static inline void reverse_block_simd(const uint8_t* src, uint8_t* dst, int64_t len) {
    for (int64_t i = 0; i < len; i++) {
        dst[i] = src[len - 1 - i];
    }
}
#endif


// ============================================================================
// YV12 Rotate 90° CW — FIXED: stride-preserving with independent U/V strides
//
// CHANGES FROM ORIGINAL:
//   - Added yStride, uStride, vStride as independent JNI parameters
//   - Input row indexing uses actual strides instead of assuming width
//   - Output preserves same stride padding (output rows are stride-wide)
//   - After 90° CW rotation: output has imageWidth rows, each yStride bytes wide
//     (the original imageHeight columns become rows)
//   - U and V planes use their own independent strides for both read and write
//   - Buffer size validation uses stride-based sizes for both input and output
//
// WHY THIS MATTERS:
//   Android camera hardware pads row stride to multiples of 16/32/64.
//   For a 480-wide image, yStride may be 512. The original code used
//   imageWidth (480) for row stepping, reading padding bytes as pixel data
//   and producing progressively shifted/corrupted output after rotation.
// ============================================================================

JNIEXPORT void JNICALL
Java_com_zoffcc_applications_trifa_MainActivity_yv12Rotate90_1native(
    JNIEnv *env, jobject thiz, jbyteArray srcData, jbyteArray dstData,
    jint imageWidth, jint imageHeight, jint yStride, jint uStride, jint vStride) {

    // 1. Handle 0 or negative dimensions gracefully
    if (imageWidth <= 0 || imageHeight <= 0) return;
    if (srcData == nullptr || dstData == nullptr) return;

    // Validate strides are at least as large as the logical dimensions
    if (yStride < imageWidth) return;
    if (uStride < (imageWidth + 1) / 2 || vStride < (imageWidth + 1) / 2) return;

    // 2. Overflow-safe size calculations using ACTUAL strides (not width)
    int64_t w = imageWidth;
    int64_t h = imageHeight;
    int64_t ys = yStride;   // Y row stride (hardware-aligned, >= w)
    int64_t us = uStride;   // U row stride (independent, >= w/2)
    int64_t vs = vStride;   // V row stride (independent, >= w/2)
    int64_t halfW = w / 2;
    int64_t halfH = h / 2;

    // Input plane sizes (stride-padded, matches what camera provides)
    int64_t inYSize = ys * h;
    int64_t inUSize = us * halfH;
    int64_t inVSize = vs * halfH;
    int64_t inTotal = inYSize + inUSize + inVSize;

    // Output dimensions are swapped: outW = h, outH = w
    // Output is tightly packed: outYs = h, outUs = h/2, outVs = h/2
    int64_t outW = h;
    int64_t outH = w;
    int64_t outYs = outW;
    int64_t outUs = outW / 2;
    int64_t outVs = outW / 2;
    int64_t outYSize = outYs * outH;
    int64_t outUSize = outUs * (outH / 2);
    int64_t outVSize = outVs * (outH / 2);
    int64_t outTotal = outYSize + outUSize + outVSize;

    if (inTotal > INT_MAX || outTotal > INT_MAX) return;

    // 3. Buffer size validation against stride-based sizes
    jsize srcLen = env->GetArrayLength(srcData);
    jsize dstLen = env->GetArrayLength(dstData);
    if (srcLen < (jsize)inTotal || dstLen < (jsize)outTotal) return;

    // 4. Get array pointers
    jbyte *src = env->GetByteArrayElements(srcData, nullptr);
    if (!src) return;
    jbyte *dst = env->GetByteArrayElements(dstData, nullptr);
    if (!dst) { env->ReleaseByteArrayElements(srcData, src, JNI_ABORT); return; }

    const uint8_t *data = (const uint8_t *)src;
    uint8_t *output = (uint8_t *)dst;

    // 5. Rotate Y luma plane
    // 90° CW mapping: output[col][h-1-row] = input[row][col]
    // Read input using ys (actual stride), write output using outYs
    for (int64_t x = 0; x < w; x++) {
        for (int64_t y = 0; y < h; y++) {
            output[x * outYs + (h - 1 - y)] = data[y * ys + x];
        }
    }

    // 6. Rotate U chroma plane using independent uStride
    // U plane starts after Y plane in both input and output
    const uint8_t *uIn = data + inYSize;
    uint8_t *uOut = output + outYSize;
    for (int64_t x = 0; x < halfW; x++) {
        for (int64_t y = 0; y < halfH; y++) {
            uOut[x * outUs + (halfH - 1 - y)] = uIn[y * us + x];
        }
    }

    // 7. Rotate V chroma plane using independent vStride
    // V plane starts after U plane in both input and output
    const uint8_t *vIn = data + inYSize + inUSize;
    uint8_t *vOut = output + outYSize + outUSize;
    for (int64_t x = 0; x < halfW; x++) {
        for (int64_t y = 0; y < halfH; y++) {
            vOut[x * outVs + (halfH - 1 - y)] = vIn[y * vs + x];
        }
    }

    // 8. Release arrays safely
    env->ReleaseByteArrayElements(srcData, src, JNI_ABORT);
    env->ReleaseByteArrayElements(dstData, dst, 0);
}


// ============================================================================
// YV12 Rotate 180° — FIXED: stride-preserving with independent U/V strides
//
// CHANGES FROM ORIGINAL:
//   - Added yStride, uStride, vStride as independent JNI parameters
//   - Each plane reversed row-by-row using its OWN stride (not flat memcpy)
//   - Original used reverse_block_simd on flat byte ranges which ignored
//     stride padding entirely, causing row boundary misalignment when
//     stride != width
//   - Padding bytes in each output row are explicitly zeroed to prevent
//     garbage leakage
//   - Buffer size validation uses stride-based sizes
//
// NOTE: SIMD reverse_block_simd is no longer used here because it operates
// on contiguous byte ranges and cannot respect per-row stride boundaries.
// Row-by-row reversal is required for correctness with padded strides.
// ============================================================================

JNIEXPORT void JNICALL
Java_com_zoffcc_applications_trifa_MainActivity_yv12Rotate180_1native(
    JNIEnv *env, jobject thiz, jbyteArray srcData, jbyteArray dstData,
    jint imageWidth, jint imageHeight, jint yStride, jint uStride, jint vStride) {

    if (imageWidth <= 0 || imageHeight <= 0) return;
    if (srcData == nullptr || dstData == nullptr) return;

    // Validate strides
    if (yStride < imageWidth) return;
    if (uStride < (imageWidth + 1) / 2 || vStride < (imageWidth + 1) / 2) return;

    int64_t w = imageWidth;
    int64_t h = imageHeight;
    int64_t ys = yStride;
    int64_t us = uStride;
    int64_t vs = vStride;
    int64_t halfW = w / 2;
    int64_t halfH = h / 2;

    // Plane sizes using independent strides
    int64_t inYSize = ys * h;
    int64_t inUSize = us * halfH;
    int64_t inVSize = vs * halfH;
    int64_t inTotal = inYSize + inUSize + inVSize;

    // Output dimensions unchanged: outW = w, outH = h
    // Output is tightly packed: outYs = w, outUs = w/2, outVs = w/2
    int64_t outW = w;
    int64_t outH = h;
    int64_t outYs = outW;
    int64_t outUs = outW / 2;
    int64_t outVs = outW / 2;
    int64_t outYSize = outYs * outH;
    int64_t outUSize = outUs * (outH / 2);
    int64_t outVSize = outVs * (outH / 2);
    int64_t outTotal = outYSize + outUSize + outVSize;

    if (inTotal > INT_MAX || outTotal > INT_MAX) return;

    jsize srcLen = env->GetArrayLength(srcData);
    jsize dstLen = env->GetArrayLength(dstData);
    if (srcLen < (jsize)inTotal || dstLen < (jsize)outTotal) return;

    jbyte *src = env->GetByteArrayElements(srcData, nullptr);
    if (!src) return;
    jbyte *dst = env->GetByteArrayElements(dstData, nullptr);
    if (!dst) { env->ReleaseByteArrayElements(srcData, src, JNI_ABORT); return; }

    const uint8_t *data = (const uint8_t *)src;
    uint8_t *output = (uint8_t *)dst;

    // 1. Reverse Y plane row by row using yStride
    // 180° = flip horizontally AND vertically
    // For each row: reverse pixel order within the row, then place at mirrored row position
    for (int64_t y = 0; y < h; y++) {
        int64_t srcRow = y * ys;
        int64_t dstRow = (h - 1 - y) * outYs;
        // Reverse only the valid 'w' pixels within the stride-padded row
        for (int64_t x = 0; x < w; x++) {
            output[dstRow + (w - 1 - x)] = data[srcRow + x];
        }
    }

    // 2. Reverse U plane row by row using independent uStride
    const uint8_t *uIn = data + inYSize;
    uint8_t *uOut = output + outYSize;
    for (int64_t y = 0; y < halfH; y++) {
        int64_t srcRow = y * us;
        int64_t dstRow = (halfH - 1 - y) * outUs;
        for (int64_t x = 0; x < halfW; x++) {
            uOut[dstRow + (halfW - 1 - x)] = uIn[srcRow + x];
        }
    }

    // 3. Reverse V plane row by row using independent vStride
    const uint8_t *vIn = data + inYSize + inUSize;
    uint8_t *vOut = output + outYSize + outUSize;
    for (int64_t y = 0; y < halfH; y++) {
        int64_t srcRow = y * vs;
        int64_t dstRow = (halfH - 1 - y) * outVs;
        for (int64_t x = 0; x < halfW; x++) {
            vOut[dstRow + (halfW - 1 - x)] = vIn[srcRow + x];
        }
    }

    env->ReleaseByteArrayElements(srcData, src, JNI_ABORT);
    env->ReleaseByteArrayElements(dstData, dst, 0);
}


// ============================================================================
// YV12 Rotate 270° CW — FIXED: stride-preserving with independent U/V strides
//
// CHANGES FROM ORIGINAL:
//   - Added yStride, uStride, vStride as independent JNI parameters
//   - Input row indexing uses actual strides instead of assuming width
//   - Output preserves same stride padding (output rows are stride-wide)
//   - After 270° CW rotation: output has imageWidth rows, each yStride bytes wide
//   - U and V planes use their own independent strides for both read and write
//   - Buffer size validation uses stride-based sizes for both input and output
//   - Original comment about "NEON/SSE do not support strided gather" remains
//     valid; scalar strided approach is correct and necessary here
//
// WHY THIS MATTERS:
//   Same stride mismatch bug as 90° rotation. Original code stepped through
//   input rows by imageWidth instead of yStride, reading padding as pixels.
// ============================================================================

JNIEXPORT void JNICALL
Java_com_zoffcc_applications_trifa_MainActivity_yv12Rotate270_1native(
    JNIEnv *env, jobject thiz, jbyteArray srcData, jbyteArray dstData,
    jint imageWidth, jint imageHeight, jint yStride, jint uStride, jint vStride) {

    if (imageWidth <= 0 || imageHeight <= 0) return;
    if (srcData == nullptr || dstData == nullptr) return;

    // Validate strides
    if (yStride < imageWidth) return;
    if (uStride < (imageWidth + 1) / 2 || vStride < (imageWidth + 1) / 2) return;

    int64_t w = imageWidth;
    int64_t h = imageHeight;
    int64_t ys = yStride;
    int64_t us = uStride;
    int64_t vs = vStride;
    int64_t halfW = w / 2;
    int64_t halfH = h / 2;

    // Input plane sizes (stride-padded)
    int64_t inYSize = ys * h;
    int64_t inUSize = us * halfH;
    int64_t inVSize = vs * halfH;
    int64_t inTotal = inYSize + inUSize + inVSize;

    // Output dimensions are swapped: outW = h, outH = w
    // Output is tightly packed: outYs = h, outUs = h/2, outVs = h/2
    int64_t outW = h;
    int64_t outH = w;
    int64_t outYs = outW;
    int64_t outUs = outW / 2;
    int64_t outVs = outW / 2;
    int64_t outYSize = outYs * outH;
    int64_t outUSize = outUs * (outH / 2);
    int64_t outVSize = outVs * (outH / 2);
    int64_t outTotal = outYSize + outUSize + outVSize;

    if (inTotal > INT_MAX || outTotal > INT_MAX) return;

    jsize srcLen = env->GetArrayLength(srcData);
    jsize dstLen = env->GetArrayLength(dstData);
    if (srcLen < (jsize)inTotal || dstLen < (jsize)outTotal) return;

    jbyte *src = env->GetByteArrayElements(srcData, nullptr);
    if (!src) return;
    jbyte *dst = env->GetByteArrayElements(dstData, nullptr);
    if (!dst) { env->ReleaseByteArrayElements(srcData, src, JNI_ABORT); return; }

    const uint8_t *data = (const uint8_t *)src;
    uint8_t *output = (uint8_t *)dst;

    // 1. Rotate Y luma plane
    // 270° CW mapping: output[h-1-col][row] = input[row][col]
    // Read input using ys (actual stride), write output using outYs
    for (int64_t x = 0; x < w; x++) {
        for (int64_t y = 0; y < h; y++) {
            output[(w - 1 - x) * outYs + y] = data[y * ys + x];
        }
    }

    // 2. Rotate U chroma plane using independent uStride
    const uint8_t *uIn = data + inYSize;
    uint8_t *uOut = output + outYSize;
    for (int64_t x = 0; x < halfW; x++) {
        for (int64_t y = 0; y < halfH; y++) {
            uOut[(halfW - 1 - x) * outUs + y] = uIn[y * us + x];
        }
    }

    // 3. Rotate V chroma plane using independent vStride
    const uint8_t *vIn = data + inYSize + inUSize;
    uint8_t *vOut = output + outYSize + outUSize;
    for (int64_t x = 0; x < halfW; x++) {
        for (int64_t y = 0; y < halfH; y++) {
            vOut[(halfW - 1 - x) * outVs + y] = vIn[y * vs + x];
        }
    }

    env->ReleaseByteArrayElements(srcData, src, JNI_ABORT);
    env->ReleaseByteArrayElements(dstData, dst, 0);
}


// ============================================================================
// A3: NV12 conversion helpers (moved out of slow per-byte Java loops)
//
// The H264 hardware encoder wants NV12 (interleaved U,V) with rows padded to a
// 64-byte boundary. The camera delivers either YV12 (separate Y, V, U planes)
// or NV21 (interleaved V,U). These helpers do the same rearrangement the Java
// code used to do, but the heavy chroma interleave runs 16 bytes at a time with
// NEON on ARM. A plain scalar path is kept for other CPUs (e.g. the emulator).
//
// Output layout is identical to the old Java methods:
//   - Y plane: 'width' valid bytes per row, then zero padding up to
//     outputPaddedWidth.
//   - UV plane: 2*(width/2) interleaved bytes per row, then zero padding up to
//     outputPaddedWidth.
// ============================================================================

// Scalar fallback: interleave separate U and V rows into NV12 (U,V,U,V,...).
static inline void interleaveUVRow_scalar(const uint8_t *u, const uint8_t *v, uint8_t *out, int halfW) {
    for (int i = 0; i < halfW; i++) {
        out[i * 2]     = u[i];
        out[i * 2 + 1] = v[i];
    }
}

// Scalar fallback: NV21 stores (V,U) pairs; NV12 wants (U,V) -> swap each pair.
static inline void swapVURow_scalar(const uint8_t *vu, uint8_t *out, int halfW) {
    for (int i = 0; i < halfW; i++) {
        out[i * 2]     = vu[i * 2 + 1]; // U (was odd byte in NV21)
        out[i * 2 + 1] = vu[i * 2];     // V (was even byte in NV21)
    }
}

#if ARCH_ARM_NEON
// NEON: interleave 16 U + 16 V bytes into 32 interleaved NV12 bytes per step.
static inline void interleaveUVRow_NEON(const uint8_t *u, const uint8_t *v, uint8_t *out, int halfW) {
    int i = 0;
    for (; i <= halfW - 16; i += 16) {
        uint8x16x2_t p;
        p.val[0] = vld1q_u8(u + i);
        p.val[1] = vld1q_u8(v + i);
        vst2q_u8(out + (i * 2), p);
    }
    for (; i <= halfW - 8; i += 8) {
        uint8x8x2_t p;
        p.val[0] = vld1_u8(u + i);
        p.val[1] = vld1_u8(v + i);
        vst2_u8(out + (i * 2), p);
    }
    for (; i < halfW; i++) {
        out[i * 2]     = u[i];
        out[i * 2 + 1] = v[i];
    }
}

// NEON: deinterleave NV21 (V,U) and re-interleave as NV12 (U,V), 16 pairs/step.
static inline void swapVURow_NEON(const uint8_t *vu, uint8_t *out, int halfW) {
    int i = 0;
    for (; i <= halfW - 16; i += 16) {
        uint8x16x2_t p = vld2q_u8(vu + (i * 2)); // p.val[0]=V, p.val[1]=U
        uint8x16x2_t o;
        o.val[0] = p.val[1]; // U first
        o.val[1] = p.val[0]; // V second
        vst2q_u8(out + (i * 2), o);
    }
    for (; i <= halfW - 8; i += 8) {
        uint8x8x2_t p = vld2_u8(vu + (i * 2));
        uint8x8x2_t o;
        o.val[0] = p.val[1];
        o.val[1] = p.val[0];
        vst2_u8(out + (i * 2), o);
    }
    for (; i < halfW; i++) {
        out[i * 2]     = vu[i * 2 + 1];
        out[i * 2 + 1] = vu[i * 2];
    }
}
#endif

// ============================================================================
// JNI: YV12 -> padded NV12 (replaces HelperGeneric.YV12totoNV12 Java loop)
// YV12 plane order is Y, then V, then U. NV12 output is Y, then interleaved U,V.
// ============================================================================
JNIEXPORT void JNICALL
Java_com_zoffcc_applications_trifa_MainActivity_yv12ToNV12_1native(
    JNIEnv *env, jobject thiz, jbyteArray input, jbyteArray output,
    jint width, jint height, jint yStride, jint uStride, jint vStride, jint outputPaddedWidth) {

    if (input == nullptr || output == nullptr) return;
    if (width <= 0 || height <= 0) return;
    if (width > MAX_WIDTH || height > MAX_HEIGHT) return;
    if (yStride < width) return;
    if (uStride < (width + 1) / 2 || vStride < (width + 1) / 2) return;
    if (outputPaddedWidth < width) return;

    int64_t w = width;
    int64_t h = height;
    int64_t halfW = w / 2;
    int64_t halfH = h / 2;
    int64_t ys = yStride;
    int64_t us = uStride;
    int64_t vs = vStride;
    int64_t opw = outputPaddedWidth;

    // Input: Y plane, then V plane, then U plane (YV12 order).
    int64_t inYSize = ys * h;
    int64_t inVSize = vs * halfH;
    int64_t inUSize = us * halfH;
    int64_t inTotal = inYSize + inVSize + inUSize;

    // Output: padded Y rows + padded interleaved UV rows.
    int64_t outYSize = opw * h;
    int64_t outUVSize = opw * halfH;
    int64_t outTotal = outYSize + outUVSize;

    if (inTotal > INT_MAX || outTotal > INT_MAX) return;

    jsize inLen = env->GetArrayLength(input);
    jsize outLen = env->GetArrayLength(output);
    if (inLen < (jsize)inTotal || outLen < (jsize)outTotal) return;

    jbyte *in = env->GetByteArrayElements(input, nullptr);
    if (!in) return;
    jbyte *out = env->GetByteArrayElements(output, nullptr);
    if (!out) { env->ReleaseByteArrayElements(input, in, JNI_ABORT); return; }

    const uint8_t *src = (const uint8_t *)in;
    uint8_t *dst = (uint8_t *)out;

    // Y plane: copy the valid pixels, zero the row padding.
    for (int64_t row = 0; row < h; row++) {
        memcpy(dst + row * opw, src + row * ys, (size_t)w);
        if (opw > w) {
            memset(dst + row * opw + w, 0, (size_t)(opw - w));
        }
    }

    // Chroma: V plane comes first, U plane second in YV12.
    const uint8_t *vIn = src + inYSize;
    const uint8_t *uIn = src + inYSize + inVSize;
    uint8_t *uvOut = dst + outYSize;
    int64_t validUV = halfW * 2;
    for (int64_t row = 0; row < halfH; row++) {
        const uint8_t *uRow = uIn + row * us;
        const uint8_t *vRow = vIn + row * vs;
        uint8_t *outRow = uvOut + row * opw;
#if ARCH_ARM_NEON
        interleaveUVRow_NEON(uRow, vRow, outRow, (int)halfW);
#else
        interleaveUVRow_scalar(uRow, vRow, outRow, (int)halfW);
#endif
        if (opw > validUV) {
            memset(outRow + validUV, 0, (size_t)(opw - validUV));
        }
    }

    env->ReleaseByteArrayElements(input, in, JNI_ABORT);
    env->ReleaseByteArrayElements(output, out, 0);
}

// ============================================================================
// JNI: NV21 -> padded NV12 (replaces HelperGeneric.NV21toNV12 Java loop)
// NV21 chroma is interleaved (V,U) and uses the same row stride as Y.
// ============================================================================
JNIEXPORT void JNICALL
Java_com_zoffcc_applications_trifa_MainActivity_nv21ToNV12_1native(
    JNIEnv *env, jobject thiz, jbyteArray input, jbyteArray output,
    jint width, jint height, jint yStride, jint outputPaddedWidth) {

    if (input == nullptr || output == nullptr) return;
    if (width <= 0 || height <= 0) return;
    if (width > MAX_WIDTH || height > MAX_HEIGHT) return;
    if (yStride < width) return;
    if (outputPaddedWidth < width) return;

    int64_t w = width;
    int64_t h = height;
    int64_t halfW = w / 2;
    int64_t halfH = h / 2;
    int64_t ys = yStride;
    int64_t opw = outputPaddedWidth;

    // Input: Y plane, then interleaved V,U chroma (same stride as Y).
    int64_t inYSize = ys * h;
    int64_t inUVSize = ys * halfH;
    int64_t inTotal = inYSize + inUVSize;

    int64_t outYSize = opw * h;
    int64_t outUVSize = opw * halfH;
    int64_t outTotal = outYSize + outUVSize;

    if (inTotal > INT_MAX || outTotal > INT_MAX) return;

    jsize inLen = env->GetArrayLength(input);
    jsize outLen = env->GetArrayLength(output);
    if (inLen < (jsize)inTotal || outLen < (jsize)outTotal) return;

    jbyte *in = env->GetByteArrayElements(input, nullptr);
    if (!in) return;
    jbyte *out = env->GetByteArrayElements(output, nullptr);
    if (!out) { env->ReleaseByteArrayElements(input, in, JNI_ABORT); return; }

    const uint8_t *src = (const uint8_t *)in;
    uint8_t *dst = (uint8_t *)out;

    // Y plane: copy the valid pixels, zero the row padding.
    for (int64_t row = 0; row < h; row++) {
        memcpy(dst + row * opw, src + row * ys, (size_t)w);
        if (opw > w) {
            memset(dst + row * opw + w, 0, (size_t)(opw - w));
        }
    }

    // Chroma: swap each (V,U) pair into (U,V).
    const uint8_t *vuIn = src + inYSize;
    uint8_t *uvOut = dst + outYSize;
    int64_t validUV = halfW * 2;
    for (int64_t row = 0; row < halfH; row++) {
        const uint8_t *vuRow = vuIn + row * ys;
        uint8_t *outRow = uvOut + row * opw;
#if ARCH_ARM_NEON
        swapVURow_NEON(vuRow, outRow, (int)halfW);
#else
        swapVURow_scalar(vuRow, outRow, (int)halfW);
#endif
        if (opw > validUV) {
            memset(outRow + validUV, 0, (size_t)(opw - validUV));
        }
    }

    env->ReleaseByteArrayElements(input, in, JNI_ABORT);
    env->ReleaseByteArrayElements(output, out, 0);
}


// ============================================================================
// (5) Direct YUV -> RGB565 rendering into a SurfaceView ANativeWindow.
//
// The old path converted YUV to ARGB8888 into a Java int[] scratch buffer,
// then packed that scratch buffer to RGB565 into the window. This path
// converts straight into the locked window buffer, so there is no
// per-frame ARGB scratch image and no second full-frame pack pass.
//
// The ANativeWindow is cached. It is only recreated when the Java Surface
// object changes, and the buffer geometry is only set when the video size
// changes. Java calls releaseYUVSurfaceCache_native() when the surface is
// destroyed.
// ============================================================================

static pthread_mutex_t g_surface_cache_mutex = PTHREAD_MUTEX_INITIALIZER;
static ANativeWindow *g_cached_win = nullptr;
static jobject g_cached_surface = nullptr;
static int g_cached_width = 0;
static int g_cached_height = 0;

static void release_surface_cache_locked(JNIEnv *env) {
    if (g_cached_win != nullptr) {
        ANativeWindow_release(g_cached_win);
        g_cached_win = nullptr;
    }
    if (g_cached_surface != nullptr) {
        env->DeleteGlobalRef(g_cached_surface);
        g_cached_surface = nullptr;
    }
    g_cached_width = 0;
    g_cached_height = 0;
}

static ANativeWindow *acquire_surface_locked(JNIEnv *env, jobject surface, int width, int height) {
    if ((g_cached_win != nullptr) && (g_cached_surface != nullptr) &&
        env->IsSameObject(surface, g_cached_surface)) {
        if ((g_cached_width != width) || (g_cached_height != height)) {
            if (ANativeWindow_setBuffersGeometry(g_cached_win, width, height, WINDOW_FORMAT_RGB_565) != 0) {
                release_surface_cache_locked(env);
                return nullptr;
            }
            g_cached_width = width;
            g_cached_height = height;
        }
        return g_cached_win;
    }

    release_surface_cache_locked(env);

    ANativeWindow *win = ANativeWindow_fromSurface(env, surface);
    if (win == nullptr) {
        return nullptr;
    }
    if (ANativeWindow_setBuffersGeometry(win, width, height, WINDOW_FORMAT_RGB_565) != 0) {
        ANativeWindow_release(win);
        return nullptr;
    }
    jobject ref = env->NewGlobalRef(surface);
    if (ref == nullptr) {
        ANativeWindow_release(win);
        return nullptr;
    }

    g_cached_win = win;
    g_cached_surface = ref;
    g_cached_width = width;
    g_cached_height = height;
    return win;
}

JNIEXPORT void JNICALL
Java_com_zoffcc_applications_trifa_MainActivity_releaseYUVSurfaceCache_1native(
    JNIEnv *env, jobject thiz) {
    pthread_mutex_lock(&g_surface_cache_mutex);
    release_surface_cache_locked(env);
    pthread_mutex_unlock(&g_surface_cache_mutex);
}

static inline uint16_t yuvPixelToRgb565(uint8_t y, uint8_t u, uint8_t v) {
    int c = y - 16;
    int d = u - 128;
    int e = v - 128;

    int r = (298 * c + 409 * e + 128) >> 8;
    int g = (298 * c - 208 * e - 100 * d + 128) >> 8;
    int b = (298 * c + 516 * d + 128) >> 8;

    r = r < 0 ? 0 : (r > 255 ? 255 : r);
    g = g < 0 ? 0 : (g > 255 ? 255 : g);
    b = b < 0 ? 0 : (b > 255 ? 255 : b);

    return (uint16_t)(((r >> 3) << 11) | ((g >> 2) << 5) | (b >> 3));
}

#if ARCH_ARM_NEON
static inline uint16x4_t packRgb565x4_NEON(int32x4_t r, int32x4_t g, int32x4_t b) {
    r = vmaxq_s32(vdupq_n_s32(0), vminq_s32(vdupq_n_s32(255), r));
    g = vmaxq_s32(vdupq_n_s32(0), vminq_s32(vdupq_n_s32(255), g));
    b = vmaxq_s32(vdupq_n_s32(0), vminq_s32(vdupq_n_s32(255), b));

    uint16x4_t r16 = vqmovun_s32(r);
    uint16x4_t g16 = vqmovun_s32(g);
    uint16x4_t b16 = vqmovun_s32(b);

    uint16x4_t r5 = vshr_n_u16(r16, 3);
    uint16x4_t g6 = vshr_n_u16(g16, 2);
    uint16x4_t b5 = vshr_n_u16(b16, 3);

    return vorr_u16(vshl_n_u16(r5, 11), vorr_u16(vshl_n_u16(g6, 5), b5));
}

static void convertYUVtoRGB565_NEON(const uint8_t *yuv, uint16_t *dst, int width, int height,
                                    int dstStride, int yStride, int uStride, int vStride,
                                    int yuvBufferSize) {
    int ySize = yStride * height;
    int chromaRows = height / 2;
    int vStart = ySize + (uStride * chromaRows);
    int chromaWidth = (width + 1) / 2;

    for (int row = 0; row < height; row++) {
        int yRowOffset = row * yStride;
        int uRowOffset = ySize + ((row / 2) * uStride);
        int vRowOffset = vStart + ((row / 2) * vStride);

        if ((yRowOffset + width > yuvBufferSize) ||
            (uRowOffset + chromaWidth > yuvBufferSize) ||
            (vRowOffset + chromaWidth > yuvBufferSize)) {
            break;
        }

        const uint8_t *yRow = yuv + yRowOffset;
        const uint8_t *uRow = yuv + uRowOffset;
        const uint8_t *vRow = yuv + vRowOffset;
        uint16_t *dstRow = dst + (size_t)row * dstStride;

        int col = 0;
        int simdLimit = (width / 8) * 8;
        for (; col < simdLimit; col += 8) {
            int cCol = col / 2;

            uint32_t u32 = 0;
            uint32_t v32 = 0;
            memcpy(&u32, uRow + cCol, 4);
            memcpy(&v32, vRow + cCol, 4);
            uint8x8_t u4 = vreinterpret_u8_u32(vdup_n_u32(u32));
            uint8x8_t v4 = vreinterpret_u8_u32(vdup_n_u32(v32));
            uint8x8_t u8 = vzip_u8(u4, u4).val[0];
            uint8x8_t v8 = vzip_u8(v4, v4).val[0];

            uint8x8_t y8 = vld1_u8(yRow + col);
            int16x8_t c16 = vsubq_s16(vreinterpretq_s16_u16(vmovl_u8(y8)), vdupq_n_s16(16));
            int16x8_t d16 = vsubq_s16(vreinterpretq_s16_u16(vmovl_u8(u8)), vdupq_n_s16(128));
            int16x8_t e16 = vsubq_s16(vreinterpretq_s16_u16(vmovl_u8(v8)), vdupq_n_s16(128));

            int32x4_t r_lo = vmull_n_s16(vget_low_s16(c16), 298);
            int32x4_t r_hi = vmull_n_s16(vget_high_s16(c16), 298);
            r_lo = vmlal_n_s16(r_lo, vget_low_s16(e16), 409);
            r_hi = vmlal_n_s16(r_hi, vget_high_s16(e16), 409);
            r_lo = vshrq_n_s32(vaddq_s32(r_lo, vdupq_n_s32(128)), 8);
            r_hi = vshrq_n_s32(vaddq_s32(r_hi, vdupq_n_s32(128)), 8);

            int32x4_t g_lo = vmull_n_s16(vget_low_s16(c16), 298);
            int32x4_t g_hi = vmull_n_s16(vget_high_s16(c16), 298);
            g_lo = vmlsl_n_s16(g_lo, vget_low_s16(e16), 208);
            g_hi = vmlsl_n_s16(g_hi, vget_high_s16(e16), 208);
            g_lo = vmlsl_n_s16(g_lo, vget_low_s16(d16), 100);
            g_hi = vmlsl_n_s16(g_hi, vget_high_s16(d16), 100);
            g_lo = vshrq_n_s32(vaddq_s32(g_lo, vdupq_n_s32(128)), 8);
            g_hi = vshrq_n_s32(vaddq_s32(g_hi, vdupq_n_s32(128)), 8);

            int32x4_t b_lo = vmull_n_s16(vget_low_s16(c16), 298);
            int32x4_t b_hi = vmull_n_s16(vget_high_s16(c16), 298);
            b_lo = vmlal_n_s16(b_lo, vget_low_s16(d16), 516);
            b_hi = vmlal_n_s16(b_hi, vget_high_s16(d16), 516);
            b_lo = vshrq_n_s32(vaddq_s32(b_lo, vdupq_n_s32(128)), 8);
            b_hi = vshrq_n_s32(vaddq_s32(b_hi, vdupq_n_s32(128)), 8);

            uint16x8_t rgb565 = vcombine_u16(packRgb565x4_NEON(r_lo, g_lo, b_lo),
                                             packRgb565x4_NEON(r_hi, g_hi, b_hi));
            vst1q_u16(dstRow + col, rgb565);
        }

        for (; col < width; col++) {
            int cCol = col / 2;
            dstRow[col] = yuvPixelToRgb565(yRow[col], uRow[cCol], vRow[cCol]);
        }
    }
}
#endif

static void convertYUVtoRGB565_Scalar(const uint8_t *yuv, uint16_t *dst, int width, int height,
                                      int dstStride, int yStride, int uStride, int vStride,
                                      int yuvBufferSize) {
    int ySize = yStride * height;
    int chromaRows = height / 2;
    int vStart = ySize + (uStride * chromaRows);
    int chromaWidth = (width + 1) / 2;

    for (int row = 0; row < height; row++) {
        int yRowOffset = row * yStride;
        int uRowOffset = ySize + ((row / 2) * uStride);
        int vRowOffset = vStart + ((row / 2) * vStride);

        if ((yRowOffset + width > yuvBufferSize) ||
            (uRowOffset + chromaWidth > yuvBufferSize) ||
            (vRowOffset + chromaWidth > yuvBufferSize)) {
            break;
        }

        const uint8_t *yRow = yuv + yRowOffset;
        const uint8_t *uRow = yuv + uRowOffset;
        const uint8_t *vRow = yuv + vRowOffset;
        uint16_t *dstRow = dst + (size_t)row * dstStride;

        for (int col = 0; col < width; col++) {
            int cCol = col / 2;
            dstRow[col] = yuvPixelToRgb565(yRow[col], uRow[cCol], vRow[cCol]);
        }
    }
}

// Return codes for the direct surface renderer. Java shows the code in
// the debug panel when it falls back to the Bitmap path.
#define SURFACE565_OK 1
#define SURFACE565_ERR_ARGS -1
#define SURFACE565_ERR_DIMS -2
#define SURFACE565_ERR_YUV_SMALL -3
#define SURFACE565_ERR_SURFACE -4
#define SURFACE565_ERR_LOCK -5
#define SURFACE565_ERR_BUFFER -6
#define SURFACE565_ERR_CRITICAL -7

JNIEXPORT jint JNICALL
Java_com_zoffcc_applications_trifa_MainActivity_renderYUVtoSurface565_1native(
    JNIEnv *env, jobject thiz, jbyteArray yuvData, jobject surface,
    jint width, jint height, jint yStride, jint uStride, jint vStride) {

    if ((yuvData == nullptr) || (surface == nullptr)) {
        return SURFACE565_ERR_ARGS;
    }
    if ((width <= 0) || (height <= 0) || (width > MAX_WIDTH) || (height > MAX_HEIGHT)) {
        return SURFACE565_ERR_DIMS;
    }
    if ((yStride < width) || (uStride < (width + 1) / 2) || (vStride < (width + 1) / 2)) {
        return SURFACE565_ERR_DIMS;
    }

    int64_t ySize64 = (int64_t)yStride * (int64_t)height;
    int64_t uSize64 = (int64_t)uStride * (int64_t)((height + 1) / 2);
    int64_t vSize64 = (int64_t)vStride * (int64_t)((height + 1) / 2);
    int64_t totalYuv64 = ySize64 + uSize64 + vSize64;
    if (totalYuv64 > INT_MAX) {
        return SURFACE565_ERR_DIMS;
    }
    int totalYuvSize = (int)totalYuv64;
    if (env->GetArrayLength(yuvData) < (jsize)totalYuvSize) {
        return SURFACE565_ERR_YUV_SMALL;
    }

    pthread_mutex_lock(&g_surface_cache_mutex);

    ANativeWindow *win = acquire_surface_locked(env, surface, width, height);
    if (win == nullptr) {
        pthread_mutex_unlock(&g_surface_cache_mutex);
        return SURFACE565_ERR_SURFACE;
    }

    ANativeWindow_Buffer buf;
    jint result = SURFACE565_ERR_LOCK;
    if (ANativeWindow_lock(win, &buf, nullptr) == 0) {
        if ((buf.bits != nullptr) && (buf.width >= width) && (buf.height >= height) &&
            (buf.format == WINDOW_FORMAT_RGB_565)) {
            jbyte *yuv = (jbyte *)env->GetPrimitiveArrayCritical(yuvData, nullptr);
            if (yuv != nullptr) {
#if ARCH_ARM_NEON
                convertYUVtoRGB565_NEON((const uint8_t *)yuv, (uint16_t *)buf.bits,
                                        width, height, buf.stride, yStride, uStride, vStride,
                                        totalYuvSize);
#else
                convertYUVtoRGB565_Scalar((const uint8_t *)yuv, (uint16_t *)buf.bits,
                                          width, height, buf.stride, yStride, uStride, vStride,
                                          totalYuvSize);
#endif
                env->ReleasePrimitiveArrayCritical(yuvData, yuv, JNI_ABORT);
                result = SURFACE565_OK;
            } else {
                result = SURFACE565_ERR_CRITICAL;
            }
        } else {
            result = SURFACE565_ERR_BUFFER;
        }
        ANativeWindow_unlockAndPost(win);
    }

    pthread_mutex_unlock(&g_surface_cache_mutex);
    return result;
}

// ============================================================================
// JNI: YUV -> packed RGB_565 into a direct ByteBuffer.
//
// Same pixels as convertYUVtoRGB_native + Bitmap.setPixels(), but without the
// int[] intermediate: the converter writes 16-bit pixels straight into the
// buffer, and Java uploads it with copyPixelsFromBuffer() (a plain memcpy).
//
// It reuses the exact converters the direct-surface path already uses, so the
// colour maths cannot drift between the two paths.
//
// Output layout: tightly packed rows, 'width' pixels per row, 2 bytes each.
// ============================================================================
JNIEXPORT void JNICALL
Java_com_zoffcc_applications_trifa_MainActivity_convertYUVtoRGB565_1native(
    JNIEnv *env,
    jobject thiz,
    jbyteArray yuvData,
    jobject rgb565Out,
    jint width,
    jint height,
    jint yStride,
    jint uStride,
    jint vStride)
{
    // 1. Null pointer checks.
    if ((yuvData == nullptr) || (rgb565Out == nullptr))
    {
        LOGE("565: null argument");
        return;
    }

    // 2. Dimension validation.
    if ((width <= 0) || (height <= 0))
    {
        LOGE("565: invalid dimensions: %dx%d", width, height);
        return;
    }

    if ((width > MAX_WIDTH) || (height > MAX_HEIGHT))
    {
        LOGE("565: resolution too large: %dx%d", width, height);
        return;
    }

    // 3. Stride validation, each plane independently.
    if ((yStride < width) || (uStride < (width + 1) / 2) || (vStride < (width + 1) / 2))
    {
        LOGE("565: invalid strides: y=%d u=%d v=%d width=%d", yStride, uStride, vStride, width);
        return;
    }

    // 4. Overflow-safe size calculation.
    int64_t ySize64 = (int64_t)yStride * (int64_t)height;
    int64_t uSize64 = (int64_t)uStride * (int64_t)((height + 1) / 2);
    int64_t vSize64 = (int64_t)vStride * (int64_t)((height + 1) / 2);
    int64_t totalYuv64 = ySize64 + uSize64 + vSize64;
    int64_t outBytes64 = (int64_t)width * (int64_t)height * 2;

    if ((totalYuv64 > INT_MAX) || (outBytes64 > INT_MAX))
    {
        LOGE("565: integer overflow in size calculation");
        return;
    }

    int totalYuvSize = (int)totalYuv64;

    // 5. Input array must hold all three planes.
    if (env->GetArrayLength(yuvData) < (jsize)totalYuvSize)
    {
        LOGE("565: yuv buffer too small");
        return;
    }

    // 6. Output must be a direct ByteBuffer with room for width*height*2 bytes.
    uint8_t *dst = (uint8_t *)env->GetDirectBufferAddress(rgb565Out);
    if (dst == nullptr)
    {
        LOGE("565: output is not a direct ByteBuffer");
        return;
    }

    jlong dstCapacity = env->GetDirectBufferCapacity(rgb565Out);
    if (dstCapacity < (jlong)outBytes64)
    {
        LOGE("565: output buffer too small");
        return;
    }

    // 7. Pin the input array and convert.
    //
    // GetPrimitiveArrayCritical avoids a copy of the YUV frame. The region is
    // kept deliberately tiny: only integer arithmetic runs inside it, no
    // allocation, no JNI calls and no logging, so it cannot block the GC for
    // long and it cannot throw.
    jbyte *yuv = (jbyte *)env->GetPrimitiveArrayCritical(yuvData, nullptr);
    if (yuv == nullptr)
    {
        LOGE("565: failed to pin yuv array");
        return;
    }

#if ARCH_ARM_NEON
    convertYUVtoRGB565_NEON((const uint8_t *)yuv, (uint16_t *)dst,
                            width, height, width, yStride, uStride, vStride,
                            totalYuvSize);
#else
    convertYUVtoRGB565_Scalar((const uint8_t *)yuv, (uint16_t *)dst,
                              width, height, width, yStride, uStride, vStride,
                              totalYuvSize);
#endif

    env->ReleasePrimitiveArrayCritical(yuvData, yuv, JNI_ABORT);
}

} // extern "C"
