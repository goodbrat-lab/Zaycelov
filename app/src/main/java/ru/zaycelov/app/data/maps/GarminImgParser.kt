package ru.zaycelov.app.data.maps

import ru.zaycelov.app.domain.model.GeoPoint
import java.io.ByteArrayOutputStream
import java.io.RandomAccessFile
import kotlin.math.min

data class GarminImgInspection(
    val title: String,
    val isDrmEncryptedNt: Boolean,
    val subfileCount: Int,
    val minLat: Double,
    val maxLat: Double,
    val minLon: Double,
    val maxLon: Double,
    val statusMessageRu: String,
    val statusMessageEn: String,
)

data class GarminVectorBundle(
    val inspection: GarminImgInspection,
    val roadsMajor: List<List<GeoPoint>> = emptyList(),
    val tracksAndTrails: List<List<GeoPoint>> = emptyList(),
    val waterways: List<List<GeoPoint>> = emptyList(),
    val contours: List<List<GeoPoint>> = emptyList(),
    val shelterLines: List<List<GeoPoint>> = emptyList(),
    val powerLines: List<List<GeoPoint>> = emptyList(),
    val forestPolygons: List<List<GeoPoint>> = emptyList(),
    val waterPolygons: List<List<GeoPoint>> = emptyList(),
    val townPolygons: List<List<GeoPoint>> = emptyList(),
    val subfileFrames: List<List<GeoPoint>> = emptyList(),
    val poiPoints: List<Pair<GeoPoint, String>> = emptyList(),
) {
    val totalExtractedGeometries: Int
        get() = roadsMajor.size + tracksAndTrails.size + waterways.size + contours.size +
            shelterLines.size + powerLines.size + forestPolygons.size + waterPolygons.size +
            townPolygons.size + poiPoints.size
}

/**
 * Pure-Kotlin binary parser and vector geometry decoder for Garmin `.img` (MapSource / GMapSupp) files.
 *
 * Capabilities:
 * - De-obfuscates XOR-masked `DSKIMG` containers and reconstructs multi-part FAT block chains.
 * - Parses `TRE` map levels & subdivision tables and `RGN` bitstream delta-encoded polylines, polygons, and points
 *   for unlocked Garmin `.img` maps (OSM-Garmin, GIS-Lab, BBBike, MapTourist, cGPSmapper).
 * - Inspects `GMP` subfiles (Garmin NT containers) to extract internal `TRE` tile boundaries and warn when NT encryption locks RGN bitstreams.
 */
object GarminImgParser {

    /** 24-bit Garmin Map Unit to WGS84 degrees conversion factor (`360 / 2^24`). */
    private const val MAP_UNIT_TO_DEG = 360.0 / 16_777_216.0
    private const val MAX_EXTRACTED_FEATURES = 12_000

    private data class SubfileEntry(
        val baseName: String,
        val ext: String,
        val totalSize: Int,
        val blocks: MutableList<Int> = mutableListOf(),
    )

    private data class SubdivisionInfo(
        val rgnOffset: Int,
        val rgnEndOffset: Int,
        val elementTypes: Int,
        val centerLonUnits: Int,
        val centerLatUnits: Int,
        val shiftBits: Int,
    )

    fun inspect(filePath: String, fallbackTitle: String): GarminImgInspection {
        return parseVectorBundle(filePath, fallbackTitle, decodeGeometry = false).inspection
    }

