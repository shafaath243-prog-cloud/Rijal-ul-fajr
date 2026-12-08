package com.example.domain.export

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Base64
import androidx.core.content.FileProvider
import com.example.data.model.AttendanceRecord
import com.example.data.model.MosqueSettings
import com.example.data.model.UserProfile
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

object DataExporter {

    private val EXPORT_HEADERS = listOf(
        "Serial Number",
        "User ID",
        "Full Name",
        "Father's Name",
        "Mobile Number",
        "Registration Date",
        "Attendance Date",
        "Attendance Time",
        "Verification Status"
    )

    fun buildAttendanceRows(
        records: List<AttendanceRecord>,
        usersById: Map<String, UserProfile>
    ): List<List<String>> {
        return records.mapIndexed { idx, rec ->
            val user = usersById[rec.userId]
            listOf(
                (idx + 1).toString(),
                rec.userId,
                rec.fullName,
                rec.fatherName,
                rec.mobileNumber,
                user?.registrationDate ?: "",
                rec.attendanceDate,
                rec.attendanceTime,
                rec.verificationStatus
            )
        }
    }

    fun buildAbsentRows(
        absentUsers: List<UserProfile>,
        dateKey: String
    ): List<List<String>> {
        return absentUsers.mapIndexed { idx, u ->
            listOf(
                (idx + 1).toString(),
                u.userId,
                u.fullName,
                u.fatherName,
                u.mobileNumber,
                u.registrationDate,
                dateKey,
                "--:--:--",
                "ABSENT"
            )
        }
    }

    fun generateCsvString(rows: List<List<String>>): String {
        val sb = StringBuilder()
        sb.appendLine(EXPORT_HEADERS.joinToString(",") { escapeCsv(it) })
        rows.forEach { row ->
            sb.appendLine(row.joinToString(",") { escapeCsv(it) })
        }
        return sb.toString()
    }

    private fun escapeCsv(value: String): String {
        val needsQuotes = value.contains(",") || value.contains("\"") || value.contains("\n")
        val escaped = value.replace("\"", "\"\"")
        return if (needsQuotes) "\"$escaped\"" else escaped
    }

    fun writeCsvFile(context: Context, fileName: String, rows: List<List<String>>): File {
        val dir = File(context.filesDir, "exports").apply { mkdirs() }
        val file = File(dir, fileName)
        file.writeText(generateCsvString(rows), Charsets.UTF_8)
        return file
    }

