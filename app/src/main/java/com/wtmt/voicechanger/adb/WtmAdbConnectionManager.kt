package com.wtmt.voicechanger.adb

import android.content.Context
import android.os.Build
import io.github.muntashirakon.adb.AbsAdbConnectionManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.bouncycastle.asn1.x500.X500Name
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder
import java.io.ByteArrayInputStream
import java.io.File
import java.math.BigInteger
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

    override fun getDeviceName(): String = "WTMVoiceTool"

    suspend fun pairWireless(host: String, port: Int, pairingCode: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val cleanHost = host.trim().ifEmpty { "127.0.0.1" }
                val cleanCode = pairingCode.trim().filter { it.isDigit() }
                require(port in 1..65535) { "配对端口号无效 ($port)" }
                require(cleanCode.length == 6) { "请输入 6 位数字配对码" }
                val ok = pair(cleanHost, port, cleanCode)
                if (!ok) error("无线调试配对未通过，请核对端口与 6 位配对码")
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
        manualConnectPort: Int? = null
    ): Result<DaemonPingInfo> = withContext(Dispatchers.IO) {
        runCatching {
            val client = AdbDaemonClient(
                portProvider = { daemonPort },
                tokenProvider = { daemonToken }
            )

            // If our daemon is already alive with the same token, reuse immediately
            client.ping(timeoutMs = 500)?.let { existing ->
                return@runCatching existing
            }

            // Always disconnect stale ADB connection before connecting
            runCatching { disconnect() }

            val connected = if (manualConnectPort != null && manualConnectPort in 1..65535) {
                val host = manualHost?.trim()?.takeIf { it.isNotEmpty() } ?: "127.0.0.1"
                connect(host, manualConnectPort)
            } else {
                // Auto-discover local Wireless Debugging TLS / TCP port via mDNS
                try {
                    connectTls(appContext, 6_000L)
                } catch (_: Throwable) {
                    autoConnect(appContext, 4_000L)
                }
            }

            if (!connected && !isConnected()) {
                error("未检测到本机无线调试服务，请确认已开启「无线调试」并已完成配对")
            }

            var daemonLogTail = ""
            try {
                val apkPath = appContext.applicationInfo.sourceDir
                    ?: error("无法定位应用 APK 路径")
                val safeApk = "'" + apkPath.replace("'", "'\\''") + "'"
                val safeToken = "'" + daemonToken.replace("'", "'\\''") + "'"
                val logPath = "/data/local/tmp/wtmt_daemon.log"

                // Use interactive "shell:" stream to avoid libadb-android one-shot stream close issues
                // and gracefully handle remote CLSE ("Stream closed") as normal EOF.
                val startCmd = buildString {
                    append("pkill -f wtmt_adb_daemon 2>/dev/null || true\n")
                    append("sleep 0.2\n")
                    append("export CLASSPATH=").append(safeApk).append("\n")
                    append("(if command -v setsid >/dev/null 2>&1; then ")
                    append("setsid app_process -Djava.class.path=").append(safeApk)
                    append(" /system/bin --nice-name=wtmt_adb_daemon ")
                    append(AdbDaemonMain::class.java.name).append(" ").append(daemonPort).append(" ").append(safeToken)
                    append("; elif command -v nohup >/dev/null 2>&1; then ")
                    append("nohup app_process -Djava.class.path=").append(safeApk)
                    append(" /system/bin --nice-name=wtmt_adb_daemon ")
                    append(AdbDaemonMain::class.java.name).append(" ").append(daemonPort).append(" ").append(safeToken)
                    append("; else ")
                    append("app_process -Djava.class.path=").append(safeApk)
                    append(" /system/bin --nice-name=wtmt_adb_daemon ")
                    append(AdbDaemonMain::class.java.name).append(" ").append(daemonPort).append(" ").append(safeToken)
                    append("; fi) >").append(logPath).append(" 2>&1 </dev/null &\n")
                    append("sleep 0.4\n")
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
                            // Remote adbd closed stream after exit — normal completion
                            -1
                        }
                        if (readCount <= 0) break
                        sb.append(String(buf, 0, readCount, Charsets.UTF_8))
                        if (sb.contains("WTMT_LAUNCHED")) break
                    }
                } finally {
                    runCatching { stream.close() }
                }

                // Wait up to 4 seconds for the detached daemon to bind 127.0.0.1:daemonPort
                var pingInfo: DaemonPingInfo? = null
                repeat(20) {
                    delay(200L)
                    val p = client.ping(timeoutMs = 500)
                    if (p != null) {
                        pingInfo = p
                        return@repeat
                    }
                }

                if (pingInfo != null) {
                    return@runCatching pingInfo!!
                }

                // If daemon did not respond, capture diagnostic log before disconnecting ADB
                daemonLogTail = runCatching {
                    val diagStream = openStream("shell:")
                    try {
                        diagStream.openOutputStream().apply {
                            write("cat $logPath 2>/dev/null; echo ''; exit\n".toByteArray(Charsets.UTF_8))
                            flush()
                        }
                        val out = StringBuilder()
                        val ins = diagStream.openInputStream()
                        val b = ByteArray(2048)
                        val tEnd = System.currentTimeMillis() + 1_200L
                        while (System.currentTimeMillis() < tEnd) {
                            val r = try { ins.read(b) } catch (_: Throwable) { -1 }
                            if (r <= 0) break
                            out.append(String(b, 0, r, Charsets.UTF_8))
                        }
                        out.toString().trim().take(240)
                    } finally {
                        runCatching { diagStream.close() }
                    }
                }.getOrDefault("")
            } finally {
                // Always release ADB TLS session once activation finishes
                runCatching { disconnect() }
            }

            val logHint = if (daemonLogTail.isNotBlank()) "（日志：$daemonLogTail）" else ""
            error("守护进程未能响应，请检查是否已关闭系统省电限制后重试$logHint")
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