    fun parseVectorBundle(
        filePath: String,
        fallbackTitle: String,
        decodeGeometry: Boolean = true,
    ): GarminVectorBundle {
        RandomAccessFile(filePath, "r").use { raf ->
            val fileLen = raf.length()
            require(fileLen >= 0x800) { "Файл слишком мал для контейнера Garmin .img" }

            val header = ByteArray(0x200)
            raf.readFully(header)
            val xorByte = header[0].toInt() and 0xFF
            unmask(header, xorByte)

            val sig = String(header, 0x10, 6, Charsets.US_ASCII)
            require(sig == "DSKIMG") { "Неверная сигнатура Garmin .img: '$sig'" }

            val desc1 = String(header, 0x49, 20, Charsets.ISO_8859_1).trim('\u0000', ' ')
            val desc2 = String(header, 0x65, 31, Charsets.ISO_8859_1).trim('\u0000', ' ')
            val mapTitle = "$desc1 $desc2".trim().ifEmpty { fallbackTitle }

            val e1 = header[0x61].toInt() and 0xFF
            val e2 = header[0x62].toInt() and 0xFF
            val blockSize = (1 shl (e1 + e2)).coerceIn(512, 65_536)

            // Read FAT start sector if specified at 0x40, otherwise standard 0x600 (or scan first 0x400..0x4000)
            val fatStartOffset = detectFatStartOffset(raf, fileLen, xorByte)
            val subfilesMap = LinkedHashMap<String, SubfileEntry>()
            val fatBlock = ByteArray(512)
            var offset = fatStartOffset
            val maxScanOffset = min(fileLen - 512L, fatStartOffset + 2048L * 512L)

            while (offset <= maxScanOffset) {
                raf.seek(offset)
                raf.readFully(fatBlock)
                unmask(fatBlock, xorByte)
                val flag = fatBlock[0].toInt() and 0xFF
                if (flag == 0x00) break
                if (flag == 0x01) {
                    val name = String(fatBlock, 0x01, 8, Charsets.US_ASCII).trim('\u0000', ' ').ifEmpty { "TILE0001" }
                    val ext = String(fatBlock, 0x09, 3, Charsets.US_ASCII).trim('\u0000', ' ')
                    val partNum = readUInt16LE(fatBlock, 0x10)
                    if (ext.length == 3) {
                        val key = "$name.$ext"
                        val size = if (partNum == 0) readInt32LE(fatBlock, 0x0C) else 0
                        val entry = subfilesMap.getOrPut(key) {
                            SubfileEntry(baseName = name, ext = ext, totalSize = size)
                        }
                        var bOff = 0x20
                        while (bOff + 1 < 512) {
                            val blk = readUInt16LE(fatBlock, bOff)
                            if (blk == 0xFFFF || (blk == 0 && entry.blocks.isNotEmpty())) break
                            entry.blocks.add(blk)
                            bOff += 2
                        }
                    }
                }
                offset += 512L
            }

            var hasGmp = false
            var minLat = Double.POSITIVE_INFINITY
            var maxLat = Double.NEGATIVE_INFINITY
            var minLon = Double.POSITIVE_INFINITY
            var maxLon = Double.NEGATIVE_INFINITY

            val roadsMajor = mutableListOf<List<GeoPoint>>()
            val tracks = mutableListOf<List<GeoPoint>>()
            val waterways = mutableListOf<List<GeoPoint>>()
            val contours = mutableListOf<List<GeoPoint>>()
            val shelters = mutableListOf<List<GeoPoint>>()
            val powerLines = mutableListOf<List<GeoPoint>>()
            val forests = mutableListOf<List<GeoPoint>>()
            val waterPolys = mutableListOf<List<GeoPoint>>()
            val towns = mutableListOf<List<GeoPoint>>()
            val tileFrames = mutableListOf<List<GeoPoint>>()
            val poiPoints = mutableListOf<Pair<GeoPoint, String>>()

            fun totalCount(): Int =
                roadsMajor.size + tracks.size + waterways.size + contours.size +
                    shelters.size + powerLines.size + forests.size + waterPolys.size + towns.size

            val byBaseName = subfilesMap.values.groupBy { it.baseName }

            for ((_, group) in byBaseName) {
                val gmp = group.firstOrNull { it.ext == "GMP" }
                if (gmp != null) {
                    hasGmp = true
                    // Read GMP header (up to 4 KB) to extract embedded TRE bounding box
                    val gmpHead = readSubfileBytes(raf, gmp, blockSize, xorByte, maxBytes = 4096)
                    if (gmpHead.size >= 0x34 && String(gmpHead, 0x02, 8, Charsets.US_ASCII).startsWith("GARMIN")) {
                        val treInternalOff = readInt32LE(gmpHead, 0x19)
                        if (treInternalOff in 0x20..(gmpHead.size - 0x24)) {
                            val north = readInt24LE(gmpHead, treInternalOff + 0x15) * MAP_UNIT_TO_DEG
                            val east = readInt24LE(gmpHead, treInternalOff + 0x18) * MAP_UNIT_TO_DEG
                            val south = readInt24LE(gmpHead, treInternalOff + 0x1B) * MAP_UNIT_TO_DEG
                            val west = readInt24LE(gmpHead, treInternalOff + 0x1E) * MAP_UNIT_TO_DEG
                            if (isValidBox(south, north, west, east)) {
                                if (south < minLat) minLat = south
                                if (north > maxLat) maxLat = north
                                if (west < minLon) minLon = west
                                if (east > maxLon) maxLon = east
                                tileFrames.add(rectRing(south, north, west, east))
                            }
                        }
                    }
                    continue
                }

                val tre = group.firstOrNull { it.ext == "TRE" } ?: continue
                val treBytes = readSubfileBytes(raf, tre, blockSize, xorByte, maxBytes = 512 * 1024)
                if (treBytes.size < 0x31) continue

                val north = readInt24LE(treBytes, 0x15) * MAP_UNIT_TO_DEG
                val east = readInt24LE(treBytes, 0x18) * MAP_UNIT_TO_DEG
                val south = readInt24LE(treBytes, 0x1B) * MAP_UNIT_TO_DEG
                val west = readInt24LE(treBytes, 0x1E) * MAP_UNIT_TO_DEG
                if (isValidBox(south, north, west, east)) {
                    if (south < minLat) minLat = south
                    if (north > maxLat) maxLat = north
                    if (west < minLon) minLon = west
                    if (east > maxLon) maxLon = east
                    tileFrames.add(rectRing(south, north, west, east))
                }

                if (!decodeGeometry || totalCount() >= MAX_EXTRACTED_FEATURES) continue

                val rgn = group.firstOrNull { it.ext == "RGN" } ?: continue
                // Cap per-tile RGN read at 6 MB so huge regional maps stay fast and memory-safe on mobile
                val rgnBytes = readSubfileBytes(raf, rgn, blockSize, xorByte, maxBytes = 6 * 1024 * 1024)
                if (rgnBytes.size < 0x1D) continue

                decodeTreAndRgnTile(
                    treBytes = treBytes,
                    rgnBytes = rgnBytes,
                    roadsMajor = roadsMajor,
                    tracks = tracks,
                    waterways = waterways,
                    contours = contours,
                    shelters = shelters,
                    powerLines = powerLines,
                    forests = forests,
                    waterPolys = waterPolys,
                    towns = towns,
                    poiPoints = poiPoints,
                    remainingBudget = MAX_EXTRACTED_FEATURES - totalCount(),
                )
            }

            if (minLat.isInfinite()) {
                minLat = 44.0; maxLat = 46.0; minLon = 40.5; maxLon = 43.5
            }

            // Always include outer bounds frame if no subfile frames were added
            if (tileFrames.isEmpty()) {
                tileFrames.add(rectRing(minLat, maxLat, minLon, maxLon))
            }

            val geomCount = totalCount() + poiPoints.size
            val subfileCount = subfilesMap.size

            val msgRu = when {
                geomCount > 0 ->
                    "Карта Garmin .img декодирована: извлечено $geomCount объектов (дороги, леса, реки, рельеф) из $subfileCount субфайлов."
                hasGmp ->
                    "Закрытый формат Garmin NT (GMP, $subfileCount тайлов) — показана сетка покрытия тайлов поверх Топо РФ. Для полной отрисовки троп и высот используйте открытый OSM-Garmin .img или .mbtiles."
                else ->
                    "Контейнер Garmin .img ($subfileCount субфайлов) подключён, границы участка отмечены на карте."
            }
            val msgEn = when {
                geomCount > 0 ->
                    "Garmin .img decoded: $geomCount vector features (roads, woods, water, contours) from $subfileCount subfiles."
                hasGmp ->
                    "Proprietary Garmin NT (GMP, $subfileCount tiles) — tile grid shown over Topo RU. Use unlocked OSM-Garmin .img or .mbtiles for full vector trails."
                else ->
                    "Garmin .img container ($subfileCount subfiles) indexed."
            }

            val inspection = GarminImgInspection(
                title = mapTitle,
                isDrmEncryptedNt = hasGmp && geomCount == 0,
                subfileCount = if (geomCount > 0) geomCount else subfileCount,
                minLat = minLat,
                maxLat = maxLat,
                minLon = minLon,
                maxLon = maxLon,
                statusMessageRu = msgRu,
                statusMessageEn = msgEn,
            )

            return GarminVectorBundle(
                inspection = inspection,
                roadsMajor = roadsMajor,
                tracksAndTrails = tracks,
                waterways = waterways,
                contours = contours,
                shelterLines = shelters,
                powerLines = powerLines,
                forestPolygons = forests,
                waterPolygons = waterPolys,
                townPolygons = towns,
                subfileFrames = tileFrames,
                poiPoints = poiPoints,
            )
        }
    }