    /**
     * Generates a valid OOXML Excel (.xlsx) workbook in pure Kotlin using ZipOutputStream.
     */
    fun generateXlsxBytes(sheetName: String, rows: List<List<String>>): ByteArray {
        val safeSheetName = sheetName.replace(Regex("[\\\\/*?:\\[\\]]"), "").take(31).ifBlank { "Report" }
        val allRows = listOf(EXPORT_HEADERS) + rows

        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zos ->
            fun addEntry(path: String, content: String) {
                zos.putNextEntry(ZipEntry(path))
                zos.write(content.toByteArray(Charsets.UTF_8))
                zos.closeEntry()
            }

            addEntry(
                "[Content_Types].xml",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
  <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
  <Default Extension="xml" ContentType="application/xml"/>
  <Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>
  <Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>
  <Override PartName="/xl/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml"/>
</Types>"""
            )

            addEntry(
                "_rels/.rels",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>
</Relationships>"""
            )

            addEntry(
                "xl/_rels/workbook.xml.rels",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/>
  <Relationship Id="rId2" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>
</Relationships>"""
            )

            addEntry(
                "xl/workbook.xml",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
  <sheets>
    <sheet name="${escapeXml(safeSheetName)}" sheetId="1" r:id="rId1"/>
  </sheets>
</workbook>"""
            )

            addEntry(
                "xl/styles.xml",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<styleSheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
  <fonts count="2">
    <font><sz val="11"/><name val="Calibri"/></font>
    <font><b/><sz val="11"/><color rgb="FFFFFFFF"/><name val="Calibri"/></font>
  </fonts>
  <fills count="3">
    <fill><patternFill patternType="none"/></fill>
    <fill><patternFill patternType="gray125"/></fill>
    <fill><patternFill patternType="solid"><fgColor rgb="FF0A3E27"/></patternFill></fill>
  </fills>
  <borders count="1"><border><left/><right/><top/><bottom/><diagonal/></border></borders>
  <cellStyleXfs count="1"><xf numFmtId="0" fontId="0" fillId="0" borderId="0"/></cellStyleXfs>
  <cellXfs count="2">
    <xf numFmtId="0" fontId="0" fillId="0" borderId="0" xfId="0"/>
    <xf numFmtId="0" fontId="1" fillId="2" borderId="0" xfId="0" applyFont="1" applyFill="1"/>
  </cellXfs>
</styleSheet>"""
            )

            val sheetBuilder = StringBuilder()
            sheetBuilder.append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
            sheetBuilder.append("""<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">""")
            sheetBuilder.append("<sheetData>")
            allRows.forEachIndexed { rIdx, row ->
                val rowNum = rIdx + 1
                val styleAttr = if (rIdx == 0) """ s="1"""" else ""
                sheetBuilder.append("""<row r="$rowNum">""")
                row.forEachIndexed { cIdx, cellVal ->
                    val colLetter = ('A'.code + cIdx).toChar()
                    val ref = "$colLetter$rowNum"
                    sheetBuilder.append("""<c r="$ref" t="inlineStr"$styleAttr><is><t>${escapeXml(cellVal)}</t></is></c>""")
                }
                sheetBuilder.append("</row>")
            }
            sheetBuilder.append("</sheetData></worksheet>")
            addEntry("xl/worksheets/sheet1.xml", sheetBuilder.toString())
        }
        return baos.toByteArray()
    }

    fun writeXlsxFile(context: Context, fileName: String, sheetName: String, rows: List<List<String>>): File {
        val dir = File(context.filesDir, "exports").apply { mkdirs() }
        val file = File(dir, fileName)
        file.writeBytes(generateXlsxBytes(sheetName, rows))
        return file
    }

    fun writePhotoBundleZip(context: Context, fileName: String, records: List<AttendanceRecord>): File {
        val dir = File(context.filesDir, "exports").apply { mkdirs() }
        val file = File(dir, fileName)
        ZipOutputStream(file.outputStream()).use { zos ->
            records.forEach { rec ->
                if (rec.selfiePhotoData.isNotBlank()) {
                    val bytes = runCatching { Base64.decode(rec.selfiePhotoData, Base64.DEFAULT) }.getOrNull()
                    if (bytes != null && bytes.isNotEmpty()) {
                        val safeName = "${rec.attendanceDate}/${rec.userId}_${rec.attendanceTime.replace(":", "-")}.jpg"
                        zos.putNextEntry(ZipEntry(safeName))
                        zos.write(bytes)
                        zos.closeEntry()
                    }
                }
            }
        }
        return file
    }

    fun buildBackupJson(
        users: List<UserProfile>,
        attendance: List<AttendanceRecord>,
        settings: MosqueSettings
    ): String {
        val root = JSONObject()
        root.put("app", "RIJAL-UL-FAJAR")
        root.put("exportedAtMs", System.currentTimeMillis())

        val settingsJson = JSONObject().apply {
            put("mosqueName", settings.mosqueName)
            put("mosqueAddress", settings.mosqueAddress)
            put("latitude", settings.latitude)
            put("longitude", settings.longitude)
            put("permittedRadiusMeters", settings.permittedRadiusMeters)
            put("locationVerificationEnabled", settings.locationVerificationEnabled)
        }
        root.put("mosqueSettings", settingsJson)

        val usersArr = JSONArray()
        users.forEach { u ->
            usersArr.put(JSONObject().apply {
                put("authUid", u.authUid)
                put("userId", u.userId)
                put("fullName", u.fullName)
                put("fatherName", u.fatherName)
                put("mobileNumber", u.mobileNumber)
                put("email", u.email ?: "")
                put("profilePhotoData", u.profilePhotoData ?: "")
                put("registrationDate", u.registrationDate)
                put("accountStatus", u.accountStatus)
            })
        }
        root.put("users", usersArr)

        val attArr = JSONArray()
        attendance.forEach { a ->
            attArr.put(JSONObject().apply {
                put("id", a.id.ifBlank { "${a.userId}_${a.attendanceDate}" })
                put("authUid", a.authUid)
                put("userId", a.userId)
                put("fullName", a.fullName)
                put("fatherName", a.fatherName)
                put("mobileNumber", a.mobileNumber)
                put("attendanceDate", a.attendanceDate)
                put("attendanceTime", a.attendanceTime)
                put("selfiePhotoData", a.selfiePhotoData)
                put("deviceTimestamp", a.deviceTimestamp)
                put("lastTrustedServerTimestampMs", a.lastTrustedServerTimestampMs)
                put("synchronizationStatus", a.synchronizationStatus)
                put("verificationStatus", a.verificationStatus)
                put("locationVerificationStatus", a.locationVerificationStatus)
                a.distanceMeters?.let { put("distanceMeters", it) }
                put("clockTampered", a.clockTampered)
                put("submittedOffline", a.submittedOffline)
                a.suspiciousReason?.let { put("suspiciousReason", it) }
                a.adminNotes?.let { put("adminNotes", it) }
            })
        }
        root.put("attendance", attArr)
        return root.toString(2)
    }

    fun writeBackupJsonFile(
        context: Context,
        fileName: String,
        users: List<UserProfile>,
        attendance: List<AttendanceRecord>,
        settings: MosqueSettings
    ): File {
        val dir = File(context.filesDir, "exports").apply { mkdirs() }
        val file = File(dir, fileName)
        file.writeText(buildBackupJson(users, attendance, settings), Charsets.UTF_8)
        return file
    }

    fun shareFile(context: Context, file: File, mimeType: String, chooserTitle: String) {
        val uri: Uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, chooserTitle))
    }

    private fun escapeXml(input: String): String {
        return input
            .replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
            .replace("'", "&apos;")
    }
}
