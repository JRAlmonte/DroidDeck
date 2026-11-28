package com.droiddeck.launcher.stores.romm

import com.droiddeck.launcher.frontend.Library
import java.io.File
import java.security.MessageDigest
import org.json.JSONArray
import org.json.JSONObject
import com.droiddeck.launcher.session.SessionPrefs
import com.droiddeck.launcher.stores.CatalogItem
import com.droiddeck.launcher.stores.CredentialCipher
import com.droiddeck.launcher.stores.Store
import com.droiddeck.launcher.stores.StoreAccounts
import javax.crypto.spec.SecretKeySpec
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

@org.junit.runner.RunWith(org.robolectric.RobolectricTestRunner::class)
@org.robolectric.annotation.Config(sdk = [33], application = android.app.Application::class)
class RommFirmwareTest {
    @get:Rule val tmp = TemporaryFolder()

    private val token = "rmm_" + "0123456789abcdef".repeat(4)
    private val systems = listOf(
        Library.RomSystem("duckstation", listOf("ps1", "psx"), setOf("cue", "chd")),
        Library.RomSystem("retroarch", listOf("segacd", "megacd"), setOf("cue", "chd")),
    )
    private lateinit var roms: File
    private lateinit var rootfs: File

    private val app get() = org.robolectric.RuntimeEnvironment.getApplication()

    @Before fun setUp() {
        roms = tmp.newFolder("ROMs")
        rootfs = tmp.newFolder("linuxfs")
    }

    @After fun tearDown() {
        RommFirmwareState.reset()
        if (StoreAccounts.keys !== CredentialCipher.Keystore) {
            StoreAccounts.clear(app, Store.ROMM)
            StoreAccounts.keys = CredentialCipher.Keystore
            StoreAccounts.keystoreFailed = false
        }
        SessionPrefs.setRomsDir(app, "")
    }

    private fun signIn(server: String) {
        StoreAccounts.keys = CredentialCipher.KeyProvider { SecretKeySpec(ByteArray(32) { it.toByte() }, "AES") }
        StoreAccounts.keystoreFailed = false
        StoreAccounts.write(app, Store.ROMM, JSONObject().put("server", server).put("access_token", token).put("version", "5.4.1"))
        SessionPrefs.setRomsDir(app, roms.path)
    }

    /** A server that holds [bios] as `scph5501.bin` for platform 20. */
    private fun psxServer() = RommFakeServer { request ->
        when {
            request.path == "/api/firmware?platform_id=20" -> 200 to JSONArray().put(entry(7, "scph5501.bin", bios.size, md5(bios))).toString()
            request.path.startsWith("/api/firmware/7/content/") -> 200 to String(bios, Charsets.ISO_8859_1)
            else -> 404 to "{}"
        }
    }

    private fun md5(data: ByteArray) = MessageDigest.getInstance("MD5").digest(data).joinToString("") { "%02x".format(it) }

    private fun entry(id: Int, name: String, size: Int, md5: String = "") =
        JSONObject().put("id", id).put("file_name", name).put("file_size_bytes", size).put("md5_hash", md5)

    @Test fun theServersListLeavesOutWhatCannotBePlaced() {
        val files = RommFirmware.files(JSONArray()
            .put(entry(1, "scph5501.bin", 524288, "490f666e1afb15b7362b406ed1cea246"))
            .put(entry(2, "../escape.bin", 4))
            .put(entry(3, "gone.bin", 4).put("missing_from_fs", true))
            .put(entry(4, "SCPH5501.BIN", 524288))
            .put(JSONObject().put("id", 5)))
        assertEquals(listOf("scph5501.bin"), files.map { it.name })
        assertEquals("1", files.single().id)
        assertEquals(524288L, files.single().size)
        assertEquals("490f666e1afb15b7362b406ed1cea246", files.single().md5)
        assertTrue(RommFirmware.files(null).isEmpty())
    }

    @Test fun aStandaloneEmulatorReadsTheBiosFolderOfItsSystem() {
        assertEquals(File(roms, "psx/bios"), RommFirmware.directory(roms, rootfs, "psx", systems))
        File(roms, "ps1/BIOS").mkdirs()
        assertEquals(File(roms, "ps1/BIOS"), RommFirmware.directory(roms, rootfs, "psx", systems))
    }

    @Test fun retroArchReadsItsSystemFolder() {
        assertEquals(File(rootfs, "root/.config/retroarch/system"), RommFirmware.directory(roms, rootfs, "segacd", systems))
    }

    @Test fun aPlatformNothingPlaysTakesNone() {
        assertNull(RommFirmware.directory(roms, rootfs, "3do", systems))
        assertNull(RommFirmware.directory(roms, rootfs, "neogeoaes", systems))
    }

