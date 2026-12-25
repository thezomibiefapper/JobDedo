package com.example.data.ingest

import java.net.URI
import java.security.MessageDigest
import java.time.LocalDate
import java.util.Locale
import kotlin.math.max
import kotlin.math.min

data class ExtractedDate(
    val stage: String,
    val eventDate: LocalDate,
    val needsReview: Boolean = false,
    val note: String? = null,
    val confidence: String? = null
)

data class ExtractedJobMetadata(
    val vacancies: String?,
    val qualification: String?,
    val advtNo: String?,
    val sector: String?,
    val stateCode: String?,
    val applicationMode: String? = null, // online | offline | walkin
    val salaryHint: String? = null,
    val ageLimitHint: String? = null
)

object ExamNormalizer {
    private val multiSpaceRe = Regex("""\s+""")
    private val htmlTagRe = Regex("""<[^>]+>""")
    private val nonAlnumRe = Regex("""[^a-z0-9]+""")

    private val vacancyRe = Regex(
        """\b(\d{1,6}(?:,\d{3})*)\s*(?:\+?\s*)?(?:vacanc(?:y|ies)|posts?|openings?|seats?)\b""",
        RegexOption.IGNORE_CASE
    )
    private val advtRe = Regex(
        """\b(?:advt\.?\s*(?:no\.?)?|cen\s*(?:no\.?)?|notification\s*no\.?)[:\s-]*([A-Z0-9][A-Z0-9./()-]{2,32})""",
        RegexOption.IGNORE_CASE
    )
    private val payLevelRe = Regex(
        """\b(?:pay\s*(?:matrix\s*)?level|level)\s*[-:]?\s*(\d{1,2}[A-Za-z]?)\b""",
        RegexOption.IGNORE_CASE
    )
    private val rupeeRangeRe = Regex(
        """(?:₹|rs\.?|inr)\s*(\d{2,3},\d{3}(?:,\d{3})?)(?:\s*(?:to|-|–|-)\s*(?:₹|rs\.?|inr)?\s*(\d{2,3},\d{3}(?:,\d{3})?))?""",
        RegexOption.IGNORE_CASE
    )
    private val ageRangeRe = Regex(
        """\b(1[6-9]|2\d|3\d)\s*(?:to|-|–|-)\s*(2\d|3\d|4\d|5\d|6[0-5])\s*(?:years?|yrs?)\b""",
        RegexOption.IGNORE_CASE
    )
    private val maxAgeRe = Regex(
        """\b(?:max(?:imum)?\s*age|upper\s*age(?:\s*limit)?|age\s*(?:limit|up\s*to))[:\s-]*(?:up\s*to\s*)?(2\d|3\d|4\d|5\d|6[0-5])\s*(?:years?|yrs?)\b""",
        RegexOption.IGNORE_CASE
    )
    private val rawUrlRe = Regex("""https?://[^\s"'<>()]+""", RegexOption.IGNORE_CASE)

    private val OFFICIAL_PORTAL_SUFFIXES = listOf(
        ".gov.in", ".nic.in", ".ac.in", ".res.in", ".edu.in", ".org.in"
    )
    private val OFFICIAL_EXACT_OR_SUB_DOMAINS = listOf(
        "ibps.in", "sbi.bank.in", "sbi.co.in", "bank.sbi", "rbi.org.in",
        "nabard.org", "licindia.in", "ongcindia.com", "iocl.com",
        "careers.ntpc.co.in", "ntpc.co.in", "careers.bhel.in", "bhel.in",
        "powergrid.in", "bel-india.in", "hal-india.co.in", "gailonline.com",
        "coalindia.in", "sailcareers.com", "nhpcindia.com", "delhimetrorail.com",
        "nbe.edu.in", "natboard.edu.in"
    )

    private val BLOCKED_WELFARE_AND_NOISE_TERMS = listOf(
        "yojana", "yojna", "pm awas", "awas yojana", "ujjwala", "ration card",
        "e-kyc", "ekyc", "bhulekh", "kisan samman", "pm kisan", "vridha pension",
        "widow pension", "bima sakhi", "free laptop", "free tablet", "free scooty",
        "free silai", "silai machine", "family id", "pan card", "aadhaar update",
        "aadhar update", "voter id", "ayushman", "ladli behna", "ladli bahan",
        "maiya samman", "shram card", "e-shram", "eshram", "bijli bill",
        "gas subsidy", "scholarship status", "caste certificate", "income certificate",
        "domicile certificate", "birth certificate", "driving licence", "fastag",
        "sarkari yojana", "govt scheme", "government scheme",
        // School admissions & board exams (not competitive recruitment/career exams)
        "navodaya vidyalaya admission", "jnvst", "sainik school", "aissee",
        "class 6 admission", "class 9 admission", "class 11 admission",
        "10th result", "12th result", "board result", "board time table",
        "matric result", "inter result", "up board result", "cbse 10th", "cbse 12th",
        // Post-exam clutter excluded from this Jobs & Exams board
        "admit card", "hall ticket", "call letter", "city intimation",
        "answer key", "response sheet", "merit list", "scorecard",
        "cut off", "cutoff", "final result", "sarkari result"
    )

    private val BLOCKED_CATEGORIES = listOf(
        "yojana", "scheme", "sarkari yojana", "admit card", "result",
        "answer key", "admission", "board result", "scholarship", "kyc", "documents"
    )

    private val numericDateRe = Regex("""\b(\d{1,2})[./-](\d{1,2})[./-](20\d{2})\b""", RegexOption.IGNORE_CASE)
    private val dmyWordRe = Regex(
        """\b(\d{1,2})(?:st|nd|rd|th)?\s+(jan(?:uary)?|feb(?:ruary)?|mar(?:ch)?|apr(?:il)?|may|jun(?:e)?|jul(?:y)?|aug(?:ust)?|sep(?:t|tember)?|oct(?:ober)?|nov(?:ember)?|dec(?:ember)?)\s*,?\s*(20\d{2})?\b""",
        RegexOption.IGNORE_CASE
    )
    private val mdyWordRe = Regex(
        """\b(jan(?:uary)?|feb(?:ruary)?|mar(?:ch)?|apr(?:il)?|may|jun(?:e)?|jul(?:y)?|aug(?:ust)?|sep(?:t|tember)?|oct(?:ober)?|nov(?:ember)?|dec(?:ember)?)\s+(\d{1,2})(?:st|nd|rd|th)?\s*,?\s*(20\d{2})\b""",
        RegexOption.IGNORE_CASE
    )
    private val rangeSameMonthRe = Regex(
        """\b(\d{1,2})(?:st|nd|rd|th)?\s*(?:to|-|–|-)\s*(\d{1,2})(?:st|nd|rd|th)?\s+(jan(?:uary)?|feb(?:ruary)?|mar(?:ch)?|apr(?:il)?|may|jun(?:e)?|jul(?:y)?|aug(?:ust)?|sep(?:t|tember)?|oct(?:ober)?|nov(?:ember)?|dec(?:ember)?)\s*,?\s*(20\d{2})\b""",
        RegexOption.IGNORE_CASE
    )

