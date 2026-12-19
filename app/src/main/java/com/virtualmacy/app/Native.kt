package com.virtualmacy.app

/** Thin wrapper over the C++ helpers, with safe fallbacks if the .so fails to load. */
object Native {
    private val loaded: Boolean = try {
        System.loadLibrary("virtualmacy"); true
    } catch (t: Throwable) { false }

    private external fun hostCores(): Int
    private external fun hostMemMb(): Long
    private external fun fileSize(path: String): Long
    private external fun readChunk(path: String, offset: Long, max: Int): ByteArray

    fun cores(): Int = if (loaded) hostCores() else Runtime.getRuntime().availableProcessors()
    fun memMb(): Long = if (loaded) hostMemMb() else 0L
    fun size(path: String): Long = if (loaded) fileSize(path) else java.io.File(path).let { if (it.exists()) it.length() else -1L }
    fun read(path: String, offset: Long, max: Int): ByteArray =
        if (loaded) readChunk(path, offset, max) else runCatching {
            java.io.RandomAccessFile(path, "r").use { f ->
                f.seek(offset); val b = ByteArray(max); val n = f.read(b); if (n <= 0) ByteArray(0) else b.copyOf(n)
            }
        }.getOrDefault(ByteArray(0))
}