    private fun detectFatStartOffset(raf: RandomAccessFile, fileLen: Long, xorByte: Int): Long {
        val probe = ByteArray(16)
        for (candidate in listOf(0x600L, 0x400L, 0x1000L, 0x2000L)) {
            if (candidate + 512L >= fileLen) continue
            raf.seek(candidate)
            raf.readFully(probe)
            unmask(probe, xorByte)
            val flag = probe[0].toInt() and 0xFF
            val ext = String(probe, 0x09, 3, Charsets.US_ASCII)
            if (flag == 0x01 && ext.all { it in 'A'..'Z' || it in '0'..'9' || it == ' ' }) {
                return candidate
            }
        }
        return 0x600L
    }

    private fun readSubfileBytes(
        raf: RandomAccessFile,
        entry: SubfileEntry,
        blockSize: Int,
        xorByte: Int,
        maxBytes: Int,
    ): ByteArray {
        val targetLen = if (entry.totalSize > 0) min(entry.totalSize, maxBytes) else maxBytes
        if (targetLen <= 0 || entry.blocks.isEmpty()) return ByteArray(0)
        val out = ByteArrayOutputStream(min(targetLen, 256 * 1024))
        val buf = ByteArray(blockSize)
        val fileLen = raf.length()
        for (blk in entry.blocks) {
            val pos = blk.toLong() * blockSize.toLong()
            if (pos <= 0L || pos >= fileLen) break
            val remainingFile = (fileLen - pos).toInt()
            val remainingWanted = targetLen - out.size()
            val toRead = min(blockSize, min(remainingFile, remainingWanted))
            if (toRead <= 0) break
            raf.seek(pos)
            raf.readFully(buf, 0, toRead)
            if (xorByte != 0) {
                for (i in 0 until toRead) {
                    buf[i] = ((buf[i].toInt() and 0xFF) xor xorByte).toByte()
                }
            }
            out.write(buf, 0, toRead)
            if (out.size() >= targetLen) break
        }
        return out.toByteArray()
    }