    fun cleanText(raw: String, maxChars: Int? = null): String {
        val noTags = htmlTagRe.replace(raw, " ")
        val unescaped = noTags
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&apos;", "'")
            .replace("&nbsp;", " ")
            .replace("&#8211;", "–")
            .replace("&#8212;", "-")
            .replace("&#8230;", "…")
            .replace("[&#8230;]", "…")
        val trimmed = multiSpaceRe.replace(unescaped, " ").trim()
        return if (maxChars != null && trimmed.length > maxChars) {
            val cut = trimmed.take((maxChars - 1).coerceAtLeast(1))
            val cleanCut = cut.substringBeforeLast(' ', cut)
            "$cleanCut…"
        } else {
            trimmed
        }
    }

    fun slugify(text: String): String {
        val replaced = nonAlnumRe.replace(text.lowercase(Locale.ROOT), "-").trim('-')
        return when {
            replaced.isEmpty() -> "notice"
            replaced.length > 72 -> replaced.take(72).trimEnd('-')
            else -> replaced
        }
    }

    fun canonicalizeUrl(raw: String): String {
        val trimmed = raw.trim()
        return runCatching {
            val uri = URI(trimmed)
            val scheme = uri.scheme?.lowercase(Locale.ROOT) ?: return trimmed
            if (scheme != "http" && scheme != "https") return trimmed
            val host = uri.host?.lowercase(Locale.ROOT) ?: return trimmed
            val rawPath = uri.rawPath ?: ""
            val path = if (rawPath.length > 1 && rawPath.endsWith("/")) rawPath.trimEnd('/') else rawPath
            val keptQuery = uri.rawQuery
                ?.split("&")
                ?.filter { pair ->
                    val key = pair.substringBefore("=").lowercase(Locale.ROOT)
                    key.isNotEmpty() && !key.startsWith("utm_") &&
                        key !in setOf("fbclid", "gclid", "mc_cid", "mc_eid", "amp", "ref")
                }
                ?.joinToString("&")
                ?.takeIf { it.isNotEmpty() }
            buildString {
                append(scheme).append("://").append(host)
                if (uri.port != -1 && uri.port != 80 && uri.port != 443) {
                    append(":").append(uri.port)
                }
                append(path)
                if (keptQuery != null) append("?").append(keptQuery)
            }
        }.getOrDefault(trimmed)
    }

    fun extractHost(rawUrl: String?): String {
        if (rawUrl.isNullOrBlank()) return ""
        return runCatching { URI(rawUrl.trim()).host?.lowercase(Locale.ROOT).orEmpty() }.getOrDefault("")
    }

    fun urlMatchesOfficialDomains(rawUrl: String?, officialDomainsCsv: String): Boolean {
        val host = extractHost(rawUrl)
        if (host.isBlank() || officialDomainsCsv.isBlank()) return false
        return officialDomainsCsv.split(",")
            .map { it.trim().lowercase(Locale.ROOT) }
            .filter { it.isNotEmpty() }
            .any { d -> host == d || host.endsWith(".$d") }
    }

    fun contentHash(text: String): String {
        val norm = normalizeForFingerprint(text)
        val digest = MessageDigest.getInstance("SHA-256").digest(norm.toByteArray(Charsets.UTF_8))
        return digest.take(16).joinToString("") { "%02x".format(it) }
    }

    fun normalizeForFingerprint(text: String): String {
        val lower = cleanText(text).lowercase(Locale.ROOT)
        val stripped = nonAlnumRe.replace(lower, " ")
        return multiSpaceRe.replace(stripped.trim(), " ")
    }

    fun titleSimilarity(a: String, b: String): Double {
        val s1 = normalizeForFingerprint(a)
        val s2 = normalizeForFingerprint(b)
        if (s1 == s2) return 1.0
        if (s1.isEmpty() || s2.isEmpty()) return 0.0
        val matchDistance = max(s1.length, s2.length) / 2 - 1
        val s1Matches = BooleanArray(s1.length)
        val s2Matches = BooleanArray(s2.length)
        var matches = 0
        for (i in s1.indices) {
            val start = max(0, i - matchDistance)
            val end = min(i + matchDistance + 1, s2.length)
            for (j in start until end) {
                if (s2Matches[j] || s1[i] != s2[j]) continue
                s1Matches[i] = true
                s2Matches[j] = true
                matches++
                break
            }
        }
        if (matches == 0) return 0.0
        var t = 0
        var k = 0
        for (i in s1.indices) {
            if (!s1Matches[i]) continue
            while (!s2Matches[k]) k++
            if (s1[i] != s2[k]) t++
            k++
        }
        val m = matches.toDouble()
        val jaro = (m / s1.length + m / s2.length + (m - t / 2.0) / m) / 3.0
        var prefix = 0
        val maxPrefix = min(4, min(s1.length, s2.length))
        while (prefix < maxPrefix && s1[prefix] == s2[prefix]) prefix++
        return jaro + prefix * 0.1 * (1.0 - jaro)
    }

    fun classifyKind(title: String, categories: List<String> = emptyList()): String {
        val combined = buildString {
            append(title.lowercase(Locale.ROOT))
            for (c in categories) {
                append(' ').append(c.lowercase(Locale.ROOT))
            }
        }
        return when {
            listOf("corrigendum", "addendum", "date extended", "revised schedule", "postponed").any { it in combined } -> "corrigendum"
            listOf("admit card", "hall ticket", "call letter", "city intimation").any { it in combined } -> "admit_card"
            listOf("answer key", "response sheet").any { it in combined } -> "answer_key"
            listOf("result", "merit list", "scorecard", "cut off", "cutoff", "final selection").any { it in combined } -> "result"
            listOf("recruitment", "vacancy", "vacancies", "apprentice", "constable", "inspector", "officer", "jobs", "bharti", "hiring", "trainee").any { it in combined } -> "job"
            else -> "exam"
        }
    }

