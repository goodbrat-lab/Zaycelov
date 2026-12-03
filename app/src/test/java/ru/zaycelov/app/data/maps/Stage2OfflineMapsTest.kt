package ru.zaycelov.app.data.maps

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream
import java.io.File

class Stage2OfflineMapsTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun southCaucasusCatalog_containsAll15RegionsOfUfoAndSkfo() {
        val all = SouthCaucasusRegionsCatalog.allRegions
        assertEquals(15, all.size)
        assertEquals(7, all.count { it.district == FederalDistrict.SKFO })
        assertEquals(8, all.count { it.district == FederalDistrict.UFO })
    }

    @Test
    fun osmLocalMapParser_extractsTracksShelterbeltsCanalsPowerlinesAndRestrictedZones() {
        val sampleOsm = """
            <?xml version="1.0" encoding="UTF-8"?>
            <osm version="0.6">
              <node id="1" lat="45.1000" lon="42.0000"/>
              <node id="2" lat="45.1050" lon="42.0050"/>
              <node id="3" lat="45.1000" lon="42.0100"/>
              <way id="101">
                <nd ref="1"/><nd ref="2"/>
                <tag k="highway" v="track"/>
              </way>
              <way id="102">
                <nd ref="1"/><nd ref="3"/>
                <tag k="natural" v="tree_row"/>
              </way>
              <way id="103">
                <nd ref="2"/><nd ref="3"/>
                <tag k="waterway" v="canal"/>
              </way>
              <way id="104">
                <nd ref="1"/><nd ref="2"/><nd ref="3"/>
                <tag k="landuse" v="residential"/>
                <tag k="name" v="Хутор Полевой"/>
              </way>
            </osm>
        """.trimIndent()

        val parsed = OsmLocalMapParser.parseStream(ByteArrayInputStream(sampleOsm.toByteArray()))
        assertEquals(1, parsed.tracks.size)
        // tree_row + canal both feed shelterLines for hare/pheasant cover
        assertEquals(2, parsed.shelterLines.size)
        assertEquals(1, parsed.waterways.size)
        assertEquals(1, parsed.restrictedZones.size)
        assertEquals("Хутор Полевой", parsed.restrictedZones.first().name)
    }

    @Test
    fun garminImgParser_parsesUnlockedHeaderAndTreBoundingBox() {
        val file: File = tempFolder.newFile("stavropol_topo.img")
        val blockSize = 512
        val totalBytes = ByteArray(blockSize * 6)

        // Header block (0x000..0x1FF)
        "DSKIMG".toByteArray(Charsets.US_ASCII).copyInto(totalBytes, 0x10)
        "Stavropol Topo".toByteArray(Charsets.UTF_8).copyInto(totalBytes, 0x49)
        totalBytes[0x61] = 9 // 1 << 9 = 512 bytes
        totalBytes[0x62] = 0

        // FAT entry at 0x600: TRE subfile pointing to block 4 (0x800)
        val fatOff = 0x600
        totalBytes[fatOff] = 0x01
        "TRE".toByteArray(Charsets.US_ASCII).copyInto(totalBytes, fatOff + 0x09)
        totalBytes[fatOff + 0x20] = 4 // first block = 4

        // TRE header at block 4 (0x800): Stavropol bounds (N=46.0, E=45.0, S=44.0, W=41.0)
        val treOff = 4 * blockSize
        fun writeInt24LE(off: Int, deg: Double) {
            val units = (deg * 16_777_216.0 / 360.0).toInt()
            totalBytes[off] = (units and 0xFF).toByte()
            totalBytes[off + 1] = ((units shr 8) and 0xFF).toByte()
            totalBytes[off + 2] = ((units shr 16) and 0xFF).toByte()
        }
        writeInt24LE(treOff + 0x15, 46.0) // North
        writeInt24LE(treOff + 0x18, 45.0) // East
        writeInt24LE(treOff + 0x1B, 44.0) // South
        writeInt24LE(treOff + 0x1E, 41.0) // West

        file.writeBytes(totalBytes)

        val info = GarminImgParser.inspect(file.absolutePath, "fallback")
        assertEquals("Stavropol Topo", info.title)
        assertFalse(info.isDrmEncryptedNt)
        assertEquals(1, info.subfileCount)
        assertEquals(44.0, info.minLat, 0.01)
        assertEquals(46.0, info.maxLat, 0.01)
        assertEquals(41.0, info.minLon, 0.01)
        assertEquals(45.0, info.maxLon, 0.01)
        assertTrue(info.statusMessageRu.contains("Garmin .img"))
    }
}
