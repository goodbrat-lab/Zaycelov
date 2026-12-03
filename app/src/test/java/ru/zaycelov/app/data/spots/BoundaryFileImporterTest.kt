package ru.zaycelov.app.data.spots

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class BoundaryFileImporterTest {

    @Test
    fun parseGeoJson_extractsPolygonFeatureWithName() {
        val geoJson = """
            {
              "type": "FeatureCollection",
              "features": [
                {
                  "type": "Feature",
                  "properties": { "name": "ОДОУ Шпаковский точный" },
                  "geometry": {
                    "type": "Polygon",
                    "coordinates": [[[41.75, 45.05], [41.79, 45.05], [41.79, 45.08], [41.75, 45.08], [41.75, 45.05]]]
                  }
                }
              ]
            }
        """.trimIndent()

        val imported = BoundaryFileImporter.parseBytes("shpakovsky.geojson", geoJson.encodeToByteArray())
        assertEquals(1, imported.size)
        assertEquals("ОДОУ Шпаковский точный", imported[0].name)
        assertEquals(4, imported[0].vertices.size)
        assertEquals(45.05, imported[0].vertices[0].lat, 1e-5)
        assertEquals(41.75, imported[0].vertices[0].lon, 1e-5)
    }

    @Test
    fun parseKmlAndKmz_extractsPlacemarkPolygon() {
        val kml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <kml xmlns="http://www.opengis.net/kml/2.2">
              <Document>
                <Placemark>
                  <name>ОДОУ Грачёвский участок 1</name>
                  <Polygon>
                    <outerBoundaryIs><LinearRing><coordinates>
                      42.40,45.17,0 42.45,45.17,0 42.45,45.20,0 42.40,45.20,0 42.40,45.17,0
                    </coordinates></LinearRing></outerBoundaryIs>
                  </Polygon>
                </Placemark>
              </Document>
            </kml>
        """.trimIndent()

        val fromKml = BoundaryFileImporter.parseBytes("grachevsky.kml", kml.encodeToByteArray())
        assertEquals(1, fromKml.size)
        assertEquals("ОДОУ Грачёвский участок 1", fromKml[0].name)
        assertEquals(4, fromKml[0].vertices.size)

        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zos ->
            zos.putNextEntry(ZipEntry("doc.kml"))
            zos.write(kml.encodeToByteArray())
            zos.closeEntry()
        }
        val fromKmz = BoundaryFileImporter.parseBytes("grachevsky.kmz", baos.toByteArray())
        assertEquals(1, fromKmz.size)
        assertEquals("ОДОУ Грачёвский участок 1", fromKmz[0].name)
    }

    @Test
    fun parseGpx_extractsTrackAsClosedPolygon() {
        val gpx = """
            <?xml version="1.0" encoding="UTF-8"?>
            <gpx version="1.1">
              <trk>
                <name>Обход балки</name>
                <trkseg>
                  <trkpt lat="45.31" lon="41.72"></trkpt>
                  <trkpt lat="45.31" lon="41.75"></trkpt>
                  <trkpt lat="45.34" lon="41.75"></trkpt>
                  <trkpt lat="45.34" lon="41.72"></trkpt>
                </trkseg>
              </trk>
            </gpx>
        """.trimIndent()

        val imported = BoundaryFileImporter.parseBytes("track.gpx", gpx.encodeToByteArray())
        assertEquals(1, imported.size)
        assertEquals("Обход балки", imported[0].name)
        assertTrue(imported[0].vertices.size == 4)
    }
}