    /**
     * Aggressive Jobs & Exams Relevance Firewall for Tier-2 discovery RSS feeds.
     * Drops Sarkari Yojana / welfare / e-KYC / school admission / admit-card / result / answer-key noise
     * before a candidate ever touches Room.
     */
    fun isRelevantJobOrExam(
        title: String,
        summary: String?,
        categories: List<String>,
        classifiedKind: String
    ): Boolean {
        if (classifiedKind in setOf("admit_card", "result", "answer_key")) return false
        val lowTitle = title.lowercase(Locale.ROOT)
        val lowCats = categories.joinToString(" ").lowercase(Locale.ROOT)
        if (BLOCKED_CATEGORIES.any { it in lowCats }) return false
        if (BLOCKED_WELFARE_AND_NOISE_TERMS.any { it in lowTitle }) return false

        // Also catch pure welfare / scheme posts whose title is vague (e.g., "Apply Online 2026")
        val lowSummaryHead = summary.orEmpty().take(320).lowercase(Locale.ROOT)
        val welfareInSummary = listOf(
            "sarkari yojana", "pm awas", "ration card", "e-kyc", "bhulekh",
            "free laptop", "free tablet", "ladli behna", "ayushman bharat", "pm kisan"
        ).any { it in lowSummaryHead }
        if (welfareInSummary) return false

        return true
    }

    /**
     * Scans raw HTML / feed description text for an embedded official government,
     * university, PSU, or public-sector bank portal URL so Tier-2 aggregator posts
     * can route students directly to the conducting body portal.
     */
    fun extractOfficialPortalUrl(rawHtmlOrText: String?): String? {
        if (rawHtmlOrText.isNullOrBlank()) return null
        val candidates = rawUrlRe.findAll(rawHtmlOrText)
            .map { it.value.trimEnd('.', ',', ';', ')', ']', '"', '\'') }
            .distinct()
            .toList()

        for (raw in candidates) {
            val host = extractHost(raw)
            if (host.isBlank()) continue
            val isOfficial = OFFICIAL_PORTAL_SUFFIXES.any { host.endsWith(it) } ||
                OFFICIAL_EXACT_OR_SUB_DOMAINS.any { d -> host == d || host.endsWith(".$d") }
            if (isOfficial) {
                return canonicalizeUrl(raw)
            }
        }
        return null
    }

    fun qualificationMatches(qualText: String?, filterCode: String): Boolean {
        val low = qualText?.lowercase(Locale.ROOT).orEmpty()
        if (low.isBlank()) return false
        return when (filterCode) {
            "10th" -> QUAL_10TH_RE.containsMatchIn(low)
            "12th" -> QUAL_12TH_RE.containsMatchIn(low)
            "iti_diploma" -> QUAL_ITI_RE.containsMatchIn(low)
            "graduate" -> QUAL_GRAD_RE.containsMatchIn(low)
            "engineering" -> QUAL_ENG_RE.containsMatchIn(low)
            "postgrad" -> QUAL_PG_RE.containsMatchIn(low)
            "medical" -> QUAL_MED_RE.containsMatchIn(low)
            "law" -> QUAL_LAW_RE.containsMatchIn(low)
            else -> true
        }
    }

    private val QUAL_10TH_RE = Regex("""\b(10th|matric|8th)\b""")
    private val QUAL_12TH_RE = Regex("""\b(12th|10\+2|intermediate|inter\s+pass)\b""")
    private val QUAL_ITI_RE = Regex("""\b(iti|diploma)\b""")
    private val QUAL_GRAD_RE = Regex("""\b(graduate|bachelor|any\s+degree)\b|(?<![a-z]\.)\b(b\.?\s?sc|b\.?\s?com|b\.?\s?a)\b(?!\w)""")
    private val QUAL_ENG_RE = Regex("""\b(b\.?\s?tech|b\.?\s?e\.?|engineering)\b""")
    private val QUAL_PG_RE = Regex("""\b(post\s*graduate|mba|mca|m\.?\s?sc|m\.?\s?tech|ph\.?\s?d|chartered\s+accountant|ca\s+inter|ca\s+final)\b""")
    private val QUAL_MED_RE = Regex("""\b(mbbs|nursing|gnm|anm|bds|md/ms|medical)\b""")
    private val QUAL_LAW_RE = Regex("""\b(llb|ll\.b|law)\b""")

    fun inferStateCode(text: String, sourceId: String): String? {
        val fromSrc = when (sourceId) {
            "uppsc", "upsssc", "upprpb", "upessc" -> "UP"
            "mppsc", "mpesb" -> "MP"
            "rpsc", "rssb" -> "RJ"
            "gpsc", "gsssb" -> "GJ"
            "tnpsc", "tnusrb", "tntrb" -> "TN"
            "appsc", "apslprb" -> "AP"
            "tgpsc", "tspsc", "tslprb" -> "TS"
            "keralapsc" -> "KL"
            "kpsc", "kpsc-ka", "kea" -> "KA"
            "mpsc", "mpsc-mh" -> "MH"
            "opsc", "ossc", "osssc" -> "OD"
            "wbpsc", "wbprb" -> "WB"
            "ppsc", "psssb" -> "PB"
            "hpsc", "hssc" -> "HR"
            "hppsc" -> "HP"
            "jpsc" -> "JH"
            "ukpsc" -> "UK"
            "bpsc", "bssc" -> "BR"
            "cgpsc" -> "CG"
            "apsc-assam" -> "AS"
            "dsssb" -> "DL"
            "jkpsc", "jkssb" -> "JK"
            "jipmer" -> "PY"
            else -> null
        }
        if (fromSrc != null) return fromSrc

        val low = text.lowercase(Locale.ROOT)
        val rules: List<Pair<List<String>, String>> = listOf(
            listOf("uttar pradesh", "uppsc", "upsssc", "upprpb", "upessc", "up police", "up pgt", "up tgt", "uptet", "uppcl", "lucknow", "allahabad", "prayagraj") to "UP",
            listOf("telangana", "tgpsc", "tspsc", "tslprb", "tgrrb", "hyderabad") to "TS",
            listOf("andhra pradesh", "appsc", "apslprb", "visakhapatnam", "vijayawada") to "AP",
            listOf("arunachal pradesh", "apssb", "itanagar") to "AR",
            listOf("assam", "apsc ", "slprb assam", "gauhati", "guwahati") to "AS",
            listOf("bihar", "bpsc", "bssc", "csbc", "btsc", "bstet", "patna") to "BR",
            listOf("chhattisgarh", "cgpsc", "cg vyapam", "raipur") to "CG",
            listOf("goa psc", "government of goa", "panaji") to "GA",
            listOf("gujarat", "gpsc", "gsssb", "gpssb", "gandhinagar", "ahmedabad", "rajkot") to "GJ",
            listOf("haryana", "hpsc", "hssc", "hkrnl", "gurugram", "htet") to "HR",
            listOf("himachal pradesh", "hppsc", "hprca", "hp police", "shimla") to "HP",
            listOf("jharkhand", "jpsc", "jssc", "ranchi") to "JH",
            listOf("karnataka", "kpsc", "kea ", "ksp police", "kptcl", "bengaluru", "bangalore", "mysuru") to "KA",
            listOf("kerala", "keralapsc", "ktet", "thiruvananthapuram", "kochi") to "KL",
            listOf("madhya pradesh", "mppsc", "mpesb", "mp vyapam", "mp police", "bhopal", "indore") to "MP",
            listOf("maharashtra", "mpsc ", "mahabharti", "mahavitaran", "mumbai", "pune", "nagpur", "bombay high court") to "MH",
            listOf("manipur", "manipur ssc", "imphal") to "MN",
            listOf("meghalaya", "meghalaya psc", "shillong") to "ML",
            listOf("mizoram", "mizoram psc", "aizawl") to "MZ",
            listOf("nagaland", "npsc ", "nssb ", "kohima") to "NL",
            listOf("odisha", "orissa", "opsc", "osssc", "ossc", "otet", "bhubaneswar") to "OD",
            listOf("punjab", "ppsc", "psssb", "ludhiana", "amritsar") to "PB",
            listOf("rajasthan", "rpsc", "rssb", "rsmssb", "reet ", "jaipur", "kota", "jodhpur") to "RJ",
            listOf("sikkim", "spsc", "gangtok") to "SK",
            listOf("tamil nadu", "tamilnadu", "tnpsc", "tnusrb", "tangedco", "tntet", "chennai", "coimbatore") to "TN",
            listOf("tripura", "tpsc", "trbt", "agartala") to "TR",
            listOf("uttarakhand", "ukpsc", "uksssc", "dehradun", "nainital", "roorkee") to "UK",
            listOf("west bengal", "wbpsc", "wbssc", "wbprb", "wbhrb", "calcutta high court", "kolkata") to "WB",
            listOf("jammu & kashmir", "jammu and kashmir", "j&k police", "jkpsc", "jkssb", "srinagar", "jammu") to "JK",
            listOf("ladakh", "lahdc", "leh ") to "LA",
            listOf("andaman", "nicobar", "a&n police", "port blair") to "AN",
            listOf("chandigarh", "pgimer") to "CH",
            listOf("dadra", "nagar haveli", "daman", "diu") to "DN",
            listOf("delhi", "dsssb", "delhi police", "dmrc", "ilbs", "jnu ", "du ") to "DL",
            listOf("lakshadweep", "kavaratti") to "LD",
            listOf("puducherry", "pondicherry", "jipmer") to "PY"
        )
        for ((patterns, code) in rules) {
            if (patterns.any { it in low }) return code
        }
        return null
    }

