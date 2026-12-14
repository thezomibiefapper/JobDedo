package com.example.data.cloud

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import com.example.notify.IstTime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.File
import java.net.URI
import java.util.concurrent.TimeUnit

data class SheetLoginPayload(
    val uid: String,
    val email: String,
    val displayName: String,
    val qualification: String,
    val category: String,
    val homeState: String,
    val dobIso: String,
    val signInCount: Long,
    val signedInAtIst: String,
    val savedExamsCount: Int = 0,
    val savedExams: String = ""
)

object GoogleSheetLeadSync {
    const val OWNER_ADMIN_EMAIL = "prabhatsingh1020@gmail.com"

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()
    private val client = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    fun isOwnerAdmin(email: String?): Boolean =
        !email.isNullOrBlank() && email.trim().equals(OWNER_ADMIN_EMAIL, ignoreCase = true)

    /**
     * Restricts outbound Sheet sync exclusively to official Google Apps Script Web App HTTPS URLs
     * to prevent SSRF or accidental posting of user profiles to untrusted endpoints.
     */
    fun isValidAppsScriptUrl(rawUrl: String?): Boolean {
        val trimmed = rawUrl?.trim().orEmpty()
        if (trimmed.isBlank() || trimmed.length > 500) return false
        return runCatching {
            val uri = URI(trimmed)
            val scheme = uri.scheme?.lowercase() ?: return false
            val host = uri.host?.lowercase() ?: return false
            val path = uri.rawPath.orEmpty()
            scheme == "https" &&
                host == "script.google.com" &&
                path.startsWith("/macros/s/") &&
                path.endsWith("/exec")
        }.getOrDefault(false)
    }

    suspend fun pushUserLoginToSheet(
        webhookUrl: String,
        idToken: String,
        payload: SheetLoginPayload
    ): Result<String> = withContext(Dispatchers.IO) {
        val cleanUrl = webhookUrl.trim()
        if (!isValidAppsScriptUrl(cleanUrl)) {
            return@withContext Result.failure(
                IllegalArgumentException("Webhook URL must be an https://script.google.com/macros/s/.../exec Web App URL.")
            )
        }
        runCatching {
            val bodyJson = JSONObject().apply {
                put("idToken", idToken)
                put("uid", payload.uid.take(128))
                put("email", payload.email.take(160))
                put("displayName", payload.displayName.take(120))
                put("qualification", payload.qualification.take(64))
                put("category", payload.category.take(32))
                put("homeState", payload.homeState.take(32))
                put("dobIso", payload.dobIso.take(24))
                put("signInCount", payload.signInCount)
                put("signedInAtIst", payload.signedInAtIst.take(64))
                put("savedExamsCount", payload.savedExamsCount)
                put("savedExams", payload.savedExams.take(400))
                put("app", "JobDedo Android")
            }.toString()

            val request = Request.Builder()
                .url(cleanUrl)
                .post(bodyJson.toRequestBody(jsonMediaType))
                .header("Accept", "application/json")
                .build()

            client.newCall(request).execute().use { response ->
                val rawResp = response.body?.string().orEmpty().take(500)
                if (!response.isSuccessful) {
                    error("Google Sheet webhook returned HTTP ${response.code}")
                }
                val parsedOk = runCatching { JSONObject(rawResp).optBoolean("ok", true) }.getOrDefault(true)
                if (!parsedOk) {
                    val err = runCatching { JSONObject(rawResp).optString("error") }.getOrDefault("Sheet script rejected payload")
                    error(err.ifBlank { "Sheet script rejected payload" })
                }
                "Synced to Google Sheet"
            }
        }
    }

    /**
     * Neutralizes spreadsheet formula injection (=, +, -, @) and applies RFC4180 CSV escaping.
     */
    private fun escapeCsvCell(raw: String?): String {
        val clean = raw.orEmpty().replace("\r", " ").replace("\n", " ").trim()
        val safe = if (clean.isNotEmpty() && clean[0] in charArrayOf('=', '+', '-', '@', '\t')) {
            "'$clean"
        } else {
            clean
        }
        val escaped = safe.replace("\"", "\"\"")
        return "\"$escaped\""
    }

