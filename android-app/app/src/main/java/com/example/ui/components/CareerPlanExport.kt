package com.example.ui.components

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import com.example.data.model.CareerCounselorCatalog
import com.example.data.model.CareerCounselorPath
import com.example.data.model.CounselorTrack
import com.example.data.model.StudentProfile
import java.io.File
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/**
 * Android twin of the website's "Career Compass" plan.
 *
 * Works with ZERO AI and zero network: the plan is generated deterministically
 * from the same official $0 catalogue the in-app counselor renders, so a
 * learner always has something actionable even when offline.
 */
object CareerPlanExport {

    const val VERIFIED_ON = "14 Dec 2026"
    private val stamp = DateTimeFormatter.ofPattern("dd MMM yyyy")

    fun matchingPaths(profile: StudentProfile): List<CareerCounselorPath> =
        CareerCounselorCatalog.matchFor(profile.qualification, CounselorTrack.ALL)
            .sortedBy { it.track.ordinal }

    fun buildPlan(profile: StudentProfile, today: LocalDate = LocalDate.now()): String {
        val matches = matchingPaths(profile)
        val degrees = matches.filter { it.track == CounselorTrack.DEGREE }
        val skills = matches.filter {
            it.track == CounselorTrack.SKILL || it.track == CounselorTrack.APPRENTICE
        }
        val degree = profile.degree

        return buildString {
            appendLine("JOBDEDO · CAREER COMPASS")
            appendLine("Built ${today.format(stamp)} · verified pathway data $VERIFIED_ON")
            appendLine()
            appendLine("STARTING POINT")
            appendLine(
                "${degree.label} (${degree.stream} stream) · " +
                    "${profile.qualification.shortLabel} · ${profile.category.code}" +
                    (profile.homeStateCode?.let { " · $it" } ?: " · All India")
            )
            if (!profile.isConfigured) {
                appendLine("Note: add your date of birth in Tools to unlock exact age margins.")
            }
            appendLine()
            appendLine("DEGREE / OPEN-SCHOOLING ROUTES")
            if (degrees.isEmpty()) {
                appendLine("- No degree route at this qualification in the verified list.")
            } else {
                degrees.take(5).forEach { p ->
                    appendLine("• ${p.title}")
                    appendLine("  ${p.summary}")
                    appendLine("  ${p.officialUrl}")
                }
            }
            appendLine()
            appendLine("FREE SKILL STACK (₹0 TO LEARN)")
            if (skills.isEmpty()) {
                appendLine("- Browse NPTEL / SWAYAM / Skill India for a free short course.")
            } else {
                skills.take(4).forEach { p ->
                    appendLine("• ${p.title}")
                    appendLine("  ${p.meta}")
                    appendLine("  ${p.officialUrl}")
                }
            }
            appendLine()
            appendLine("EXAMS TO CHECK NEXT")
            appendLine("- Open Tools → Eligibility to see the exact exams your slip opens.")
            appendLine("- Put every official deadline on the JobDedo calendar with a 10-day alarm.")
            appendLine()
            appendLine("MONEY REALITY")
            appendLine(
                "You can start at ₹0 with free learning, but official admission and exam " +
                    "fees are real. Never pay an agent, and never pay for a government " +
                    "scheme, admission form or job lead."
            )
            appendLine()
            appendLine("VERIFY BEFORE YOU PAY")
            appendLine(
                "Fees, eligibility and admission windows change every cycle. Confirm on the " +
                    "institution's own domain. JobDedo guarantees no admission, funding or job."
            )
        }
    }

    /**
     * A private, human-readable sync code. It encodes the candidate slip and
     * primary target locally (Base64, URL-safe) so the same desk can be restored
     * on another phone without a JobDedo server. Treat it like a password.
     */
    fun buildSyncCode(profile: StudentProfile, primaryTargetFamilyId: String?): String {
        val raw = listOf(
            "v1",
            profile.dobIso,
            profile.qualification.name,
            profile.degreeCode,
            profile.category.name,
            profile.homeStateCode.orEmpty(),
            primaryTargetFamilyId.orEmpty()
        ).joinToString("|")
        return android.util.Base64.encodeToString(
            raw.toByteArray(Charsets.UTF_8),
            android.util.Base64.NO_WRAP or android.util.Base64.URL_SAFE
        )
    }

    /** Restores a slip from [buildSyncCode]. Returns null when unreadable. */
    fun parseSyncCode(code: String): Pair<StudentProfile, String?>? = runCatching {
        val decoded = String(
            android.util.Base64.decode(
                code.trim(),
                android.util.Base64.NO_WRAP or android.util.Base64.URL_SAFE
            ),
            Charsets.UTF_8
        )
        val parts = decoded.split("|")
        if (parts.size < 7 || parts[0] != "v1") return@runCatching null
        val profile = StudentProfile(
            dobIso = parts[1],
            qualification = com.example.data.model.QualificationLevel.entries
                .firstOrNull { it.name == parts[2] } ?: com.example.data.model.QualificationLevel.GRADUATE,
            degreeCode = parts[3],
            category = com.example.data.model.ReservationCategory.entries
                .firstOrNull { it.name == parts[4] } ?: com.example.data.model.ReservationCategory.GENERAL,
            homeStateCode = parts[5].takeIf { it.isNotBlank() }
        )
        profile to parts[6].takeIf { it.isNotBlank() }
    }.getOrNull()

    /** Shares the plan as a plain-text file through the system share sheet. */
    fun sharePlan(context: Context, profile: StudentProfile): Boolean = runCatching {
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        val file = File(dir, "jobdedo-career-plan.txt")
        file.writeText(buildPlan(profile), Charsets.UTF_8)
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "My JobDedo Career Compass plan")
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(
            Intent.createChooser(intent, "Share career plan").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        )
    }.isSuccess
}