    fun extractJobMetadata(
        title: String,
        summary: String?,
        categories: List<String>,
        sourceId: String
    ): ExtractedJobMetadata {
        val combined = "$title ${summary.orEmpty()} ${categories.joinToString(" ")}"
        val low = combined.lowercase(Locale.ROOT)

        val vacancies = vacancyRe.find(combined)?.groupValues?.getOrNull(1)?.let { "$it Posts" }
        val advtNo = advtRe.find(combined)?.groupValues?.getOrNull(1)
            ?.trimEnd(',', '.', ';', ')')
            ?.takeIf { it.length >= 3 && it !in setOf("2025", "2026", "2027", "2028") }

        val qualChecks: List<Pair<List<String>, String>> = listOf(
            listOf("b.tech", "b.e.", "b.e/", "b.e ", "btech") to "B.E./B.Tech",
            listOf("mbbs", "md/ms", "b.sc nursing", "gnm", "anm", "dnb", "bams", "bds", "nursing") to "MBBS / Nursing",
            listOf("llb", "l.l.b", "law graduate") to "LLB",
            listOf("b.ed", "d.el.ed", "m.ed", "ctet", "tet ") to "B.Ed / TET",
            listOf("mba", "pgdm", "mca", "m.tech", "m.e/", "m.sc", "ph.d", "phd", "post graduate", "chartered accountant") to "Post Graduate",
            listOf("iti") to "ITI",
            listOf("diploma") to "Diploma",
            listOf("any graduate", "bachelor", "graduate", "b.sc", "b.com", "b.a.") to "Graduate",
            listOf("12th", "10+2", "higher secondary", "intermediate") to "12th Pass",
            listOf("10th", "matric") to "10th Pass"
        )
        val quals = mutableListOf<String>()
        for ((pats, label) in qualChecks) {
            if (pats.any { it in low } && label !in quals) {
                quals += label
                if (quals.size >= 3) break
            }
        }
        val qualification = quals.takeIf { it.isNotEmpty() }?.joinToString(", ")
        val stateCode = inferStateCode(combined, sourceId)

        val sector = when {
            listOf("tcs nqt", "infosys", "wipro", "cognizant", "accenture", "zoho", "off campus", "off-campus", "private job", "hdfc bank", "icici bank", "axis bank", "federal bank", "future bankers", "apprenticeshipindia").any { it in low } ||
                sourceId in setOf("tcs-nextstep", "infosys-careers", "apprenticeshipindia") -> "private"
            listOf("rrb ", "rrc ", "rpf ", "railway", "dmrc", "upmrc", "mrvc", "krcl", "irctc", "rites", "konkan").any { it in low } ||
                sourceId == "rrb" -> "railway"
            listOf("ibps", "sbi ", "rbi ", "nabard", "sebi", "exim bank", "sidbi", "lic ", "niacl", "bank of baroda", "union bank", "punjab national bank", "indian bank", "canara bank").any { it in low } ||
                sourceId in setOf("ibps", "sbi", "rbi", "nabard", "sebi", "lic") -> "banking"
            listOf("neet", "aiims", "norcet", "ini-cet", "inicet", "esic", "jipmer", "nimhans", "icmr", "nhm ", "staff nurse", "medical officer", "paramedic", "dhs ").any { it in low } ||
                sourceId in setOf("nbe", "aiims", "neet", "esic", "jipmer") -> "medical"
            listOf("high court", "supreme court", "civil judge", "district judge", "pcs-j", "clat", "judicial", "legal assistant", "law officer").any { it in low } ||
                sourceId == "sci" -> "law_judiciary"
            listOf("ctet", "kvs", "nvs", "emrs", "assistant professor", "professor", "guest faculty", "teaching staff", "pgt", "tgt", "prt", "ugc net", "csir net", "tet ").any { it in low } ||
                sourceId in setOf("ctet", "ugcnet", "csirnet", "kvs") -> "teaching"
            listOf("army", "navy", "air force", "airforce", "afcat", "coast guard", "agniveer", "upsc cds", "upsc nda", "upsc capf", "crpf", "bsf", "cisf", "itbp", "ssb ", "assam rifles", "police", "constable", "sub inspector", "drdo").any { it in low } ||
                sourceId in setOf("drdo", "indian-army", "indian-navy", "indian-airforce", "coast-guard") -> "police_defence"
            listOf("ongc", "iocl", "ntpc", "bhel", "pgcil", "powergrid", "bel ", "hal ", "gail", "hpcl", "bpcl", "coal india", "ncl ", "secl", "sail", "nmdc", "nhpc", "sjvn", "nlc", "npcil", "barc", "isro", "hurl", "rcf ", "petronet", "bsnl", "eil ", "mdl ").any { it in low } ||
                sourceId in setOf("isro", "bel", "ntpc", "ongc", "iocl", "bhel", "pgcil", "hal") -> "psu"
            listOf("gate ", "upsc ese", "ssc je", "trainee engineer", "junior engineer", "assistant engineer").any { it in low } ||
                sourceId == "gate" -> "engineering"
            stateCode != null -> "state"
            else -> "central"
        }

        val applicationMode = when {
            listOf("walk-in", "walk in", "walkin interview", "walk-in interview").any { it in low } -> "walkin"
            listOf("offline form", "offline application", "apply offline", "speed post", "registered post", "by post", "offline mode").any { it in low } -> "offline"
            listOf("apply online", "online form", "online application", "online mode", "cbt").any { it in low } -> "online"
            else -> null
        }

        val salaryHint = payLevelRe.find(combined)?.groupValues?.getOrNull(1)?.let { "Pay Level $it" }
            ?: rupeeRangeRe.find(combined)?.let { m ->
                val minPay = m.groupValues[1]
                val maxPay = m.groupValues.getOrNull(2).orEmpty()
                if (maxPay.isNotBlank()) "₹$minPay–₹$maxPay" else "₹$minPay/mo"
            }

        val ageLimitHint = ageRangeRe.find(combined)?.let { m ->
            "${m.groupValues[1]}–${m.groupValues[2]} yrs"
        } ?: maxAgeRe.find(combined)?.groupValues?.getOrNull(1)?.let { "Up to $it yrs" }

        return ExtractedJobMetadata(
            vacancies = vacancies,
            qualification = qualification,
            advtNo = advtNo,
            sector = sector,
            stateCode = stateCode,
            applicationMode = applicationMode,
            salaryHint = salaryHint,
            ageLimitHint = ageLimitHint
        )
    }

