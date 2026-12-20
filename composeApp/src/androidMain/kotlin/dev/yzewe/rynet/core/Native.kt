package dev.yzewe.rynet.core

/** JNI entry points exported by rv-android. */
internal object Native {
    val available = runCatching { System.loadLibrary("rynet") }.isSuccess

    @JvmStatic external fun version(): String
    @JvmStatic external fun start(
        service: Any,
        fd: Int,
        config: String,
        profile: String,
        hosts: String,
        mtu: Int,
        geoDir: String,
        options: String,
    ): Long
    @JvmStatic external fun reconfigure(
        service: Any,
        handle: Long,
        config: String,
        profile: String,
        hosts: String,
        geoDir: String,
        options: String,
    )
    @JvmStatic external fun stop(handle: Long)
    @JvmStatic external fun networkChanged(handle: Long, dns: String)
    @JvmStatic external fun coreTid(handle: Long): Int
    @JvmStatic external fun setRoots(certs: Array<ByteArray>): Int
    @JvmStatic external fun setQuiet(quiet: Boolean)
    @JvmStatic external fun setEnglish(en: Boolean)
    @JvmStatic external fun validate(config: String, geoDir: String)
    @JvmStatic external fun ping(
        service: Any?,
        config: String,
        remarks: String,
        mode: Int,
        parallel: Int,
        timeoutMs: Int,
        sink: Any?,
        url: String,
        tune: String,
    ): String
    @JvmStatic external fun pingCancel()
    @JvmStatic external fun speedtest(
        service: Any?,
        config: String,
        remarks: String,
        tune: String,
        sink: Any?,
    ): String
    @JvmStatic external fun speedtestCancel()
    @JvmStatic external fun speedtestReset()
    @JvmStatic external fun countries(
        service: Any?,
        config: String,
        remarks: String,
        parallel: Int,
        timeoutMs: Int,
        tune: String,
    ): String
    @JvmStatic external fun services(
        service: Any?,
        config: String,
        remarks: String,
        timeoutMs: Int,
        tune: String,
    ): String
    @JvmStatic external fun details(text: String, remarks: String): String
    @JvmStatic external fun describe(text: String): String
    @JvmStatic external fun routing(config: String, profile: String, options: String): String
    @JvmStatic external fun smartRules(): String
    @JvmStatic external fun importRules(text: String): String
    @JvmStatic external fun plugins(op: String, arg: String, bytes: ByteArray?): String
    @JvmStatic external fun resolver(handle: Long): Long
    @JvmStatic external fun resolve(resolver: Long, name: String): String?
    @JvmStatic external fun freeResolver(resolver: Long)
    @JvmStatic external fun addHosts(hosts: String)
    @JvmStatic external fun bootstrapHosts(service: Any?, names: String, mode: String): String
    @JvmStatic external fun flushLog()
    @JvmStatic external fun total(uplink: Boolean): Long
    @JvmStatic external fun sharing(handle: Long, fd: Int, address: String, port: Int, password: String)
    @JvmStatic external fun outbound(json: String, tag: String): String
}
