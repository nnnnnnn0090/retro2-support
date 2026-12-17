// system_server に読み込まれ、SubOled.java から呼ばれる。
#include <jni.h>
#include "suboled_common.h"

JNIEXPORT jint JNICALL
Java_io_github_nnnnnnn0090_retro2_SubOled_nativeIoctl(JNIEnv *env, jclass clazz, jint nr, jbyteArray data) {
    (void)clazz;
    if (data == NULL) return -EINVAL;
    jsize len = (*env)->GetArrayLength(env, data);
    if (len <= 0 || len > 64) return -EINVAL;
    jbyte buf[64];
    (*env)->GetByteArrayRegion(env, data, 0, len, buf);
    return suboled_ioctl(nr, buf, (unsigned)len);
}