    fun identifyFamilyAndPaper(title: String, sourceId: String): Pair<String, String?> {
        val lower = title.lowercase(Locale.ROOT)
        if ("gate " in lower || lower.startsWith("gate") || sourceId == "gate") {
            val paper = when {
                "xh" in lower || "humanities" in lower -> "XH"
                "m.tech" in lower || "mtech" in lower -> "M.Tech"
                "gate cs" in lower || "computer science" in lower -> "CS"
                else -> null
            }
            return "gate" to paper
        }

        val rules: List<Pair<List<String>, String>> = listOf(
            listOf("ugc net", "ugc-net", "ugcnet") to "ugc-net",
            listOf("csir net", "csir-net", "csir ugc", "csirnet") to "csir-net",
            listOf("cuet ug", "cuet-ug", "cuet (ug)") to "cuet-ug",
            listOf("cuet pg", "cuet-pg", "cuet (pg)") to "cuet-pg",
            listOf("neet ug", "neet-ug", "neet (ug)") to "neet-ug",
            listOf("neet pg", "neet-pg", "neet (pg)", "nbems", "fmge") to "neet-pg",
            listOf("jee main", "jee-main") to "jee-main",
            listOf("ctet") to "ctet",
            listOf("upsc cse", "civil services", "ias prelims", "ias mains", "upsc prelims") to "upsc-cse",
            listOf("upsc cds", "combined defence") to "upsc-cds",
            listOf("upsc nda", "nda & na", "nda exam") to "upsc-nda",
            listOf("coast guard", "navik", "yantrik") to "coast-guard",
            listOf("upsc capf", "capf (ac)") to "upsc-capf",
            listOf("upsc ese", "engineering services") to "upsc-ese",
            listOf("upsc epfo", "epfo apfc", "epfo eo", "epfo ") to "epfo",
            listOf("ssc cgl", "combined graduate level") to "ssc-cgl",
            listOf("ssc chsl", "combined higher secondary") to "ssc-chsl",
            listOf("ssc mts", "multi tasking") to "ssc-mts",
            listOf("ssc gd", "gd constable") to "ssc-gd",
            listOf("ssc cpo", "sub inspector in delhi police") to "ssc-cpo",
            listOf("ssc je", "ssc junior engineer") to "ssc-je",
            listOf("ssc steno", "ssc selection post") to "ssc-steno",
            listOf("india post", "gramin dak sevak", "gds ") to "india-post-gds",
            listOf("food corporation of india", "fci ") to "fci",
            listOf("esic ", "employees state insurance") to "esic",
            listOf("nielit", "cdac", "c-dac") to "nielit-cdac",
            // Banking & Insurance
            listOf("ibps po", "probationary officer") to "ibps-po",
            listOf("ibps clerk", "ibps csa") to "ibps-clerk",
            listOf("ibps rrb") to "ibps-rrb",
            listOf("ibps so", "ibps specialist officer") to "ibps-so",
            listOf("sbi po") to "sbi-po",
            listOf("sbi clerk", "junior associate") to "sbi-clerk",
            listOf("sbi so", "sbi specialist", "sbi cbo") to "sbi-so",
            listOf("rbi grade b", "rbi officer") to "rbi-grade-b",
            listOf("rbi assistant") to "rbi-assistant",
            listOf("nabard") to "nabard",
            listOf("sebi ", "exim bank", "sidbi", "ifsca") to "sebi-rbi-reg",
            listOf("lic aao", "lic ado", "lic assistant", "niacl", "uiic", "oicl", "nicl", "united india", "new india assurance", "oriental insurance") to "lic-insurance",
            listOf("crp-csa", "crp csa", "ibps clerk", "ibps csa") to "ibps-clerk",
            listOf("ibps ") to "ibps-po",
            listOf("state bank of india", "sbi ") to "sbi-so",
            listOf("bank of baroda", "punjab national bank", "union bank", "indian bank", "canara bank", "central bank of india") to "bank-so-local",
            listOf("hdfc bank", "icici bank", "axis bank", "federal bank", "idbi bank", "saraswat bank") to "private-banks",
            // Railways & Metro
            listOf("rrb ntpc") to "rrb-ntpc",
            listOf("rrb group d", "rrc group d", "railway level 1") to "rrb-group-d",
            listOf("rrb alp", "assistant loco pilot") to "rrb-alp",
            listOf("rrb je", "rrb junior engineer", "rrb technician") to "rrb-je",
            listOf("rpf ", "railway protection force") to "rpf",
            listOf("rrc ", "northern railway", "western railway", "central railway", "konkan railway", "krcl", "mrvc", "rites", "irctc", "dmrc", "upmrc", "metro rail") to "metro-rail",
            // PSUs & Space
            listOf("ongc") to "ongc",
            listOf("iocl", "indian oil") to "iocl",
            listOf("ntpc ") to "ntpc",
            listOf("bhel") to "bhel",
            listOf("pgcil", "power grid", "powergrid") to "pgcil",
            listOf("bel ", "bharat electronics") to "bel",
            listOf("hal ", "hindustan aeronautics") to "hal",
            listOf("gail") to "gail",
            listOf("hpcl", "bpcl") to "hpcl-bpcl",
            listOf("coal india", "ncl ", "secl", "ccl ", "mcl ", "bccl") to "coal-india",
            listOf("sail ", "nmdc") to "sail-nmdc",
            listOf("nhpc", "sjvn", "nlc ") to "nhpc-nlc",
            listOf("barc ", "npcil") to "barc-npcil",
            listOf("isro") to "isro",
            listOf("hurl", "rcf ", "petronet", "bsnl", "eil ", "mdl ", "grse") to "psu-recruitments",
            // Police & Defence
            listOf("afcat") to "afcat",
            listOf("agniveer", "indian army", "join indian army") to "agniveer-army",
            listOf("indian navy", "navy ssr", "navy mr") to "agniveer-navy",
            listOf("indian air force", "agniveervayu", "airforce") to "agniveer-airforce",
            listOf("drdo") to "drdo",
            listOf("crpf", "bsf", "cisf", "itbp", "ssb ", "assam rifles") to "capf-paramilitary",
            // Teaching, Medical & Law
            listOf("kvs ", "nvs ", "navodaya", "kendriya vidyalaya", "emrs") to "kvs-nvs-emrs",
            listOf("iit ", "nit ", "iiit ", "assistant professor", "associate professor", "professor", "university", "srf", "jrf") to "iit-nit-faculty",
            listOf("upessc", "up tgt", "up pgt", "uptet", "reet ", "htet", "stet", "super tet", "tntet", "otet", "ktet", "maha tet") to "state-tet",
            listOf("aiims", "norcet", "ini-cet", "inicet") to "aiims",
            listOf("jipmer", "nimhans", "icmr", "nhm ", "dhs ", "ilbs") to "nhm-esic-jipmer",
            listOf("district court", "high court", "supreme court", "court attendant", "court assistant", "district judge", "civil judge", "pcs-j", "clat") to "high-court-jobs",
            listOf("anganwadi", "wcd ") to "anganwadi",
            listOf("forest department", "forest guard", "range forest") to "forest-dept",
            // Private, Campus & Apprenticeships
            listOf("tcs nqt", "tcs ninja", "tcs digital", "tcs prime", "tcs off campus") to "tcs-nqt",
            listOf("infosys", "infytq", "hackwithinfy") to "infosys-careers",
            listOf("wipro", "cognizant", "accenture", "zoho", "hcl ", "tech mahindra", "off campus", "off-campus") to "private-tech-corp",
            listOf("apprenticeshipindia", "nats ", "apprentice", "naps ") to "apprentice-india",
            // All 36 States & UTs
            listOf("uppsc", "uppcs") to "uppsc",
            listOf("upsssc") to "upsssc",
            listOf("up police", "upprpb") to "up-police",
            listOf("mppsc") to "mppsc",
            listOf("mpesb", "mp vyapam") to "mpesb",
            listOf("rpsc", "ras ") to "rpsc",
            listOf("rssb", "rsmssb") to "rssb",
            listOf("gpsc") to "gpsc",
            listOf("gsssb", "gpssb") to "gsssb",
            listOf("tnpsc") to "tnpsc",
            listOf("tnusrb") to "tnusrb",
            listOf("appsc", "apslprb") to "appsc",
            listOf("tgpsc", "tspsc", "tslprb", "telangana police") to "tgpsc",
            listOf("kerala psc", "keralapsc") to "keralapsc",
            listOf("kpsc", "kea karnataka", "ksp police") to "kpsc-ka",
            listOf("mpsc maharashtra", "mahabharti") to "mpsc-mh",
            listOf("opsc", "odisha psc") to "opsc",
            listOf("ossc", "osssc") to "ossc-osssc",
            listOf("wbpsc", "wbcs", "pscwb") to "wbpsc",
            listOf("wbprb", "wbssc") to "wbprb",
            listOf("ppsc") to "ppsc",
            listOf("psssb") to "psssb",
            listOf("hpsc") to "hpsc",
            listOf("hssc", "hkrnl") to "hssc",
            listOf("hppsc", "hprca") to "hppsc",
            listOf("jpsc", "jssc") to "jpsc",
            listOf("ukpsc", "uksssc") to "ukpsc",
            listOf("bpsc") to "bpsc",
            listOf("bssc", "csbc", "bihar police") to "bssc",
            listOf("cgpsc", "cg vyapam") to "cgpsc",
            listOf("slprb assam", "assam psc", "apsc ") to "apsc-assam",
            listOf("dsssb", "delhi police") to "dsssb",
            listOf("jkpsc", "jkssb", "j&k police") to "jkssb",
            listOf("ladakh", "lahdc") to "ladakh",
            listOf("meghalaya psc") to "meghalayapsc",
            listOf("manipur ssc", "mpsc manipur") to "manipur-psc",
            listOf("mizoram psc") to "mzpsc",
            listOf("npsc", "nagaland psc") to "npsc",
            listOf("sikkim psc", "spsc") to "spsc",
            listOf("tripura psc", "tpsc", "trbt") to "tpsc",
            listOf("arunachal", "apssb") to "arpsc",
            listOf("goa psc") to "goapsc",
            listOf("puducherry") to "puducherry",
            listOf("chandigarh") to "chandigarh",
            listOf("a&n police", "andaman") to "andaman",
            listOf("lakshadweep") to "lakshadweep",
            listOf("dadra", "daman") to "dadra-daman"
        )

        for ((patterns, family) in rules) {
            if (patterns.any { it in lower }) return family to null
        }

        val fallback = when (sourceId) {
            "upsc" -> "upsc-cse"
            "ugcnet" -> "ugc-net"
            "csirnet" -> "csir-net"
            "cuet" -> "cuet-ug"
            "neet" -> "neet-ug"
            "nbe" -> "neet-pg"
            "ctet" -> "ctet"
            "aiims" -> "aiims"
            "isro" -> "isro"
            "drdo" -> "drdo"
            "bel" -> "bel"
            "ntpc" -> "ntpc"
            "ongc" -> "ongc"
            "iocl" -> "iocl"
            "bhel" -> "bhel"
            "pgcil" -> "pgcil"
            "hal" -> "hal"
            "nabard" -> "nabard"
            "sebi" -> "sebi-rbi-reg"
            "lic" -> "lic-insurance"
            "sci" -> "high-court-jobs"
            "kvs" -> "kvs-nvs-emrs"
            "jipmer", "esic" -> "nhm-esic-jipmer"
            "rbi" -> "rbi-grade-b"
            "indian-army" -> "agniveer-army"
            "indian-navy" -> "agniveer-navy"
            "indian-airforce" -> "agniveer-airforce"
            "uppsc" -> "uppsc"
            "upsssc" -> "upsssc"
            "mppsc" -> "mppsc"
            "rpsc" -> "rpsc"
            "rssb" -> "rssb"
            "gpsc" -> "gpsc"
            "tnpsc" -> "tnpsc"
            "appsc" -> "appsc"
            "tgpsc" -> "tgpsc"
            "keralapsc" -> "keralapsc"
            "kpsc-ka" -> "kpsc-ka"
            "mpsc-mh" -> "mpsc-mh"
            "opsc" -> "opsc"
            "wbpsc" -> "wbpsc"
            "ppsc" -> "ppsc"
            "hppsc" -> "hppsc"
            "cgpsc" -> "cgpsc"
            "apsc-assam" -> "apsc-assam"
            "dsssb" -> "dsssb"
            "jkssb" -> "jkssb"
            "hpsc" -> "hpsc"
            "jpsc" -> "jpsc"
            "ukpsc" -> "ukpsc"
            "bpsc" -> "bpsc"
            "tcs-nextstep" -> "tcs-nqt"
            "infosys-careers" -> "infosys-careers"
            "apprenticeshipindia" -> "apprentice-india"
            else -> "unmatched"
        }
        return fallback to null
    }