    @Test fun onlyFilesThatAreNotHereInFullAreMissing() {
        val files = RommFirmware.files(JSONArray().put(entry(1, "scph5501.bin", 8)).put(entry(2, "scph1001.bin", 8)).put(entry(3, "scph7001.bin", 8)))
        File(roms, "psx/bios").mkdirs()
        File(roms, "psx/bios/scph5501.bin").writeBytes(ByteArray(8))
        File(roms, "psx/bios/scph1001.bin").writeBytes(ByteArray(3))
        assertEquals(listOf("scph1001.bin", "scph7001.bin"), RommFirmware.missing(files, roms, rootfs, "psx", systems).map { it.first.name })
        assertEquals(File(roms, "psx/bios/scph7001.bin"), RommFirmware.missing(files, roms, rootfs, "psx", systems).last().second)
    }

    @Test fun aFileIsKeptOnlyWhenItIsTheOneRommHolds() {
        val data = ByteArray(5000) { (it % 251).toByte() }
        RommFakeServer { request ->
            if (request.path.startsWith("/api/firmware/7/content/")) 200 to String(data, Charsets.ISO_8859_1) else 404 to "{}"
        }.use { server ->
            val to = File(roms, "psx/bios/scph 5501.bin")
            assertNull(RommFirmware.fetch(server.address, token, RommFirmwareFile("7", "scph 5501.bin", 5000, md5(data).uppercase()), to))
            assertArrayEquals(data, to.readBytes())
            assertEquals(listOf("GET /api/firmware/7/content/scph%205501.bin"), server.paths())
            assertEquals("Bearer $token", server.seen.single().authorization)

            val other = File(roms, "psx/bios/other.bin")
            assertEquals(RommFirmware.Problem.MISMATCH, RommFirmware.fetch(server.address, token, RommFirmwareFile("7", "other.bin", 5000, md5(ByteArray(1))), other))
            assertEquals(RommFirmware.Problem.MISMATCH, RommFirmware.fetch(server.address, token, RommFirmwareFile("7", "other.bin", 4000, ""), other))
            assertEquals(RommFirmware.Problem.DOWNLOAD, RommFirmware.fetch(server.address, token, RommFirmwareFile("8", "other.bin", 5000, ""), other))
            assertFalse(other.exists())
            assertEquals(listOf("scph 5501.bin"), File(roms, "psx/bios").list()!!.toList())
        }
    }

    private val bios = ByteArray(5000) { (it * 7 % 251).toByte() }

    /** Answers with [bios] from the offset a `Range` header asks for, and stops after [drop] bytes while that is set. */
    private fun holding(drop: () -> Int = { 0 }) = RommFakeServer { request ->
        request.cut = drop()
        val from = Regex("bytes=(\\d+)-").find(request.range)?.groupValues?.get(1)?.toInt()
        when {
            !request.path.startsWith("/api/firmware/7/content/") -> 404 to "{}"
            from == null -> 200 to String(bios, Charsets.ISO_8859_1)
            from >= bios.size -> 416 to ""
            else -> 206 to String(bios, from, bios.size - from, Charsets.ISO_8859_1)
        }
    }

    private fun quickly(block: () -> Unit) {
        RommFirmware.retryMs = 1
        try { block() } finally { RommFirmware.retryMs = 2_000 }
    }

    @Test fun aDownloadThatDropsCarriesOnFromWhatCame() = quickly {
        var drop = 1700
        holding { drop.also { drop = 0 } }.use { server ->
            val to = File(roms, "psx/bios/scph5501.bin")
            assertNull(RommFirmware.fetch(server.address, token, RommFirmwareFile("7", "scph5501.bin", 5000, md5(bios)), to))
            assertArrayEquals(bios, to.readBytes())
            assertEquals(listOf("", "bytes=1700-"), server.seen.map { it.range })
            assertEquals(listOf("scph5501.bin"), File(roms, "psx/bios").list()!!.toList())
        }
    }

    @Test fun whatAFailedDownloadLeavesIsCarriedOnFromByTheNext() = quickly {
        var drop = 1000
        holding { drop }.use { server ->
            val file = RommFirmwareFile("7", "scph5501.bin", 5000, md5(bios))
            val to = File(roms, "psx/bios/scph5501.bin")
            assertEquals(RommFirmware.Problem.DOWNLOAD, RommFirmware.fetch(server.address, token, file, to))
            assertEquals(listOf("", "bytes=1000-", "bytes=2000-", "bytes=3000-"), server.seen.map { it.range })
            assertFalse(to.exists())
            assertArrayEquals(bios.copyOfRange(0, 4000), File(roms, "psx/bios/.scph5501.bin.part").readBytes())

            drop = 0
            assertNull(RommFirmware.fetch(server.address, token, file, to))
            assertEquals("bytes=4000-", server.seen.last().range)
            assertArrayEquals(bios, to.readBytes())
            assertEquals(listOf("scph5501.bin"), File(roms, "psx/bios").list()!!.toList())
        }
    }

