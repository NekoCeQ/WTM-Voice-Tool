package com.wtmt.voicechanger

import com.wtmt.voicechanger.adb.AdbDaemonClient
import com.wtmt.voicechanger.adb.AdbDaemonProtocol
import com.wtmt.voicechanger.adb.AdbDaemonServer
import com.wtmt.voicechanger.adb.WtmAdbConnectionManager
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.security.MessageDigest

class AdbDaemonProtocolTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `loopback daemon enforces token auth and supports full file lifecycle`() {
        val secret = "test_secret_token_256bit_hex_0123456789abcdef"
        val allowedRoot = tempFolder.newFolder("allowed_game_root")
        val outsideDir = tempFolder.newFolder("outside_dir")
        val server = AdbDaemonServer(
            requestedPort = 0,
            secretToken = secret,
            daemonVersion = 70,
            allowedRoots = listOf(allowedRoot.canonicalPath)
        )
        server.startAsync()
        try {
            val port = server.boundPort
            val goodClient = AdbDaemonClient(portProvider = { port }, tokenProvider = { secret })
            val badClient = AdbDaemonClient(portProvider = { port }, tokenProvider = { "wrong_token" })

            // Unauthorized token must be rejected
            assertNull(badClient.ping())

            // Authorized ping must succeed and report configured daemon version
            val ping = goodClient.ping()
            assertNotNull(ping)
            assertEquals(70, ping!!.version)
            assertEquals(71, com.wtmt.voicechanger.adb.DaemonPingInfo.parse("uid=2000,ver=71").version)
            assertEquals(1, com.wtmt.voicechanger.adb.DaemonPingInfo.parse("uid=2000").version)
            val parsedWithPkg = com.wtmt.voicechanger.adb.DaemonPingInfo.parse("uid=2000,ver=106,pkg=com.gaijingames.wtm")
            assertEquals(106, parsedWithPkg.version)
            assertEquals("com.gaijingames.wtm", parsedWithPkg.allowedPackage)
            assertNull(com.wtmt.voicechanger.adb.DaemonPingInfo.parse("uid=2000,ver=106").allowedPackage)

            // Prepare source payload (200 KB binary)
            val srcFile = tempFolder.newFile("source_voice.bank")
            val payload = ByteArray(200 * 1024) { ((it * 31) and 0xFF).toByte() }
            srcFile.writeBytes(payload)

            val gameDir = File(allowedRoot, "game_sound")
            val destFile = File(gameDir, "_crew_dialogs_ground_new_zh.assets.bank")

            // Out-of-bounds paths must be rejected
            val outsideFile = File(outsideDir, "secret.txt").apply { writeText("sensitive") }
            assertTrue(goodClient.putFile(srcFile, File(outsideDir, "evil.bank").absolutePath).isFailure)
            assertTrue(goodClient.getFile(outsideFile.absolutePath, File(tempFolder.root, "stolen.txt")).isFailure)
            assertTrue(goodClient.deletePath(outsideFile.absolutePath).isFailure)
            assertTrue(outsideFile.exists())
            assertTrue(goodClient.listFiles(outsideDir.absolutePath, recursive = false).isFailure)

            // Put file via binary streaming inside allowed root
            goodClient.putFile(srcFile, destFile.absolutePath).getOrThrow()
            assertTrue(goodClient.exists(destFile.absolutePath))
            assertArrayEquals(payload, destFile.readBytes())

            // Verify SHA-256 matches
            val expectedSha = MessageDigest.getInstance("SHA-256")
                .digest(payload)
                .joinToString("") { "%02x".format(it) }
            assertEquals(expectedSha, goodClient.sha256(destFile.absolutePath).getOrThrow())

            // Verify directory listing parses cleanly
            val listed = goodClient.listFiles(gameDir.absolutePath, recursive = true).getOrThrow()
            assertEquals(1, listed.size)
            assertEquals("_crew_dialogs_ground_new_zh.assets.bank", listed[0].relativePath)
            assertEquals(payload.size.toLong(), listed[0].size)

            // Get file back via binary streaming
            val pulledFile = File(tempFolder.root, "pulled_voice.bank")
            goodClient.getFile(destFile.absolutePath, pulledFile).getOrThrow()
            assertArrayEquals(payload, pulledFile.readBytes())

            // Delete file
            goodClient.deletePath(destFile.absolutePath).getOrThrow()
            assertFalse(goodClient.exists(destFile.absolutePath))
        } finally {
            server.stop()
        }
    }

    @Test
    fun `isLocalDeviceHost allows loopback and rejects remote hosts`() {
        assertTrue(WtmAdbConnectionManager.isLocalDeviceHost("127.0.0.1"))
        assertTrue(WtmAdbConnectionManager.isLocalDeviceHost("localhost"))
        assertTrue(WtmAdbConnectionManager.isLocalDeviceHost("::1"))
        assertTrue(WtmAdbConnectionManager.isLocalDeviceHost("[::1]"))
        assertFalse(WtmAdbConnectionManager.isLocalDeviceHost(""))
        assertFalse(WtmAdbConnectionManager.isLocalDeviceHost("198.51.100.42"))
        assertFalse(WtmAdbConnectionManager.isLocalDeviceHost("example.com"))
    }

    @Test
    fun `daemon rejects oversized upload and malformed request without crashing`() {
        val secret = "test_secret_token_256bit_hex_fedcba9876543210"
        val allowedRoot = tempFolder.newFolder("allowed_root_guard")
        val server = AdbDaemonServer(
            requestedPort = 0,
            secretToken = secret,
            daemonVersion = 105,
            allowedRoots = listOf(allowedRoot.canonicalPath)
        )
        server.startAsync()
        try {
            val port = server.boundPort
            val client = AdbDaemonClient(portProvider = { port }, tokenProvider = { secret })

            // Send PUT_FILE declaring size > MAX_TRANSFER_FILE_BYTES
            java.net.Socket("127.0.0.1", port).use { s ->
                s.soTimeout = 3_000
                val out = java.io.DataOutputStream(s.getOutputStream())
                val input = java.io.DataInputStream(s.getInputStream())
                out.writeInt(AdbDaemonProtocol.MAGIC)
                AdbDaemonProtocol.writeString(out, secret)
                AdbDaemonProtocol.writeString(out, AdbDaemonProtocol.CMD_PUT_FILE)
                out.writeInt(1)
                AdbDaemonProtocol.writeString(out, File(allowedRoot, "huge.bank").absolutePath)
                out.writeLong(AdbDaemonProtocol.MAX_TRANSFER_FILE_BYTES + 1L)
                out.flush()
                assertFalse(input.readBoolean())
                assertTrue(AdbDaemonProtocol.readString(input).contains("too large"))
            }

            // Send truncated/malformed request
            java.net.Socket("127.0.0.1", port).use { s ->
                s.soTimeout = 3_000
                val out = java.io.DataOutputStream(s.getOutputStream())
                out.writeInt(AdbDaemonProtocol.MAGIC)
                out.writeInt(-1)
                out.flush()
            }

            // Subsequent normal ping must still succeed
            val ping = client.ping()
            assertNotNull(ping)
            assertEquals(105, ping!!.version)
        } finally {
            server.stop()
        }
    }

    @Test
    fun `daemon reports allowedPackageName in ping payload`() {
        val secret = "test_secret_token_pkg_check_0123456789abcdef"
        val allowedRoot = tempFolder.newFolder("allowed_root_pkg")
        val server = AdbDaemonServer(
            requestedPort = 0,
            secretToken = secret,
            daemonVersion = 106,
            allowedRoots = listOf(allowedRoot.canonicalPath),
            allowedPackageName = "com.gaijingames.wtm"
        )
        server.startAsync()
        try {
            val client = AdbDaemonClient(portProvider = { server.boundPort }, tokenProvider = { secret })
            val ping = client.ping()
            assertNotNull(ping)
            assertEquals(106, ping!!.version)
            assertEquals("com.gaijingames.wtm", ping.allowedPackage)
        } finally {
            server.stop()
        }
    }

    @Test
    fun `production mode without allowedPackageName fails closed for all file ops`() {
        val secret = "test_secret_token_fail_closed_0123456789abcdef"
        val server = AdbDaemonServer(
            requestedPort = 0,
            secretToken = secret,
            daemonVersion = 107,
            allowedRoots = null,
            allowedPackageName = null
        )
        server.startAsync()
        try {
            val client = AdbDaemonClient(portProvider = { server.boundPort }, tokenProvider = { secret })
            val ping = client.ping()
            assertNotNull(ping)
            assertNull(ping!!.allowedPackage)

            val gamePath = "/storage/emulated/0/Android/data/com.gaijingames.wtm/files/sound/mod.bank"
            val srcFile = tempFolder.newFile("fail_closed_src.bank").apply { writeText("abc") }
            val dstFile = File(tempFolder.root, "fail_closed_dst.bank")

            assertFalse(client.exists(gamePath))
            assertTrue(client.listFiles(gamePath, recursive = false).isFailure)
            assertTrue(client.putFile(srcFile, gamePath).isFailure)
            assertTrue(client.getFile(gamePath, dstFile).isFailure)
            assertTrue(client.deletePath(gamePath).isFailure)
            assertTrue(client.sha256(gamePath).isFailure)
        } finally {
            server.stop()
        }
    }

    @Test
    fun `putFile surfaces server error reply even if client encounters write exception`() {
        val secret = "test_secret_token_early_err_0123456789abcdef"
        val mockServer = java.net.ServerSocket(0, 4, java.net.InetAddress.getByName("127.0.0.1"))
        val clientDone = java.util.concurrent.CountDownLatch(1)
        val serverThread = Thread {
            runCatching {
                mockServer.use { ss ->
                    ss.accept().use { s ->
                        val input = java.io.DataInputStream(java.io.BufferedInputStream(s.getInputStream()))
                        val out = java.io.DataOutputStream(java.io.BufferedOutputStream(s.getOutputStream()))
                        input.readInt() // magic
                        AdbDaemonProtocol.readString(input) // token
                        AdbDaemonProtocol.readString(input) // cmd
                        val argCount = input.readInt()
                        repeat(argCount) { AdbDaemonProtocol.readString(input) }
                        input.readLong() // size
                        out.writeBoolean(false)
                        AdbDaemonProtocol.writeString(out, "file too large (mock)")
                        out.flush()
                        runCatching { s.shutdownOutput() }
                        clientDone.await(2, java.util.concurrent.TimeUnit.SECONDS)
                    }
                }
            }
        }.apply {
            isDaemon = true
            start()
        }
        try {
            val client = AdbDaemonClient(portProvider = { mockServer.localPort }, tokenProvider = { secret })
            val srcFile = tempFolder.newFile("large_mock.bank").apply {
                writeBytes(ByteArray(256 * 1024) { 1 })
            }
            val res = client.putFile(srcFile, "/storage/emulated/0/Android/data/com.gaijingames.wtm/files/sound/big.bank")
            assertTrue(res.isFailure)
            val msg = res.exceptionOrNull()?.message.orEmpty()
            assertTrue("Expected server error message, got: $msg", msg.contains("file too large (mock)"))
        } finally {
            clientDone.countDown()
            runCatching { mockServer.close() }
            serverThread.join(1_000L)
        }
    }
}