    private val barePortalNoiseTitles = setOf(
        "union public service commission",
        "recruitment related announcements",
        "notifications",
        "results",
        "recruitment calendar",
        "recruitment notifications",
        "view examination results",
        "view recruitment schedule",
        "latest notifications"
    )
    private val materialLigatureNoiseRe = Regex(
        """\b(assignment|calendar_month|notifications_active|chevron_right|arrow_forward|open_in_new)\b""",
        RegexOption.IGNORE_CASE
    )
    private val titleNoiseSubstrings = listOf(
        "portal unavailable", "under maintenance", "axiom-4", "undocking",
        "hackathon", "latest government jobs on", "all india vacancies open now",
        "latest railway jobs 20", "latest apprentice govt jobs",
        "class 1 admission", "bihar board 10th", "bihar board 12th",
        "bihar board matric", "matric model paper"
    )

    private val leadingDatePrefixRe = Regex(
        """^\s*\d{1,2}\s+(?:jan|feb|mar|apr|may|jun|jul|aug|sep|sept|oct|nov|dec)[a-z]*\.?\s+20\d{2}\s*[-–—:|]?\s*""",
        RegexOption.IGNORE_CASE
    )

    /**
     * Strips leading portal expiry/listing date prefixes such as UPPSC's "26 Dec 2026 RESULT OF...".
     */
    fun stripLeadingDatePrefix(rawTitle: String): String {
        val stripped = leadingDatePrefixRe.replace(rawTitle, "").trim()
        return if (stripped.length >= 10) stripped else rawTitle.trim()
    }