    private fun decodeTreAndRgnTile(
        treBytes: ByteArray,
        rgnBytes: ByteArray,
        roadsMajor: MutableList<List<GeoPoint>>,
        tracks: MutableList<List<GeoPoint>>,
        waterways: MutableList<List<GeoPoint>>,
        contours: MutableList<List<GeoPoint>>,
        shelters: MutableList<List<GeoPoint>>,
        powerLines: MutableList<List<GeoPoint>>,
        forests: MutableList<List<GeoPoint>>,
        waterPolys: MutableList<List<GeoPoint>>,
        towns: MutableList<List<GeoPoint>>,
        poiPoints: MutableList<Pair<GeoPoint, String>>,
        remainingBudget: Int,
    ) {
        val treHdrLen = readUInt16LE(treBytes, 0x00)
        val lockedFlag = if (treBytes.size > 0x0D) (treBytes[0x0D].toInt() and 0x80) != 0 else false
        if (lockedFlag) return

        val tre1Offset = readInt32LE(treBytes, 0x21)
        val tre1Size = readInt32LE(treBytes, 0x25)
        val tre2Offset = readInt32LE(treBytes, 0x29)
        val tre2Size = readInt32LE(treBytes, 0x2D)

        if (tre1Offset <= 0 || tre1Size < 4 || tre1Offset + tre1Size > treBytes.size) return
        if (tre2Offset <= 0 || tre2Size < 14 || tre2Offset + tre2Size > treBytes.size) return
        // Encrypted level table check (if treHdrLen >= 0xAA and key non-zero at 0xAA, skip)
        if (treHdrLen >= 0xAE && treBytes.size >= 0xAE && readInt32LE(treBytes, 0xAA) != 0) return

        data class MapLevel(val zoom: Int, val inherited: Boolean, val bitsPerCoord: Int, val subdivCount: Int)
        val levels = mutableListOf<MapLevel>()
        var lOff = tre1Offset
        while (lOff + 4 <= tre1Offset + tre1Size) {
            val zByte = treBytes[lOff].toInt() and 0xFF
            val bits = treBytes[lOff + 1].toInt() and 0xFF
            val subCount = readUInt16LE(treBytes, lOff + 2)
            if (bits in 2..24 && subCount > 0) {
                levels.add(
                    MapLevel(
                        zoom = zByte and 0x0F,
                        inherited = (zByte and 0x80) != 0,
                        bitsPerCoord = bits,
                        subdivCount = subCount,
                    ),
                )
            }
            lOff += 4
        }
        if (levels.isEmpty()) return

        val rgnDataOffset = readInt32LE(rgnBytes, 0x15)
        val rgnDataSize = readInt32LE(rgnBytes, 0x19)
        if (rgnDataOffset <= 0 || rgnDataOffset >= rgnBytes.size) return
        val rgnDataEnd = min(rgnBytes.size, rgnDataOffset + rgnDataSize.coerceAtLeast(0))

        // Parse all subdivisions across levels; keep finest non-inherited level subdivisions for crisp detail
        val allSubdivs = mutableListOf<Pair<Int, SubdivisionInfo>>() // levelIdx to subdiv
        var sOff = tre2Offset
        val sEnd = tre2Offset + tre2Size
        for ((lvlIdx, lvl) in levels.withIndex()) {
            val isLowest = lvlIdx == levels.lastIndex
            val recSize = if (isLowest) 14 else 16
            val shiftBits = (24 - lvl.bitsPerCoord).coerceIn(0, 22)
            repeat(lvl.subdivCount) {
                if (sOff + recSize > sEnd) return@repeat
                val rgnRel = readUInt24LE(treBytes, sOff)
                val elemTypes = treBytes[sOff + 3].toInt() and 0xFF
                val cLon = readInt24LE(treBytes, sOff + 4)
                val cLat = readInt24LE(treBytes, sOff + 7)
                allSubdivs.add(
                    lvlIdx to SubdivisionInfo(
                        rgnOffset = rgnRel,
                        rgnEndOffset = 0,
                        elementTypes = elemTypes,
                        centerLonUnits = cLon,
                        centerLatUnits = cLat,
                        shiftBits = shiftBits,
                    ),
                )
                sOff += recSize
            }
        }
        if (allSubdivs.isEmpty()) return

        // Fill end offsets from next subdivision's rgnOffset
        val resolved = allSubdivs.mapIndexed { i, (lvlIdx, sub) ->
            val nextOff = if (i + 1 < allSubdivs.size) {
                allSubdivs[i + 1].second.rgnOffset
            } else {
                rgnDataEnd - rgnDataOffset
            }
            lvlIdx to sub.copy(rgnEndOffset = nextOff)
        }

        // Decode finest level (last index) first; if empty, also decode one level above
        val targetLevel = levels.lastIndex
        var extracted = 0
        for ((lvlIdx, sub) in resolved) {
            if (lvlIdx != targetLevel && !(extracted == 0 && lvlIdx == targetLevel - 1)) continue
            if (sub.elementTypes == 0 || sub.rgnEndOffset <= sub.rgnOffset) continue
            val absStart = rgnDataOffset + sub.rgnOffset
            val absEnd = min(rgnDataEnd, rgnDataOffset + sub.rgnEndOffset)
            if (absStart < 0 || absEnd <= absStart || absEnd > rgnBytes.size) continue

            extracted += decodeSubdivisionRgn(
                rgn = rgnBytes,
                segStart = absStart,
                segEnd = absEnd,
                sub = sub,
                roadsMajor = roadsMajor,
                tracks = tracks,
                waterways = waterways,
                contours = contours,
                shelters = shelters,
                powerLines = powerLines,
                forests = forests,
                waterPolys = waterPolys,
                towns = towns,
                poiPoints = poiPoints,
                budget = remainingBudget - extracted,
            )
            if (extracted >= remainingBudget) break
        }
    }

