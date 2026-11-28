package com.droiddeck.launcher.stores.romm

import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** Writes a save index the way LibHac lays one out: a 0x40-byte save attribute as each key, an indexer value after it. */
internal fun writeRyujinxIndex(config: File, saves: List<RyujinxSaves.Save>) {
    val buf = ByteBuffer.allocate(12 + saves.size * (12 + 0x40 + 0x40)).order(ByteOrder.LITTLE_ENDIAN)
    buf.putInt(0x564B4D49).putInt(0).putInt(saves.size)
    for (save in saves) {
        buf.putInt(0x4E454D49).putInt(0x40).putInt(0x40)
        val key = buf.position()
        buf.putLong(save.programId)
        buf.putLong(java.lang.Long.parseUnsignedLong(save.user.substring(0, 16), 16))
        buf.putLong(java.lang.Long.parseUnsignedLong(save.user.substring(16), 16))
        buf.putLong(0)
        buf.put(save.type.toByte())
        buf.position(key + 0x40)
        buf.putLong(save.saveId).putLong(0x10000)
        buf.position(key + 0x80)
    }
    File(config, RyujinxSaves.INDEX).apply { parentFile!!.mkdirs(); writeBytes(buf.array()) }
}

class RyujinxSavesTest {
    @get:Rule val tmp = TemporaryFolder()

    private val game = 0x0100F2C0115B6000L
    private val other = 0x01006F8002326000L
    private val second = "00000000000000020000000000000005"

    private fun config(): File {
        val config = tmp.newFolder()
        writeRyujinxIndex(config, listOf(
            RyujinxSaves.Save(game, RyujinxSaves.DEFAULT_USER, RyujinxSaves.ACCOUNT, 1),
            RyujinxSaves.Save(other, RyujinxSaves.DEFAULT_USER, RyujinxSaves.ACCOUNT, 2),
            RyujinxSaves.Save(game, second, RyujinxSaves.ACCOUNT, 3),
            RyujinxSaves.Save(game, "0".repeat(32), RyujinxSaves.DEVICE, 0xA),
            RyujinxSaves.Save(game, "0".repeat(32), 2, 0xB),
        ))
        for (id in listOf("0000000000000001", "0000000000000002", "0000000000000003", "000000000000000A", "000000000000000b")) File(config, "bis/user/save/$id/0").mkdirs()
        return config
    }

    @Test fun theIndexSaysWhichGameUserAndKindEachSaveIs() {
        val saves = RyujinxSaves.index(File(config(), RyujinxSaves.INDEX))
        assertEquals(5, saves.size)
        assertEquals(game, saves[2].programId)
        assertEquals(second, saves[2].user)
        assertEquals(RyujinxSaves.ACCOUNT, saves[2].type)
        assertEquals(3L, saves[2].saveId)
    }

    @Test fun aGamesAccountSaveForTheLastProfileAndItsDeviceSaveAreSynced() {
        val config = config()
        val folders = RyujinxSaves.folders(config, "0100F2C0115B6000")
        assertEquals(mapOf(
            "0100F2C0115B6000-account" to File(config, "bis/user/save/0000000000000001/0"),
            "0100F2C0115B6000-device" to File(config, "bis/user/save/000000000000000A/0"),
        ), folders)
        File(config, "system").mkdirs()
        File(config, "system/Profiles.json").writeText("{\n  \"profiles\": [],\n  \"last_opened\": \"$second\"\n}")
        assertEquals(File(config, "bis/user/save/0000000000000003/0"), RyujinxSaves.folders(config, "0100F2C0115B6000")["0100F2C0115B6000-account"])
    }

    @Test fun aSaveTheIndexListsButRyujinxHasNoFolderForIsLeftOut() {
        val config = config()
        File(config, "bis/user/save/000000000000000A").deleteRecursively()
        assertEquals(setOf("0100F2C0115B6000-account"), RyujinxSaves.folders(config, "0100F2C0115B6000").keys)
        assertTrue(RyujinxSaves.folders(config, "0100000000010000").isEmpty())
        assertTrue(RyujinxSaves.folders(config, "ULUS10336").isEmpty())
    }

    @Test fun anIndexThatIsNotWholeListsNothing() {
        val config = config()
        val index = File(config, RyujinxSaves.INDEX)
        val bytes = index.readBytes()
        index.writeBytes(bytes.copyOf(bytes.size - 4))
        assertTrue(RyujinxSaves.index(index).isEmpty())
        index.writeBytes(bytes.copyOf().also { ByteBuffer.wrap(it).order(ByteOrder.LITTLE_ENDIAN).putInt(8, Int.MAX_VALUE) })
        assertTrue(RyujinxSaves.index(index).isEmpty())
        index.writeBytes(bytes.copyOf().also { ByteBuffer.wrap(it).order(ByteOrder.LITTLE_ENDIAN).putInt(16, 0x7FFFFFF0) })
        assertTrue(RyujinxSaves.index(index).isEmpty())
        index.writeBytes(bytes.copyOf().also { it[0] = 0 })
        assertTrue(RyujinxSaves.index(index).isEmpty())
        assertTrue(RyujinxSaves.index(File(config, "missing.arc")).isEmpty())
    }
}
