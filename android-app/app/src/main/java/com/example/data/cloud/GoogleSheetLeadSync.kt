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
    const val DEFAULT_WEBHOOK_URL =
        "https://script.google.com/macros/s/AKfycbx770KhvvaAZxT65UzDefavl96Et2KRpESww0Z-OW0r_kJ593TyCC1EzqpdVPny_0BUqQ/exec"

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
        payload: SheetLoginPayload,
        googleIdToken: String? = null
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
                if (!googleIdToken.isNullOrBlank()) {
                    put("googleIdToken", googleIdToken)
                }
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
                put("source", "JobDedo Android")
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

function jsonResp(obj) {
  return ContentService
    .createTextOutput(JSON.stringify(obj))
    .setMimeType(ContentService.MimeType.JSON);
}

function verifyGoogleUser(payload) {
  if (payload.accessToken) {
    var r1 = UrlFetchApp.fetch('https://www.googleapis.com/oauth2/v3/userinfo', {
      headers: { Authorization: 'Bearer ' + payload.accessToken },
      muteHttpExceptions: true
    });
    if (r1.getResponseCode() !== 200) return { error: 'Invalid Google access token' };
    var u1 = JSON.parse(r1.getContentText());
    if (!u1.sub || !u1.email || u1.email_verified === false) return { error: 'Unverified Google account' };
    return { sub: String(u1.sub), name: String(u1.name || ''), email: String(u1.email) };
  }
  if (payload.googleIdToken) {
    var r2 = UrlFetchApp.fetch(
      'https://oauth2.googleapis.com/tokeninfo?id_token=' + encodeURIComponent(payload.googleIdToken),
      { muteHttpExceptions: true }
    );
    if (r2.getResponseCode() !== 200) return { error: 'Invalid Google ID token' };
    var u2 = JSON.parse(r2.getContentText());
    if (!u2.sub || !u2.email || String(u2.email_verified) === 'false') return { error: 'Unverified Google account' };
    return { sub: String(u2.sub), name: String(u2.name || ''), email: String(u2.email) };
  }
  return { error: 'Missing Google token' };
}

var OWNER_ADMIN_EMAIL = 'prabhatsingh1020@gmail.com';

function doPost(e) {
  try {
    var payload = JSON.parse((e && e.postData && e.postData.contents) || '{}');
    var verified = verifyGoogleUser(payload);
    if (verified.error) return jsonResp({ ok: false, error: verified.error });

    var verifiedEmail = String(verified.email || '');
    var payloadEmail = String(payload.email || '');
    var isOwnerBackfill = verifiedEmail.toLowerCase() === OWNER_ADMIN_EMAIL &&
      payloadEmail !== '' && payloadEmail.toLowerCase() !== verifiedEmail.toLowerCase();
    if (!isOwnerBackfill && payloadEmail !== '' &&
        payloadEmail.toLowerCase() !== verifiedEmail.toLowerCase()) {
      return jsonResp({ ok: false, error: 'Email does not match verified Google account' });
    }

    var rowEmail = isOwnerBackfill ? payloadEmail : verifiedEmail;
    var rowName = isOwnerBackfill
      ? String(payload.displayName || payloadEmail)
      : String(payload.displayName || verified.name || '');
    var rowUid = isOwnerBackfill ? String(payload.uid || payloadEmail) : verified.sub;

    var lock = LockService.getScriptLock();
    lock.waitLock(10000);
    try {
      var ss = SpreadsheetApp.getActiveSpreadsheet();
      var sheet = ss.getSheetByName('User Logins') || ss.getSheetByName('Website Logins') || ss.getSheets()[0];
      var headers = [
        'Timestamp (IST)', 'Full Name', 'Email', 'Sign-In Count', 'Google User ID', 'Source',
        'Qualification', 'Category', 'Home State', 'DOB', 'Saved Exams Count', 'Saved Exams'
      ];
      if (sheet.getMaxColumns() < headers.length) {
        sheet.insertColumnsAfter(sheet.getMaxColumns(), headers.length - sheet.getMaxColumns());
      }
      if (sheet.getLastRow() === 0) {
        sheet.appendRow(headers);
        sheet.getRange(1, 1, 1, headers.length).setFontWeight('bold');
      } else if (!sheet.getRange(1, 7).getValue()) {
        sheet.getRange(1, 7, 1, headers.length - 6).setValues([headers.slice(6)]).setFontWeight('bold');
      }
      var nowIst = Utilities.formatDate(new Date(), 'Asia/Kolkata', 'yyyy-MM-dd HH:mm:ss') + ' IST';
      var timestamp = safeCell(payload.signedInAtIst || nowIst);
      var source = safeCell(payload.source || payload.app || 'JobDedo');
      var lastRow = sheet.getLastRow();
      var existingRow = 0;
      if (lastRow >= 2) {
        var ids = sheet.getRange(2, 5, lastRow - 1, 1).getValues();
        for (var i = 0; i < ids.length; i++) {
          if (String(ids[i][0]) === rowUid) {
            existingRow = i + 2;
            break;
          }
        }
      }
      var previousCount = existingRow ? (Number(sheet.getRange(existingRow, 4).getValue()) || 0) : 0;
      var payloadCount = Number(payload.signInCount || 0);
      var count = payloadCount > 0 ? payloadCount : previousCount + 1;
      var row = [
        timestamp,
        safeCell(rowName),
        safeCell(rowEmail),
        count,
        safeCell(rowUid),
        source,
        safeCell(payload.qualification || ''),
        safeCell(payload.category || ''),
        safeCell(payload.homeState || ''),
        safeCell(payload.dobIso || ''),
        Number(payload.savedExamsCount || 0),
        safeCell(payload.savedExams || '')
      ];
      if (existingRow) {
        sheet.getRange(existingRow, 1, 1, row.length).setValues([row]);
        return jsonResp({ ok: true, action: 'updated' });
      }
      sheet.appendRow(row);
      return jsonResp({ ok: true, action: 'appended' });
    } finally {
      lock.releaseLock();
    }
  } catch (err) {
    return jsonResp({ ok: false, error: String(err) });
  }
}
""".trimIndent()
}