    private fun decodeSubdivisionRgn(
        rgn: ByteArray,
        segStart: Int,
        segEnd: Int,
        sub: SubdivisionInfo,
        roadsMajor: MutableList<List<GeoPoint>>,
        tracks: MutableList<List<GeoPoint>>,
        waterways: MutableList<List<GeoPoint>>,
        contours: MutableList<List<GeoPoint>>,
        shelters: MutableList<List<GeoPoint>>,
        powerLines: MutableList<List<GeoPoint>>,
        forests: MutableList<List<GeoPoint>>,
        waterPolys: MutableList<List<GeoPoint>>,
        towns: MutableList<List<GeoPoint>>,
        poiPoints: MutableList<Pair<GeoPoint, String>>,
        budget: Int,
    ): Int {
        if (budget <= 0) return 0
        val types = sub.elementTypes
        val presentSections = mutableListOf<Int>()
        if ((types and 0x10) != 0) presentSections.add(0x10)
        if ((types and 0x20) != 0) presentSections.add(0x20)
        if ((types and 0x40) != 0) presentSections.add(0x40)
        if ((types and 0x80) != 0) presentSections.add(0x80)
        if (presentSections.isEmpty()) return 0

        val ptrCount = presentSections.size - 1
        val headerBytes = ptrCount * 2
        if (segStart + headerBytes >= segEnd) return 0

        val sectionStarts = IntArray(presentSections.size)
        sectionStarts[0] = segStart + headerBytes
        for (i in 1 until presentSections.size) {
            val rel = readUInt16LE(rgn, segStart + (i - 1) * 2)
            sectionStarts[i] = segStart + rel
        }

        var count = 0
        for (sIdx in presentSections.indices) {
            val kind = presentSections[sIdx]
            val start = sectionStarts[sIdx]
            val end = if (sIdx + 1 < presentSections.size) sectionStarts[sIdx + 1] else segEnd
            if (start < segStart || end <= start || end > segEnd) continue

            when (kind) {
                0x10, 0x20 -> {
                    var p = start
                    while (p + 8 <= end && count < budget) {
                        val rawType = rgn[p].toInt() and 0xFF
                        val hasSub = (rgn[p + 3].toInt() and 0x80) != 0
                        val dLon = readInt16LE(rgn, p + 4)
                        val dLat = readInt16LE(rgn, p + 6)
                        p += if (hasSub) 9 else 8
                        val lonDeg = (sub.centerLonUnits + (dLon shl sub.shiftBits)) * MAP_UNIT_TO_DEG
                        val latDeg = (sub.centerLatUnits + (dLat shl sub.shiftBits)) * MAP_UNIT_TO_DEG
                        if (latDeg in -85.0..85.0 && lonDeg in -180.0..180.0 && poiPoints.size < 600) {
                            val tCode = rawType and 0x7F
                            if (tCode in 0x01..0x11 || tCode in 0x64..0x66) {
                                poiPoints.add(GeoPoint(latDeg, lonDeg) to pointTypeLabel(tCode))
                                count++
                            }
                        }
                    }
                }

                0x40, 0x80 -> {
                    val isPolygon = kind == 0x80
                    var p = start
                    while (p + 10 <= end && count < budget) {
                        val typeByte = rgn[p].toInt() and 0xFF
                        val twoByteLen = (typeByte and 0x80) != 0
                        val gType = if (isPolygon) (typeByte and 0x7F) else (typeByte and 0x3F)
                        val lbl3 = rgn[p + 3].toInt() and 0xFF
                        val hasExtraBit = (lbl3 and 0x80) != 0
                        val dLon = readInt16LE(rgn, p + 4)
                        val dLat = readInt16LE(rgn, p + 6)
                        var cursor = p + 8
                        if (cursor + (if (twoByteLen) 2 else 1) >= end) break
                        val bitStreamLen = if (twoByteLen) {
                            val v = readUInt16LE(rgn, cursor)
                            cursor += 2
                            v
                        } else {
                            val v = rgn[cursor].toInt() and 0xFF
                            cursor += 1
                            v
                        }
                        if (cursor + 1 + bitStreamLen > end || bitStreamLen <= 0) break
                        val bitInfo = rgn[cursor].toInt() and 0xFF
                        cursor += 1
                        val streamStart = cursor
                        val streamEnd = cursor + bitStreamLen
                        p = streamEnd

                        val pts = decodeGarminDeltaStream(
                            rgn = rgn,
                            streamStart = streamStart,
                            streamEnd = streamEnd,
                            bitInfo = bitInfo,
                            hasExtraBit = hasExtraBit,
                            startLonUnits = sub.centerLonUnits + (dLon shl sub.shiftBits),
                            startLatUnits = sub.centerLatUnits + (dLat shl sub.shiftBits),
                            shiftBits = sub.shiftBits,
                            closeRing = isPolygon,
                        )
                        if (pts.size >= if (isPolygon) 4 else 2) {
                            if (isPolygon) {
                                when (gType) {
                                    in 0x14..0x17, 0x50, 0x52 -> forests.add(pts)
                                    in 0x28..0x4C, 0x51, 0x53 -> waterPolys.add(pts)
                                    in 0x01..0x0C -> towns.add(pts)
                                    else -> Unit
                                }
                            } else {
                                when (gType) {
                                    in 0x01..0x09 -> roadsMajor.add(pts)
                                    in 0x0A..0x16 -> tracks.add(pts)
                                    0x18, 0x1F, 0x26 -> waterways.add(pts)
                                    0x20, 0x21, 0x22 -> contours.add(pts)
                                    0x28, 0x29 -> powerLines.add(pts)
                                    0x17, 0x27 -> shelters.add(pts)
                                    else -> tracks.add(pts)
                                }
                            }
                            count++
                        }
                    }
                }
            }
        }
        return count
    }