    fun buildUsersCsv(users: List<CloudUserProfileDoc>): String = buildString {
        append("Timestamp (IST),Full Name,Gmail,Qualification,Category,Home State,DOB,Sign-In Count,UID\r\n")
        for (u in users) {
            val ts = u.lastSignInAt?.toDate()?.let { d ->
                val inst = d.toInstant().atZone(IstTime.ZONE)
                "${inst.toLocalDate()} ${"%02d:%02d".format(inst.hour, inst.minute)} IST"
            } ?: ""
            append(
                listOf(
                    escapeCsvCell(ts),
                    escapeCsvCell(u.displayName),
                    escapeCsvCell(u.email),
                    escapeCsvCell(u.qualification),
                    escapeCsvCell(u.category),
                    escapeCsvCell(u.homeState),
                    escapeCsvCell(u.dobIso),
                    escapeCsvCell(u.signInCount.toString()),
                    escapeCsvCell(u.uid)
                ).joinToString(",")
            )
            append("\r\n")
        }
    }

    fun shareUsersCsvFile(context: Context, users: List<CloudUserProfileDoc>): Boolean {
        return runCatching {
            val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
            val file = File(exportDir, "jobdedo_gmail_users.csv")
            file.writeText(buildUsersCsv(users), Charsets.UTF_8)
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "text/csv"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, "JobDedo Signed-In Gmail Users (Google Sheets Ready)")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val chooser = Intent.createChooser(shareIntent, "Export Gmail Users CSV").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(chooser)
        }.isSuccess
    }

    /**
     * Ready-to-paste Google Apps Script for the owner's Google Sheet (Extensions -> Apps Script).
     * Runs inside prabhatsingh1020@gmail.com's Google Drive, upserts each signed-in Gmail user
     * cleanly by email (updating last sign-in timestamp & profile fields without duplicates).
     */
    val APPS_SCRIPT_TEMPLATE: String = """
function safeCell(v) {
  var s = String(v == null ? '' : v).replace(/[\r\n]+/g, ' ').trim();
  return /^[=+\-@\t]/.test(s) ? "'" + s : s;
}

function doPost(e) {
  try {
    var data = JSON.parse(e.postData.contents || '{}');
    if (!data.email || !data.uid || !data.idToken) {
      return jsonResp({ ok: false, error: 'Missing required fields' });
    }
    var sheet = SpreadsheetApp.getActiveSpreadsheet().getActiveSheet();
    if (sheet.getLastRow() === 0) {
      sheet.appendRow([
        'Last Sign-In (IST)', 'Full Name', 'Gmail', 'Qualification',
        'Category', 'Home State', 'DOB', 'Saved Count', 'Bookmarked Exams',
        'Sign-In Count', 'UID', 'App'
      ]);
      sheet.getRange(1, 1, 1, 12).setFontWeight('bold');
    }
    var row = [
      safeCell(data.signedInAtIst || new Date().toISOString()),
      safeCell(data.displayName || ''),
      safeCell(data.email || ''),
      safeCell(data.qualification || ''),
      safeCell(data.category || ''),
      safeCell(data.homeState || ''),
      safeCell(data.dobIso || ''),
      Number(data.savedExamsCount || 0),
      safeCell(data.savedExams || ''),
      Number(data.signInCount || 1),
      safeCell(data.uid || ''),
      safeCell(data.app || 'JobDedo Android')
    ];
    // Update existing user row by UID/Gmail or append a fresh row
    var values = sheet.getDataRange().getValues();
    for (var i = 1; i < values.length; i++) {
      var existingEmail = String(values[i][2] || '').toLowerCase();
      var existingUid = String(values[i][10] || values[i][8] || '');
      if (existingUid === row[10] || existingEmail === row[2].toLowerCase()) {
        sheet.getRange(i + 1, 1, 1, row.length).setValues([row]);
        return jsonResp({ ok: true, action: 'updated' });
      }
    }
    sheet.appendRow(row);
    return jsonResp({ ok: true, action: 'appended' });
  } catch (err) {
    return jsonResp({ ok: false, error: String(err) });
  }
}

function jsonResp(obj) {
  return ContentService
    .createTextOutput(JSON.stringify(obj))
    .setMimeType(ContentService.MimeType.JSON);
}
""".trimIndent()
}
