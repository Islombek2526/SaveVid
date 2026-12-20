package uz.avtodiag.obd

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import uz.avtodiag.obd.care.model.ServiceType
import uz.avtodiag.obd.data.db.Migrations
import java.io.File
import java.sql.Connection
import java.sql.DriverManager

/**
 * 4 → 5 migratsiyasi: eski (foydalanuvchida turgan) bazada SQL ishga tushiriladi va natija
 * Room eksport qilgan 5-sxema bilan solishtiriladi (ustunlar, turlar, standart qiymatlar, kalitlar, indekslar).
 * Ma'lumotlar saqlanib qolishi ham tekshiriladi.
 */
class MigrationTest {

    private fun schema(version: Int): JsonObject {
        val dir = listOf(File("schemas"), File("app/schemas")).first { it.exists() }
        val f = File(dir, "uz.avtodiag.obd.data.db.AppDatabase/$version.json")
        return Json.parseToJsonElement(f.readText()).jsonObject["database"]!!.jsonObject
    }

    private fun Connection.exec(sql: String) = createStatement().use { it.execute(sql) }

    private fun Connection.rows(sql: String): List<Map<String, Any?>> = createStatement().use { st ->
        st.executeQuery(sql).use { rs ->
            val md = rs.metaData
            buildList {
                while (rs.next()) add((1..md.columnCount).associate { md.getColumnLabel(it) to rs.getObject(it) })
            }
        }
    }

    private fun createFrom(c: Connection, db: JsonObject) {
        db["entities"]!!.jsonArray.forEach { e ->
            val table = e.jsonObject["tableName"]!!.jsonPrimitive.content
            c.exec(e.jsonObject["createSql"]!!.jsonPrimitive.content.replace("\${TABLE_NAME}", table))
            e.jsonObject["indices"]?.jsonArray?.forEach { i ->
                c.exec(i.jsonObject["createSql"]!!.jsonPrimitive.content.replace("\${TABLE_NAME}", table))
            }
        }
    }

    private fun norm(v: String?) = v?.trim()?.removeSurrounding("(", ")")

    /** Room tekshiruviga o'xshash: jadval tuzilmasi sxemadagidek bo'lishi shart. */
    private fun assertMatches(c: Connection, db: JsonObject) {
        db["entities"]!!.jsonArray.forEach { el ->
            val e = el.jsonObject
            val table = e["tableName"]!!.jsonPrimitive.content
            val pk = e["primaryKey"]!!.jsonObject["columnNames"]!!.jsonArray.map { it.jsonPrimitive.content }
            val expected = e["fields"]!!.jsonArray.associate { f ->
                val o = f.jsonObject
                val name = o["columnName"]!!.jsonPrimitive.content
                name to listOf(
                    o["affinity"]!!.jsonPrimitive.content,
                    (o["notNull"]?.jsonPrimitive?.boolean ?: false).toString(),
                    norm(o["defaultValue"]?.jsonPrimitive?.content),
                    (pk.indexOf(name) + 1).toString(),
                )
            }
            val actual = c.rows("PRAGMA table_info(`$table`)").associate { r ->
                r["name"] as String to listOf(
                    (r["type"] as String).uppercase(),
                    ((r["notnull"] as Number).toInt() == 1).toString(),
                    norm(r["dflt_value"] as String?),
                    (r["pk"] as Number).toInt().toString(),
                )
            }
            assertEquals("$table ustunlari", expected, actual)

            val fks = e["foreignKeys"]?.jsonArray.orEmpty().map { f ->
                val o = f.jsonObject
                listOf(
                    o["table"]!!.jsonPrimitive.content,
                    o["columns"]!!.jsonArray.joinToString { it.jsonPrimitive.content },
                    o["referencedColumns"]!!.jsonArray.joinToString { it.jsonPrimitive.content },
                    o["onDelete"]!!.jsonPrimitive.content,
                    o["onUpdate"]!!.jsonPrimitive.content,
                )
            }.toSet()
            val actualFks = c.rows("PRAGMA foreign_key_list(`$table`)").map { r ->
                listOf(r["table"], r["from"], r["to"], r["on_delete"], r["on_update"]).map { it.toString() }
            }.toSet()
            assertEquals("$table tashqi kalitlari", fks, actualFks)

            val idx = e["indices"]?.jsonArray.orEmpty().associate { i ->
                val o = i.jsonObject
                o["name"]!!.jsonPrimitive.content to
                    ((o["unique"]?.jsonPrimitive?.boolean ?: false).toString() + ":" + o["columnNames"]!!.jsonArray.joinToString { it.jsonPrimitive.content })
            }
            val actualIdx = c.rows("PRAGMA index_list(`$table`)")
                .filter { !(it["name"] as String).startsWith("sqlite_autoindex") }
                .associate { r ->
                    val name = r["name"] as String
                    val cols = c.rows("PRAGMA index_info(`$name`)").sortedBy { (it["seqno"] as Number).toInt() }
                        .joinToString { it["name"] as String }
                    name to (((r["unique"] as Number).toInt() == 1).toString() + ":" + cols)
                }
            assertEquals("$table indekslari", idx, actualIdx)
        }
    }