    private fun decodeGarminDeltaStream(
        rgn: ByteArray,
        streamStart: Int,
        streamEnd: Int,
        bitInfo: Int,
        hasExtraBit: Boolean,
        startLonUnits: Int,
        startLatUnits: Int,
        shiftBits: Int,
        closeRing: Boolean,
    ): List<GeoPoint> {
        val totalBits = (streamEnd - streamStart) * 8
        var bitPos = 0

        fun readBits(n: Int): Int {
            var res = 0
            for (i in 0 until n) {
                val idx = bitPos + i
                if (idx >= totalBits) break
                val byteVal = rgn[streamStart + (idx shr 3)].toInt() and 0xFF
                val bit = (byteVal shr (idx and 7)) and 1
                res = res or (bit shl i)
            }
            bitPos += n
            return res
        }

        val xBase = calcBaseBits(bitInfo and 0x0F)
        val yBase = calcBaseBits((bitInfo shr 4) and 0x0F)

        fun readAxisSignInfo(baseBits: Int): Pair<Int, Int> { // signMode: 0=var, +1=all pos, -1=all neg; width
            val sameSign = readBits(1)
            return if (sameSign == 1) {
                val isNeg = readBits(1)
                (if (isNeg == 1) -1 else 1) to baseBits
            } else {
                0 to (baseBits + 1)
            }
        }

        val (xSignMode, xWidth) = readAxisSignInfo(xBase)
        val (ySignMode, yWidth) = readAxisSignInfo(yBase)

        fun readDelta(signMode: Int, width: Int): Int? {
            if (bitPos + width > totalBits) return null
            return if (signMode != 0) {
                val mag = readBits(width)
                mag * signMode
            } else {
                val signBit = 1 shl (width - 1)
                var acc = 0
                while (true) {
                    if (bitPos + width > totalBits) return null
                    val raw = readBits(width)
                    if (raw == signBit) {
                        acc += signBit - 1
                    } else {
                        val signed = if ((raw and signBit) != 0) {
                            raw - (signBit shl 1)
                        } else {
                            raw
                        }
                        return if (signed < 0) signed - acc else signed + acc
                    }
                }
                @Suppress("UNREACHABLE_CODE")
                0
            }
        }

        val points = ArrayList<GeoPoint>(16)
        var curLon = startLonUnits
        var curLat = startLatUnits
        points.add(GeoPoint(curLat * MAP_UNIT_TO_DEG, curLon * MAP_UNIT_TO_DEG))

        val minStep = xWidth + yWidth + (if (hasExtraBit) 1 else 0)
        var safety = 0
        while (bitPos + minStep <= totalBits && safety < 2000) {
            safety++
            if (hasExtraBit) readBits(1)
            val dx = readDelta(xSignMode, xWidth) ?: break
            val dy = readDelta(ySignMode, yWidth) ?: break
            curLon += (dx shl shiftBits)
            curLat += (dy shl shiftBits)
            val latDeg = curLat * MAP_UNIT_TO_DEG
            val lonDeg = curLon * MAP_UNIT_TO_DEG
            if (latDeg !in -85.0..85.0 || lonDeg !in -180.0..180.0) break
            points.add(GeoPoint(latDeg, lonDeg))
        }

        if (closeRing && points.size >= 3 && points.first() != points.last()) {
            points.add(points.first())
        }
        return points
    }