    @Test fun aPartOfAnotherFileIsDroppedAndTheFileAskedForWhole() {
        holding().use { server ->
            val file = RommFirmwareFile("7", "scph5501.bin", 5000, md5(bios))
            val to = File(roms, "psx/bios/scph5501.bin").apply { parentFile!!.mkdirs() }
            val part = File(roms, "psx/bios/.scph5501.bin.part")
            part.writeBytes(ByteArray(1200) { 9 })
            assertNull(RommFirmware.fetch(server.address, token, file, to))
            assertEquals(listOf("bytes=1200-", ""), server.seen.map { it.range })
            assertArrayEquals(bios, to.readBytes())

            to.delete()
            part.writeBytes(ByteArray(5000) { 9 })
            assertNull(RommFirmware.fetch(server.address, token, file, to))
            assertEquals(3, server.seen.size)
            assertArrayEquals(bios, to.readBytes())

            to.delete()
            part.writeBytes(bios)
            assertNull(RommFirmware.fetch(server.address, token, file, to))
            assertEquals(3, server.seen.size)
            assertArrayEquals(bios, to.readBytes())
            assertEquals(listOf("scph5501.bin"), File(roms, "psx/bios").list()!!.toList())
        }
    }

    @Test fun aFileWithNoHashIsNotCarriedOnFromOneTryToTheNext() = quickly {
        var drop = 0
        holding { drop }.use { server ->
            val file = RommFirmwareFile("7", "scph5501.bin", 5000, "")
            val to = File(roms, "psx/bios/scph5501.bin").apply { parentFile!!.mkdirs() }
            File(roms, "psx/bios/.scph5501.bin.part").writeBytes(ByteArray(1200) { 9 })
            assertNull(RommFirmware.fetch(server.address, token, file, to))
            assertEquals(listOf(""), server.seen.map { it.range })
            assertArrayEquals(bios, to.readBytes())

            to.delete()
            drop = 1000
            assertEquals(RommFirmware.Problem.DOWNLOAD, RommFirmware.fetch(server.address, token, file, to))
            assertEquals(5, server.seen.size)
            assertTrue(File(roms, "psx/bios").list()!!.isEmpty())
        }
    }

    @Test fun aRefusalPartWayLeavesNothingBehind() = quickly {
        var requests = 0
        RommFakeServer { request ->
            request.cut = 1000
            if (++requests == 1) 200 to String(bios, Charsets.ISO_8859_1) else 503 to "{}"
        }.use { server ->
            val to = File(roms, "psx/bios/scph5501.bin")
            assertEquals(RommFirmware.Problem.DOWNLOAD, RommFirmware.fetch(server.address, token, RommFirmwareFile("7", "scph5501.bin", 5000, md5(bios)), to))
            assertEquals(2, server.seen.size)
            assertTrue(File(roms, "psx/bios").list()!!.isEmpty())
        }
    }

    @Test fun whatAPlatformLacksIsFetchedUnaskedOncePerRun() {
        psxServer().use { server ->
            signIn(server.address)
            RommFirmwareState.ensure(app, "psx", "20")
            assertArrayEquals(bios, File(roms, "psx/bios/scph5501.bin").readBytes())
            assertEquals(listOf("GET /api/firmware?platform_id=20", "GET /api/firmware/7/content/scph5501.bin", "GET /api/firmware?platform_id=20"), server.paths())
            assertTrue(RommFirmwareState.looked("20"))

            RommFirmwareState.ensure(app, "psx", "20")
            assertEquals(3, server.seen.size)
            RommFirmwareState.reset()
            RommFirmwareState.ensure(app, "psx", "20")
            assertEquals(4, server.seen.size)
        }
    }

    @Test fun aPlatformIsAskedAgainWhileNothingHereCouldPlaceItsFiles() {
        psxServer().use { server ->
            signIn(server.address)
            RommFirmwareState.ensure(app, "3do", "20")
            assertFalse(RommFirmwareState.looked("20"))
            SessionPrefs.setRomsDir(app, "")
            RommFirmwareState.ensure(app, "psx", "20")
            assertFalse(RommFirmwareState.looked("20"))
            assertTrue(File(roms, "psx/bios").list().isNullOrEmpty())
        }
    }

    @Test fun aGameStartsOnceItsPlatformsBiosHasCome() {
        psxServer().use { server ->
            signIn(server.address)
            val item = CatalogItem(Store.ROMM, "7", "Game", null, extra = mapOf(RommCatalog.PLATFORM to "psx", RommCatalog.PLATFORM_ID to "20"))
            RommInstalls.record(app, RommInstalls.Entry("7", "psx/Game.chd", "duckstation", item = item))
            try {
                var started = false
                RommSync.beforeLaunch(app, "duckstation", "/root/ROMs/psx/Game.chd") { started = File(roms, "psx/bios/scph5501.bin").isFile }
                repeat(100) { if (!started) { Thread.sleep(50); org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle() } }
                assertTrue(started)
                assertEquals("GET /api/firmware/7/content/scph5501.bin", server.paths()[1])
            } finally {
                RommActivity.rest(app)
                RommInstalls.clear(app)
            }
        }
    }
}
