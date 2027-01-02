package com.wtmt.voicechanger.adb

import android.content.Context
import android.os.Build
import com.wtmt.voicechanger.BuildConfig
import com.wtmt.voicechanger.util.AppLogger
import io.github.muntashirakon.adb.AbsAdbConnectionManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.bouncycastle.asn1.x500.X500Name
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder
import java.io.ByteArrayInputStream
import java.io.File
import java.math.BigInteger
import java.net.NetworkInterface
import java.security.KeyFactory
import java.security.KeyPairGenerator
import java.security.PrivateKey
import java.security.SecureRandom
import java.security.cert.Certificate
import java.security.cert.CertificateFactory
import java.security.spec.PKCS8EncodedKeySpec
import java.util.Date
import java.util.concurrent.TimeUnit

/**
 * Singleton ADB TLS connection manager backed by libadb-android.
 * Persists a single RSA-2048 keypair + self-signed X.509 certificate in app private storage
 * so users only need to pair once per device.
 */
class WtmAdbConnectionManager private constructor(
    private val appContext: Context
) : AbsAdbConnectionManager() {

    private val rsaPrivateKey: PrivateKey
    private val x509Certificate: Certificate

    init {
        setApi(Build.VERSION.SDK_INT)
        setHostAddress("127.0.0.1")
        setTimeout(8, TimeUnit.SECONDS)
        setThrowOnUnauthorised(true)

        val (key, cert) = loadOrCreateKeyPair(appContext)
        rsaPrivateKey = key
        x509Certificate = cert
    }

    override fun getPrivateKey(): PrivateKey = rsaPrivateKey

    override fun getCertificate(): Certificate = x509Certificate

    private val adbMutex = kotlinx.coroutines.sync.Mutex()

    override fun getDeviceName(): String = "WTMVoiceTool"

    suspend fun pairWireless(host: String, port: Int, pairingCode: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            adbMutex.withLock {
                try {
                    val cleanHost = host.trim().ifEmpty { "127.0.0.1" }
                    require(isLocalDeviceHost(cleanHost)) {
                        "安全拦截：无线调试仅允许连接本机地址（127.0.0.1 或本机当前局域网 IP），已拒绝「$cleanHost」"
                    }
                    val cleanCode = pairingCode.trim().filter { it.isDigit() }
                    require(port in 1..65535) { "配对端口号无效 ($port)" }
                    require(cleanCode.length == 6) { "请输入 6 位数字配对码" }
                    if (!AdbNetworkGuard.isWifiConnected(appContext)) {
                        error("请先连接 Wi-Fi")
                    }
                    val ok = pair(cleanHost, port, cleanCode)
                    if (!ok) error("无线调试配对未通过，请核对端口与 6 位配对码")
                    Result.success(Unit)
                } catch (e: Throwable) {
                    if (e is CancellationException) throw e
                    val mapped = AdbErrorMapper.map(e, isPairingStage = true)
                    AppLogger.e("WirelessADB", "pairWireless failed: ${mapped.rawDetail}")
                    Result.failure(AdbMappedException(mapped, e))
                }
            }
        }

    /**
     * Connects to the local wireless debugging daemon briefly, launches our standalone UID-2000
     * AdbDaemonMain process detached via nohup, verifies loopback connectivity, and immediately
     * disconnects ADB so the user can turn off Wireless Debugging & Wi-Fi while staying active.
     */
    suspend fun activateOfflineDaemon(
        daemonPort: Int,
        daemonToken: String,
        manualHost: String? = null,
        manualConnectPort: Int? = null,
        allowedPackageName: String? = null
    ): Result<DaemonPingInfo> = withContext(Dispatchers.IO) {
        adbMutex.withLock {
        runCatching {
            val safePkg = allowedPackageName?.trim()
                ?.takeIf { com.wtmt.voicechanger.storage.PathSafetyGuard.isValidAndroidPackageName(it) }
                ?: error("安全拦截：游戏包名配置无效，无法启动无线调试守护进程")

            val client = AdbDaemonClient(
                portProvider = { daemonPort },
                tokenProvider = { daemonToken }
            )

            // If our daemon is already alive with the same token, version, and bound package, reuse immediately
            client.ping(timeoutMs = 500)?.let { existing ->
                if (existing.version == BuildConfig.VERSION_CODE &&
                    existing.allowedPackage.equals(safePkg, ignoreCase = true)
                ) {
                    return@runCatching existing
                }
            }

            if (!AdbNetworkGuard.isWifiConnected(appContext)) {
                error("请先连接 Wi-Fi")
            }

            // Always disconnect stale ADB connection before connecting
            runCatching { disconnect() }

            val connected = if (manualConnectPort != null && manualConnectPort in 1..65535) {
                val host = manualHost?.trim()?.takeIf { it.isNotEmpty() } ?: "127.0.0.1"
                require(isLocalDeviceHost(host)) {
                    "安全拦截：无线调试仅允许连接本机地址（127.0.0.1 或本机当前局域网 IP），已拒绝「$host」"
                }
                connect(host, manualConnectPort)
            } else {
                // Auto-discover local Wireless Debugging TLS / TCP port via mDNS
                try {
                    connectTls(appContext, 6_000L)
                } catch (tlsErr: Throwable) {
                    if (tlsErr is CancellationException) throw tlsErr
                    val tlsMapped = AdbErrorMapper.map(tlsErr, isPairingStage = false)
                    if (tlsMapped.category == AdbErrorCategory.PAIRING_REQUIRED) {
                        throw AdbMappedException(tlsMapped, tlsErr)
                    }
                    autoConnect(appContext, 4_000L)
                }
            }

            if (!connected && !isConnected()) {
                error("未检测到本机无线调试服务，请确认已开启「无线调试」并已完成配对")
            }

            try {
                val apkPath = appContext.applicationInfo.sourceDir
                    ?: error("无法定位应用 APK 路径")
                val safeApk = "'" + apkPath.replace("'", "'\\''") + "'"
                val safeToken = "'" + daemonToken.replace("'", "'\\''") + "'"
                val appProcCmd =
                    "app_process -Djava.class.path=$safeApk /system/bin --nice-name=wtmt_adb_daemon ${AdbDaemonMain::class.java.name} $daemonPort"

                // Ignore SIGHUP and double-fork / setsid so the daemon survives PTY & ADB disconnect
                // Pass daemon token via environment variable instead of CLI args to keep it out of /proc/cmdline
                val startCmd = buildString {
                    append("trap '' HUP\n")
                    append("umask 077\n")
                    append("rm -f /data/local/tmp/wtmt_daemon.log 2>/dev/null || true\n")
                    append("pkill -f wtmt_adb_daemon 2>/dev/null || true\n")
                    append("sleep 0.2\n")
                    append("export CLASSPATH=").append(safeApk).append("\n")
                    append("export WTMT_DAEMON_TOKEN=").append(safeToken).append("\n")
                    append("export WTMT_DAEMON_VER=").append(BuildConfig.VERSION_CODE).append("\n")
                    append("export WTMT_ALLOWED_PKG='").append(safePkg).append("'\n")
                    append("((if command -v setsid >/dev/null 2>&1; then setsid ")
                    append(appProcCmd)
                    append("; elif command -v nohup >/dev/null 2>&1; then nohup ")
                    append(appProcCmd)
                    append("; else ")
                    append(appProcCmd)
                    append("; fi) >/dev/null 2>&1 </dev/null &)\n")
                    append("sleep 0.45\n")
                    append("echo WTMT_LAUNCHED\n")
                    append("exit\n")
                }

                val stream = openStream("shell:")
                try {
                    stream.openOutputStream().apply {
                        write(startCmd.toByteArray(Charsets.UTF_8))
                        flush()
                    }
                    // Read available output safely; libadb throws IOException("Stream closed") on remote CLSE
                    val sb = StringBuilder()
                    val ins = stream.openInputStream()
                    val buf = ByteArray(4096)
                    val deadline = System.currentTimeMillis() + 3_000L
                    while (System.currentTimeMillis() < deadline) {
                        val readCount = try {
                            ins.read(buf)
                        } catch (_: Throwable) {
                            -1
                        }
                        if (readCount <= 0) break
                        sb.append(String(buf, 0, readCount, Charsets.UTF_8))
                        if (sb.contains("WTMT_LAUNCHED")) break
                    }
                } finally {
                    runCatching { stream.close() }
                }
            } finally {
                // Disconnect ADB FIRST so the subsequent ping verifies true post-disconnect offline survival
                runCatching { disconnect() }
            }

            // Wait briefly after ADB disconnect, then verify the detached daemon is genuinely alive
            delay(250L)
            var pingInfo: DaemonPingInfo? = null
            for (i in 0 until 20) {
                val p = client.ping(timeoutMs = 500)
                if (p != null) {
                    pingInfo = p
                    break
                }
                delay(200L)
            }

            if (pingInfo != null) {
                return@runCatching pingInfo!!
            }

            error("守护进程在断开无线调试后未能保活，请确认系统未限制后台进程并重试")
        }.fold(
            onSuccess = { Result.success(it) },
            onFailure = { e ->
                if (e is CancellationException) throw e
                val mapped = AdbErrorMapper.map(e, isPairingStage = false)
                AppLogger.e("WirelessADB", "activateOfflineDaemon failed: ${mapped.rawDetail}")
                Result.failure(AdbMappedException(mapped, e))
            }
        )
        }
    }

    companion object {
        @Volatile
        private var instance: WtmAdbConnectionManager? = null

        fun getInstance(context: Context): WtmAdbConnectionManager {
            return instance ?: synchronized(this) {
                instance ?: WtmAdbConnectionManager(context.applicationContext).also { instance = it }
            }
        }

        fun generateSecureToken(): String {
            val bytes = ByteArray(24)
            SecureRandom().nextBytes(bytes)
            return bytes.joinToString("") { "%02x".format(it) }
        }

        internal fun isLocalDeviceHost(host: String): Boolean {
            val normalized = host.trim()
                .removePrefix("[")
                .removeSuffix("]")
                .substringBefore('%')
                .lowercase()
            if (normalized.isEmpty()) return false
            if (normalized == "127.0.0.1" || normalized == "localhost" || normalized == "::1") {
                return true
            }
            return runCatching {
                val interfaces = NetworkInterface.getNetworkInterfaces() ?: return@runCatching false
                while (interfaces.hasMoreElements()) {
                    val nif = interfaces.nextElement()
                    val addrs = nif.inetAddresses
                    while (addrs.hasMoreElements()) {
                        val addrHost = addrs.nextElement().hostAddress
                            ?.substringBefore('%')
                            ?.lowercase()
                            ?: continue
                        if (addrHost == normalized) return@runCatching true
                    }
                }
                false
            }.getOrDefault(false)
        }

        private fun loadOrCreateKeyPair(context: Context): Pair<PrivateKey, Certificate> {
            val dir = File(context.filesDir, "adb_keys").apply { mkdirs() }
            val keyFile = File(dir, "adbkey.pkcs8")
            val certFile = File(dir, "adbkey.cert")

            if (keyFile.exists() && certFile.exists()) {
                val loaded = runCatching {
                    val keySpec = PKCS8EncodedKeySpec(keyFile.readBytes())
                    val priv = KeyFactory.getInstance("RSA").generatePrivate(keySpec)
                    val cert = CertificateFactory.getInstance("X.509")
                        .generateCertificate(ByteArrayInputStream(certFile.readBytes()))
                    priv to cert
                }.getOrNull()
                if (loaded != null) return loaded
            }

            val kpg = KeyPairGenerator.getInstance("RSA")
            kpg.initialize(2048, SecureRandom())
            val kp = kpg.generateKeyPair()

            val now = Date(System.currentTimeMillis() - 86_400_000L)
            val expiry = Date(System.currentTimeMillis() + 86_400_000L * 365L * 20L)
            val serial = BigInteger(64, SecureRandom()).abs()
            val subject = X500Name("CN=WTMVoiceTool")

            val certBuilder = JcaX509v3CertificateBuilder(
                subject,
                serial,
                now,
                expiry,
                subject,
                kp.public
            )
            val signer = JcaContentSignerBuilder("SHA512withRSA").build(kp.private)
            val holder = certBuilder.build(signer)
            val derBytes = holder.encoded
            val cert = CertificateFactory.getInstance("X.509")
                .generateCertificate(ByteArrayInputStream(derBytes))

            keyFile.writeBytes(kp.private.encoded)
            certFile.writeBytes(derBytes)
            return kp.private to cert
        }
    }
}