    fun isNoisePortalTitle(rawTitle: String): Boolean {
        val cleaned = materialLigatureNoiseRe.replace(rawTitle, " ")
            .lowercase(Locale.ROOT)
            .replace(Regex("""\bview (examination results|recruitment schedule)\b"""), " ")
            .replace(nonAlnumRe, " ")
            .replace(multiSpaceRe, " ")
            .trim()
        if (cleaned.length < 10) return true
        if (cleaned in barePortalNoiseTitles) return true
        val lower = rawTitle.lowercase(Locale.ROOT)
        return titleNoiseSubstrings.any { it in lower }
    }

    /**
     * Never display vague labels like "Other Central & State Notices" or "Other Central PSUs".
     * Extracts the specific exam / recruiting body directly from the notice title when unmatched.
     */
    fun specificExamDisplayName(
        familyId: String,
        familyName: String,
        title: String,
        orgAbbr: String = ""
    ): String {
        val isGeneric = familyId == "unmatched" ||
            familyId == "psu-recruitments" ||
            familyName.isBlank() ||
            familyName.equals(familyId, ignoreCase = true) ||
            familyName.startsWith("Other ", ignoreCase = true) ||
            familyName.equals("Direct Dept. & State Recruitment", ignoreCase = true)
        if (!isGeneric) return familyName

        val stripped = materialLigatureNoiseRe.replace(title, " ")
            .replace(Regex("""\s*[-–|:]\s*(apply online|apply offline|walk-in|download pdf|check details|out now|link active).*$""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""\bfor\s+\d[\d,+]*\s*(posts?|vacancies?|seats?)\b.*$""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""\s+"""), " ")
            .trim()
        if (stripped.length >= 6) {
            return if (stripped.length > 52) stripped.take(51).substringBeforeLast(' ').ifBlank { stripped.take(51) } + "…" else stripped
        }
        return orgAbbr.takeIf { it.isNotBlank() && !it.equals("NCS", ignoreCase = true) && !it.equals("ANDROID-FEED", ignoreCase = true) }
            ?: "Government Recruitment"
    }

    private fun parseMonth(raw: String): Int? = when {
        raw.startsWith("jan", true) -> 1
        raw.startsWith("feb", true) -> 2
        raw.startsWith("mar", true) -> 3
        raw.startsWith("apr", true) -> 4
        raw.equals("may", true) -> 5
        raw.startsWith("jun", true) -> 6
        raw.startsWith("jul", true) -> 7
        raw.startsWith("aug", true) -> 8
        raw.startsWith("sep", true) -> 9
        raw.startsWith("oct", true) -> 10
        raw.startsWith("nov", true) -> 11
        raw.startsWith("dec", true) -> 12
        else -> null
    }

