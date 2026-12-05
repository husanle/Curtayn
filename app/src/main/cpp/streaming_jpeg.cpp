#include <jni.h>
#include <android/bitmap.h>
#include <cstdio>
#include <cstdlib>
#include <csetjmp>
#include <vector>
#include <jpeglib.h>

struct Writer {
    jpeg_compress_struct jpeg{};
    jpeg_error_mgr error{};
    jmp_buf jump;
    FILE* file = nullptr;
    bool created = false;
};
static void jpegError(j_common_ptr common) {
    auto* writer = reinterpret_cast<Writer*>(common->client_data);
    longjmp(writer->jump, 1);
}
static void dispose(Writer* writer) {
    if (writer->created) jpeg_destroy_compress(&writer->jpeg);
    if (writer->file) fclose(writer->file);
    delete writer;
}
extern "C" JNIEXPORT jlong JNICALL
Java_com_filmritual_camera_StreamingJpeg_nativeOpen(JNIEnv* env, jobject, jstring path, jint width, jint height, jint quality) {
    if (width <= 0 || height <= 0 || width > JPEG_MAX_DIMENSION || height > JPEG_MAX_DIMENSION) return 0;
    auto* writer = new Writer();
    writer->jpeg.err = jpeg_std_error(&writer->error);
    writer->error.error_exit = jpegError;
    writer->jpeg.client_data = writer;
    if (setjmp(writer->jump)) { dispose(writer); return 0; }
    const char* filename = env->GetStringUTFChars(path, nullptr);
    if (!filename) { dispose(writer); return 0; }
    writer->file = fopen(filename, "wb");
    env->ReleaseStringUTFChars(path, filename);
    if (!writer->file) { dispose(writer); return 0; }
    jpeg_create_compress(&writer->jpeg);
    writer->created = true;
    writer->jpeg.client_data = writer;
    jpeg_stdio_dest(&writer->jpeg, writer->file);
    writer->jpeg.image_width = width; writer->jpeg.image_height = height;
    writer->jpeg.input_components = 4; writer->jpeg.in_color_space = JCS_EXT_RGBA;
    jpeg_set_defaults(&writer->jpeg);
    jpeg_set_quality(&writer->jpeg, quality, TRUE);
    // Keep fine colour detail and one sequential scan; no image-sized coefficient buffer.
    for (int i = 0; i < writer->jpeg.num_components; ++i) {
        writer->jpeg.comp_info[i].h_samp_factor = 1;
        writer->jpeg.comp_info[i].v_samp_factor = 1;
    }
    writer->jpeg.optimize_coding = FALSE;
    jpeg_start_compress(&writer->jpeg, TRUE);
    return reinterpret_cast<jlong>(writer);
}
extern "C" JNIEXPORT jboolean JNICALL
Java_com_filmritual_camera_StreamingJpeg_nativeWrite(JNIEnv* env, jobject, jlong handle, jobject bitmap, jint rows) {
    auto* writer = reinterpret_cast<Writer*>(handle);
    AndroidBitmapInfo info{};
    if (!writer || AndroidBitmap_getInfo(env, bitmap, &info) != ANDROID_BITMAP_RESULT_SUCCESS ||
        info.format != ANDROID_BITMAP_FORMAT_RGBA_8888 || info.width != writer->jpeg.image_width ||
        rows < 1 || rows > static_cast<int>(info.height) || writer->jpeg.next_scanline + rows > writer->jpeg.image_height) return JNI_FALSE;
    void* pixels = nullptr;
    if (AndroidBitmap_lockPixels(env, bitmap, &pixels) != ANDROID_BITMAP_RESULT_SUCCESS) return JNI_FALSE;
    if (setjmp(writer->jump)) { AndroidBitmap_unlockPixels(env, bitmap); return JNI_FALSE; }
    auto* bytes = static_cast<unsigned char*>(pixels);
    for (int row = 0; row < rows; ++row) {
        JSAMPROW scanline = bytes + static_cast<size_t>(row) * info.stride;
        if (jpeg_write_scanlines(&writer->jpeg, &scanline, 1) != 1) { AndroidBitmap_unlockPixels(env, bitmap); return JNI_FALSE; }
    }
    AndroidBitmap_unlockPixels(env, bitmap);
    return JNI_TRUE;
}
extern "C" JNIEXPORT jboolean JNICALL
Java_com_filmritual_camera_StreamingJpeg_nativeClose(JNIEnv*, jobject, jlong handle, jboolean finish) {
    auto* writer = reinterpret_cast<Writer*>(handle);
    if (!writer) return JNI_FALSE;
    bool complete = finish && writer->jpeg.next_scanline == writer->jpeg.image_height;
    if (setjmp(writer->jump)) { dispose(writer); return JNI_FALSE; }
    if (complete) jpeg_finish_compress(&writer->jpeg);
    dispose(writer);
    return complete ? JNI_TRUE : JNI_FALSE;
}
extern "C" JNIEXPORT jboolean JNICALL
Java_com_filmritual_camera_StreamingJpeg_nativeYuvBand(JNIEnv* env,jobject,jobject bitmap,jint top,jint rows,
    jobject yBuffer,jobject uBuffer,jobject vBuffer,jint yRow,jint yPixel,jint uRow,jint uPixel,jint vRow,jint vPixel,jboolean full,jboolean bt709) {
    AndroidBitmapInfo info{};
    if(AndroidBitmap_getInfo(env,bitmap,&info)!=ANDROID_BITMAP_RESULT_SUCCESS || info.format!=ANDROID_BITMAP_FORMAT_RGBA_8888 ||
        top<0 || rows<1 || rows>static_cast<int>(info.height) || yRow<=0 || uRow<=0 || vRow<=0 || yPixel<=0 || uPixel<=0 || vPixel<=0)return JNI_FALSE;
    auto* y=static_cast<unsigned char*>(env->GetDirectBufferAddress(yBuffer));
    auto* u=static_cast<unsigned char*>(env->GetDirectBufferAddress(uBuffer));
    auto* v=static_cast<unsigned char*>(env->GetDirectBufferAddress(vBuffer));
    const auto last=static_cast<long long>(top)+rows-1;
    if(!y || !u || !v || last*yRow+(info.width-1LL)*yPixel>=env->GetDirectBufferCapacity(yBuffer) ||
        last/2*uRow+((info.width-1LL)/2)*uPixel>=env->GetDirectBufferCapacity(uBuffer) ||
        last/2*vRow+((info.width-1LL)/2)*vPixel>=env->GetDirectBufferCapacity(vBuffer))return JNI_FALSE;
    void* pixels=nullptr;
    if(AndroidBitmap_lockPixels(env,bitmap,&pixels)!=ANDROID_BITMAP_RESULT_SUCCESS)return JNI_FALSE;
    auto clamp=[](int n)->unsigned char {return static_cast<unsigned char>(n<0?0:n>255?255:n);};
    for(int row=0;row<rows;++row) {
        auto* output=static_cast<unsigned char*>(pixels)+static_cast<size_t>(row)*info.stride;
        const auto sourceRow=static_cast<size_t>(top+row);
        for(unsigned int x=0;x<info.width;++x) {
            int yy=y[sourceRow*yRow+static_cast<size_t>(x)*yPixel];
            int uu=u[sourceRow/2*uRow+static_cast<size_t>(x/2)*uPixel]-128;
            int vv=v[sourceRow/2*vRow+static_cast<size_t>(x/2)*vPixel]-128;
            int base=full?yy*1024:(yy-16)*1192;
            int rv=full?(bt709?1613:1436):(bt709?1836:1634);
            int gu=full?(bt709?192:352):(bt709?218:401);
            int gv=full?(bt709?479:731):(bt709?546:833);
            int bu=full?(bt709?1900:1815):(bt709?2163:2066);
            output[x*4]=clamp((base+rv*vv+512)>>10);
            output[x*4+1]=clamp((base-gu*uu-gv*vv+512)>>10);
            output[x*4+2]=clamp((base+bu*uu+512)>>10);output[x*4+3]=255;
        }
    }
    AndroidBitmap_unlockPixels(env,bitmap);return JNI_TRUE;
}
