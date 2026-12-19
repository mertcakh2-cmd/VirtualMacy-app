// VirtualMacy native helpers: host info + fast, offset-based log reading.
#include <jni.h>
#include <fcntl.h>
#include <sys/stat.h>
#include <unistd.h>
#include <vector>

extern "C" {

JNIEXPORT jint JNICALL
Java_com_virtualmacy_app_Native_hostCores(JNIEnv *, jobject) {
    long n = sysconf(_SC_NPROCESSORS_CONF);
    return n > 0 ? (jint) n : 1;
}

JNIEXPORT jlong JNICALL
Java_com_virtualmacy_app_Native_hostMemMb(JNIEnv *, jobject) {
    long pages = sysconf(_SC_PHYS_PAGES);
    long size = sysconf(_SC_PAGE_SIZE);
    if (pages <= 0 || size <= 0) return 0;
    return (jlong) ((long long) pages * size / (1024 * 1024));
}

// Returns file size in bytes, or -1 if the file cannot be read.
JNIEXPORT jlong JNICALL
Java_com_virtualmacy_app_Native_fileSize(JNIEnv *env, jobject, jstring jpath) {
    const char *path = env->GetStringUTFChars(jpath, nullptr);
    struct stat st{};
    jlong result = (stat(path, &st) == 0) ? (jlong) st.st_size : -1;
    env->ReleaseStringUTFChars(jpath, path);
    return result;
}

// Reads up to `max` bytes starting at `offset`. Empty array on any failure.
JNIEXPORT jbyteArray JNICALL
Java_com_virtualmacy_app_Native_readChunk(JNIEnv *env, jobject, jstring jpath, jlong offset, jint max) {
    const char *path = env->GetStringUTFChars(jpath, nullptr);
    int fd = open(path, O_RDONLY | O_CLOEXEC);
    env->ReleaseStringUTFChars(jpath, path);
    if (fd < 0 || max <= 0) {
        if (fd >= 0) close(fd);
        return env->NewByteArray(0);
    }
    std::vector<jbyte> buf((size_t) max);
    ssize_t n = pread(fd, buf.data(), (size_t) max, (off_t) offset);
    close(fd);
    if (n < 0) n = 0;
    jbyteArray out = env->NewByteArray((jsize) n);
    if (n > 0) env->SetByteArrayRegion(out, 0, (jsize) n, buf.data());
    return out;
}

} // extern "C"