    private fun inferStageFromContext(context: String, isRangeEnd: Boolean): String? {
        val low = context.lowercase(Locale.ROOT)
        // Ignore age-calculation cutoff dates & historical reference dates in prose
        if (listOf(
                "age as on", "as on ", "born between", "born not earlier", "born not later",
                "dob ", "date of birth", "updated on", "posted on", "published on", "age limit as on"
            ).any { it in low }
        ) return null

        if (("corrigendum" in low || "extended" in low) &&
            ("last date" in low || "application" in low || "closing" in low)
        ) return "application_end"

        if ("correction" in low) {
            return if (isRangeEnd || "last" in low || "end" in low || "close" in low) "correction_end" else "correction_start"
        }
        if ("admit card" in low || "hall ticket" in low || "call letter" in low) return "admit_card"
        if ("answer key" in low || "response sheet" in low) return "answer_key"
        if ("result" in low || "scorecard" in low || "merit list" in low) return "result"
        if ("interview" in low || "viva" in low || "walk-in" in low || "walk in" in low) return "interview"
        if ("counselling" in low || "counseling" in low) return "counselling"

        val hasExamContext = listOf(
            "exam date", "examination date", "exam scheduled", "exam will be held",
            "written exam", "cbt exam", "prelims", "mains", "tier 1", "tier-1",
            "tier 2", "tier-2", "test date", "exam on", "held on"
        ).any { it in low }
        if (hasExamContext) return "exam"

        val hasClosingContext = listOf(
            "last date", "closing date", "deadline", "apply by", "apply till",
            "apply before", "application closes", "application end", "end date",
            "submission date", "final date", "due date", "closes on", "last day"
        ).any { it in low }
        if (hasClosingContext) return "application_end"

        val hasOpeningContext = listOf(
            "application start", "apply online from", "registration opens",
            "commencement of", "application window", "apply from", "starts from",
            "online application", "registration from"
        ).any { it in low }
        if (hasOpeningContext) {
            return if (isRangeEnd) "application_end" else "application_start"
        }

        if (listOf("notification date", "official notification", "advt date").any { it in low }) {
            return "notification"
        }

        // Reject uncontextualized prose dates so random blog/article dates never flood the calendar
        return null
    }

    private fun inferStageForSpan(text: String, start: Int, end: Int, isRangeEnd: Boolean): String? {
        val lo = (start - 64).coerceAtLeast(0)
        val rawPrefix = text.substring(lo, start)
        val prefix = rawPrefix.substringAfterLast(',').substringAfterLast(';').substringAfterLast('\n').substringAfterLast(". ")
        val hi = (end + 32).coerceAtMost(text.length)
        val rawSuffix = text.substring(end, hi)
        val suffix = rawSuffix.substringBefore(',').substringBefore(';').substringBefore('\n').substringBefore(". ")
        val pre = inferStageFromContext(prefix, isRangeEnd)
        if (pre != null) return pre
        return inferStageFromContext(suffix, isRangeEnd)
    }

    fun extractDatesAndStages(text: String, publishedAt: LocalDate? = null): List<ExtractedDate> {
        val found = mutableListOf<ExtractedDate>()
        val today = com.example.notify.IstTime.today()
        val minAllowed = today.minusDays(14)
        val maxAllowed = today.plusDays(540)
        val defaultYear = publishedAt?.year ?: today.year

        fun acceptDate(dt: LocalDate): Boolean = !dt.isBefore(minAllowed) && !dt.isAfter(maxAllowed)

        for (m in rangeSameMonthRe.findAll(text)) {
            val d1 = m.groupValues[1].toIntOrNull() ?: continue
            val d2 = m.groupValues[2].toIntOrNull() ?: continue
            val mon = parseMonth(m.groupValues[3]) ?: continue
            val y = m.groupValues[4].toIntOrNull() ?: continue
            if (y !in 2025..2035) continue
            val startStage = inferStageForSpan(text, m.range.first, m.range.last + 1, false)
            val endStage = inferStageForSpan(text, m.range.first, m.range.last + 1, true)
            if (startStage != null) {
                runCatching { LocalDate.of(y, mon, d1) }.getOrNull()?.takeIf(::acceptDate)?.let { dt ->
                    found += ExtractedDate(startStage, dt, false, "From range: ${m.value}")
                }
            }
            // For multi-day exam ranges (e.g., 14-18 Dec), record start date only so every single day doesn't duplicate
            if (endStage != null && endStage != "exam") {
                runCatching { LocalDate.of(y, mon, d2) }.getOrNull()?.takeIf(::acceptDate)?.let { dt ->
                    found += ExtractedDate(endStage, dt, false, "From range: ${m.value}")
                }
            }
        }

        for (m in numericDateRe.findAll(text)) {
            val day = m.groupValues[1].toIntOrNull() ?: continue
            val mon = m.groupValues[2].toIntOrNull() ?: continue
            val year = m.groupValues[3].toIntOrNull() ?: continue
            if (year !in 2025..2035) continue
            val stage = inferStageForSpan(text, m.range.first, m.range.last + 1, false) ?: continue
            runCatching { LocalDate.of(year, mon, day) }.getOrNull()?.takeIf(::acceptDate)?.let { dt ->
                val ambiguous = day <= 12 && mon <= 12 && day != mon
                found += ExtractedDate(
                    stage = stage,
                    eventDate = dt,
                    needsReview = ambiguous,
                    note = if (ambiguous) "Ambiguous numeric date '${m.value}' interpreted as DD/MM/YYYY" else null
                )
            }
        }

        for (m in dmyWordRe.findAll(text)) {
            val day = m.groupValues[1].toIntOrNull() ?: continue
            val mon = parseMonth(m.groupValues[2]) ?: continue
            val explicitYear = m.groupValues[3].toIntOrNull()
            if (explicitYear == null && publishedAt == null) continue
            val year = explicitYear ?: defaultYear
            if (year !in 2025..2035) continue
            val stage = inferStageForSpan(text, m.range.first, m.range.last + 1, false) ?: continue
            runCatching { LocalDate.of(year, mon, day) }.getOrNull()?.takeIf(::acceptDate)?.let { dt ->
                found += ExtractedDate(stage, dt)
            }
        }

        for (m in mdyWordRe.findAll(text)) {
            val mon = parseMonth(m.groupValues[1]) ?: continue
            val day = m.groupValues[2].toIntOrNull() ?: continue
            val year = m.groupValues[3].toIntOrNull() ?: continue
            if (year !in 2025..2035) continue
            val stage = inferStageForSpan(text, m.range.first, m.range.last + 1, false) ?: continue
            runCatching { LocalDate.of(year, mon, day) }.getOrNull()?.takeIf(::acceptDate)?.let { dt ->
                found += ExtractedDate(stage, dt)
            }
        }

        val deduped = mutableListOf<ExtractedDate>()
        for (item in found) {
            if (deduped.none { it.stage == item.stage && it.eventDate == item.eventDate }) {
                deduped += item
            }
        }
        return deduped
    }
}
