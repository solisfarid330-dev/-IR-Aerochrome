#include <jni.h>
#include <android/bitmap.h>
#include <android/log.h>

#include <cstdint>
#include <string>

#include "libraw/libraw.h"

#define LOG_TAG "IR-Aerochrome"
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, LOG_TAG, __VA_ARGS__)

extern "C"
JNIEXPORT jobject JNICALL
Java_dev_iraerochrome_raw_LibRawDecoder_nativeDecodeToBitmap(
    JNIEnv *env, jobject /* receiver */, jstring pathValue) {
    if (pathValue == nullptr) return nullptr;

    const char *pathChars = env->GetStringUTFChars(pathValue, nullptr);
    if (pathChars == nullptr) return nullptr;
    const std::string path(pathChars);
    env->ReleaseStringUTFChars(pathValue, pathChars);

    LibRaw raw;
    int result = raw.open_file(path.c_str());
    if (result != LIBRAW_SUCCESS) {
        LOGE("LibRaw open_file failed: %s", libraw_strerror(result));
        return nullptr;
    }

    result = raw.unpack();
    if (result != LIBRAW_SUCCESS) {
        LOGE("LibRaw unpack failed: %s", libraw_strerror(result));
        return nullptr;
    }

    libraw_output_params_t *params = raw.output_params_ptr();
    params->output_bps = 8;
    params->output_color = 1;
    params->use_camera_wb = 1;
    // Explicitly apply the camera color matrix/calibration parsed from DNG metadata.
    // LibRaw defaults this on for DNG, but set it here so the RAW color path is intentional.
    params->use_camera_matrix = 1;

    const auto &color = raw.imgdata.color;
    LOGI("DNG color metadata: camera=%s, ICC profile bytes=%u, "
         "illuminants=%u/%u, camera-matrix[0]=%.6f,%.6f,%.6f,%.6f",
         raw.imgdata.idata.model, color.profile_length,
         color.dng_color[0].illuminant, color.dng_color[1].illuminant,
         color.cmatrix[0][0], color.cmatrix[0][1],
         color.cmatrix[0][2], color.cmatrix[0][3]);

    result = raw.dcraw_process();
    if (result != LIBRAW_SUCCESS) {
        LOGE("LibRaw processing failed: %s", libraw_strerror(result));
        return nullptr;
    }

    int imageError = LIBRAW_SUCCESS;
    libraw_processed_image_t *image = raw.dcraw_make_mem_image(&imageError);
    if (image == nullptr || imageError != LIBRAW_SUCCESS ||
        image->type != LIBRAW_IMAGE_BITMAP || image->bits != 8 ||
        image->colors < 3 || image->width == 0 || image->height == 0) {
        LOGE("LibRaw returned an unsupported processed image.");
        if (image != nullptr) LibRaw::dcraw_clear_mem(image);
        return nullptr;
    }

    jclass bitmapClass = env->FindClass("android/graphics/Bitmap");
    jclass configClass = env->FindClass("android/graphics/Bitmap$Config");
    if (bitmapClass == nullptr || configClass == nullptr) {
        LibRaw::dcraw_clear_mem(image);
        return nullptr;
    }

    jfieldID argbField = env->GetStaticFieldID(
        configClass, "ARGB_8888", "Landroid/graphics/Bitmap$Config;");
    jmethodID createBitmap = env->GetStaticMethodID(
        bitmapClass, "createBitmap",
        "(IILandroid/graphics/Bitmap$Config;)Landroid/graphics/Bitmap;");
    if (argbField == nullptr || createBitmap == nullptr) {
        LibRaw::dcraw_clear_mem(image);
        return nullptr;
    }

    jobject config = env->GetStaticObjectField(configClass, argbField);
    jobject bitmap = env->CallStaticObjectMethod(
        bitmapClass, createBitmap, static_cast<jint>(image->width),
        static_cast<jint>(image->height), config);
    if (env->ExceptionCheck() || bitmap == nullptr) {
        env->ExceptionClear();
        LibRaw::dcraw_clear_mem(image);
        return nullptr;
    }

    AndroidBitmapInfo info{};
    void *pixels = nullptr;
    if (AndroidBitmap_getInfo(env, bitmap, &info) != ANDROID_BITMAP_RESULT_SUCCESS ||
        AndroidBitmap_lockPixels(env, bitmap, &pixels) != ANDROID_BITMAP_RESULT_SUCCESS) {
        LibRaw::dcraw_clear_mem(image);
        return nullptr;
    }

    const uint8_t *source = image->data;
    const size_t sourceStride = static_cast<size_t>(image->width) * image->colors;
    for (uint32_t y = 0; y < image->height; ++y) {
        auto *destination = reinterpret_cast<uint32_t *>(
            static_cast<uint8_t *>(pixels) + static_cast<size_t>(y) * info.stride);
        const uint8_t *row = source + static_cast<size_t>(y) * sourceStride;
        for (uint32_t x = 0; x < image->width; ++x) {
            const size_t offset = static_cast<size_t>(x) * image->colors;
            const uint8_t r = row[offset];
            const uint8_t g = row[offset + 1];
            const uint8_t b = row[offset + 2];
            destination[x] = 0xFF000000u |
                (static_cast<uint32_t>(r) << 16) |
                (static_cast<uint32_t>(g) << 8) |
                static_cast<uint32_t>(b);
        }
    }

    AndroidBitmap_unlockPixels(env, bitmap);
    LibRaw::dcraw_clear_mem(image);
    return bitmap;
}