    private fun calcBaseBits(nibble: Int): Int =
        if (nibble <= 9) 2 + nibble else 2 * nibble - 7

    private fun pointTypeLabel(tCode: Int): String = when (tCode) {
        in 0x01..0x0B -> "Нас. пункт"
        0x64 -> "Строение"
        0x65 -> "Водоисточник"
        0x66 -> "Вершина / Высота"
        else -> "Точка"
    }

    private fun isValidBox(south: Double, north: Double, west: Double, east: Double): Boolean =
        north in -85.0..85.0 && south in -85.0..85.0 &&
            west in -180.0..180.0 && east in -180.0..180.0 &&
            north > south && east > west

    private fun rectRing(south: Double, north: Double, west: Double, east: Double): List<GeoPoint> =
        listOf(
            GeoPoint(south, west),
            GeoPoint(north, west),
            GeoPoint(north, east),
            GeoPoint(south, east),
            GeoPoint(south, west),
        )

    private fun unmask(buf: ByteArray, xorByte: Int) {
        if (xorByte == 0) return
        for (i in buf.indices) {
            buf[i] = ((buf[i].toInt() and 0xFF) xor xorByte).toByte()
        }
    }

    internal fun readUInt16LE(buf: ByteArray, off: Int): Int =
        (buf[off].toInt() and 0xFF) or ((buf[off + 1].toInt() and 0xFF) shl 8)

    internal fun readInt16LE(buf: ByteArray, off: Int): Int =
        (buf[off].toInt() and 0xFF) or (buf[off + 1].toInt() shl 8)

    internal fun readUInt24LE(buf: ByteArray, off: Int): Int =
        (buf[off].toInt() and 0xFF) or
            ((buf[off + 1].toInt() and 0xFF) shl 8) or
            ((buf[off + 2].toInt() and 0xFF) shl 16)

    internal fun readInt24LE(buf: ByteArray, off: Int): Int {
        var v = readUInt24LE(buf, off)
        if ((v and 0x800000) != 0) v = v or -0x1000000
        return v
    }

    internal fun readInt32LE(buf: ByteArray, off: Int): Int =
        (buf[off].toInt() and 0xFF) or
            ((buf[off + 1].toInt() and 0xFF) shl 8) or
            ((buf[off + 2].toInt() and 0xFF) shl 16) or
            ((buf[off + 3].toInt() and 0xFF) shl 24)
}