    @Test
    fun migrate4to5KeepsDataAndMatchesSchema() {
        DriverManager.getConnection("jdbc:sqlite::memory:").use { c ->
            c.exec("PRAGMA foreign_keys = ON")
            createFrom(c, schema(4))
            // Foydalanuvchidagi eski ma'lumotlar: ikkita mashina, tekshiruv, probeg o'lchovlari
            c.exec("INSERT INTO vehicles (id, name, vin, profileId, createdAt, lastSeen) VALUES (1, 'Spark · 123456', 'XWB0A11ESCA123456', 'spark', 100, 500)")
            c.exec("INSERT INTO vehicles (id, name, vin, profileId, createdAt, lastSeen) VALUES (2, 'Mashina', NULL, 'generic', 200, 300)")
            c.exec("INSERT INTO scan_sessions (id, timestamp, vin, protocol, vehicleProfile, milOn, scanType, vehicleId) VALUES (7, 400, 'XWB0A11ESCA123456', '6', 'spark', 1, 'ENGINE', 1)")
            c.exec("INSERT INTO dtc_records (sessionId, code, kind, module, status) VALUES (7, 'P0301', 'STORED', NULL, NULL)")
            c.exec("INSERT INTO odometer_readings (vin, timestamp, ecmKm, dashboardKm, ignitionCycles, engineHours) VALUES ('XWB0A11ESCA123456', 450, 84000.0, 85230.5, NULL, NULL)")
            c.exec("INSERT INTO odometer_readings (vin, timestamp, ecmKm, dashboardKm, ignitionCycles, engineHours) VALUES ('XWB0A11ESCA123456', 350, 83000.0, NULL, NULL, NULL)")

            Migrations.SQL_4_5.forEach { c.exec(it) }
            assertMatches(c, schema(5))

            val v1 = c.rows("SELECT * FROM vehicles WHERE id = 1").single()
            assertEquals("Spark · 123456", v1["name"])
            assertEquals("Chevrolet", v1["brand"])
            assertEquals("Spark", v1["model"])
            assertEquals(85230.5, (v1["lastKm"] as Number).toDouble(), 0.01)
            assertEquals(450L, (v1["lastKmAt"] as Number).toLong())
            assertEquals(1, (v1["isActive"] as Number).toInt())
            assertEquals(1, (v1["inGarage"] as Number).toInt())
            assertEquals("PETROL", v1["fuel"])
            val v2 = c.rows("SELECT * FROM vehicles WHERE id = 2").single()
            assertNull(v2["brand"])
            assertNull(v2["lastKm"])
            assertEquals(0, (v2["isActive"] as Number).toInt())

            // Tarix joyida
            assertEquals(1, c.rows("SELECT * FROM scan_sessions").size)
            assertEquals("P0301", c.rows("SELECT code FROM dtc_records").single()["code"])
            // Standart oraliqlar har bir mashinaga
            val intervals = c.rows("SELECT * FROM service_intervals WHERE vehicleId = 1")
            assertEquals(ServiceType.TRACKABLE.size, intervals.size)
            val oil = intervals.single { it["type"] == "OIL" }
            assertEquals(8000, (oil["intervalKm"] as Number).toInt())
            assertEquals(6, (oil["intervalMonths"] as Number).toInt())
            assertEquals(1, (oil["enabled"] as Number).toInt())
            val pads = intervals.single { it["type"] == "BRAKE_PADS" }
            assertNull(pads["intervalKm"])
            assertEquals(0, (pads["enabled"] as Number).toInt())

            // CASCADE: mashina o'chsa — oraliqlari ham o'chadi
            c.exec("DELETE FROM vehicles WHERE id = 2")
            assertTrue(c.rows("SELECT * FROM service_intervals WHERE vehicleId = 2").isEmpty())
        }
    }

    @Test
    fun migrateEmptyDatabase() {
        DriverManager.getConnection("jdbc:sqlite::memory:").use { c ->
            createFrom(c, schema(4))
            Migrations.SQL_4_5.forEach { c.exec(it) }
            assertMatches(c, schema(5))
            assertTrue(c.rows("SELECT * FROM service_intervals").isEmpty())
        }
    }
}
