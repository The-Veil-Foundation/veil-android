package dev.yzewe.rynet.core

/** JNI entry points exported by rv-android. */
internal object Native {
    val available = runCatching { System.loadLibrary("rynet") }.isSuccess

    @JvmStatic external fun version(): String
    @JvmStatic external fun start(service: Any, fd: Int, config: String, profile: String,
                                  hosts: String, mtu: Int, geoDir: String, options: String): Long
    @JvmStatic external fun stop(handle: Long)
    @JvmStatic external fun networkChanged(handle: Long, dns: String)
    @JvmStatic external fun coreTid(handle: Long): Int
    @JvmStatic external fun setRoots(certs: Array<ByteArray>): Int
    @JvmStatic external fun validate(config: String, geoDir: String)
    @JvmStatic external fun ping(service: Any?, config: String, remarks: String, mode: Int, parallel: Int,
                                 timeoutMs: Int, sink: Any?, url: String, tune: String): String
    @JvmStatic external fun pingCancel()
    @JvmStatic external fun flushLog()
    @JvmStatic external fun total(uplink: Boolean): Long
    @JvmStatic external fun sharing(handle: Long, fd: Int, address: String, port: Int, password: String)
    @JvmStatic external fun details(text: String, remarks: String): String
}
