package com.example.data.local

import android.content.Context
import com.example.data.ingest.ExamNormalizer
import com.example.data.model.ExamFamilyEntity
import com.example.data.model.NoticeDateEntity
import com.example.data.model.NoticeEntity
import com.example.data.model.NoticeSourceEntity
import com.example.data.model.OrganisationEntity
import com.example.data.model.SourceEntity
import org.json.JSONObject

object SeedData {

    private val GATE_PAPERS_JSON = """[
        {"code":"CS","name":"Computer Science and Information Technology"},
        {"code":"DA","name":"Data Science and Artificial Intelligence"},
        {"code":"EC","name":"Electronics and Communication Engineering"},
        {"code":"EE","name":"Electrical Engineering"},
        {"code":"ME","name":"Mechanical Engineering"},
        {"code":"CE","name":"Civil Engineering"},
        {"code":"CH","name":"Chemical Engineering"},
        {"code":"IN","name":"Instrumentation Engineering"},
        {"code":"AE","name":"Aerospace Engineering"},
        {"code":"BT","name":"Biotechnology"},
        {"code":"MA","name":"Mathematics"},
        {"code":"PH","name":"Physics"},
        {"code":"CY","name":"Chemistry"},
        {"code":"XL","name":"Life Sciences"},
        {"code":"XH","name":"Humanities and Social Sciences (Economics, English, Linguistics, Philosophy, Psychology, Sociology)"},
        {"code":"ES","name":"Environmental Science and Engineering"},
        {"code":"ST","name":"Statistics"}
    ]""".trimIndent()

    suspend fun seedIfEmpty(context: Context, dao: JobAlertDao) {
        // 1. Load & upsert Organisations, Exam/Job Families, and 72 Sources from bundled catalog_v2.json
        //    only once per catalog_commit (or when tables are empty), avoiding repeat JSON parses on every sync.
        val prefs = context.getSharedPreferences("jobdedo_seed", Context.MODE_PRIVATE)
        val hasOrgs = dao.countOrganisations() > 0
        val seededCommit = prefs.getString("catalog_commit", null)
        val rawJson = context.assets.open("catalog_v2.json").bufferedReader().use { it.readText() }
        val root = JSONObject(rawJson)
        val catalogCommit = root.optString("source_commit", "v2")
        if (!hasOrgs || seededCommit != catalogCommit) {
            val orgsArr = root.getJSONArray("organisations")
            val orgs = ArrayList<OrganisationEntity>(orgsArr.length())
            for (i in 0 until orgsArr.length()) {
                val o = orgsArr.getJSONObject(i)
                orgs += OrganisationEntity(
                    id = o.getString("id"),
                    name = o.getString("name"),
                    abbreviation = o.getString("abbreviation"),
                    homepage = o.getString("homepage"),
                    kind = o.getString("kind"),
                    sector = o.optString("sector", "central"),
                    stateCode = o.optString("stateCode").takeIf { it.isNotBlank() && it != "null" }
                )
            }
            dao.insertOrganisations(orgs)
            dao.updateOrganisations(orgs)

            val famsArr = root.getJSONArray("families")
            val families = ArrayList<ExamFamilyEntity>(famsArr.length())
            for (i in 0 until famsArr.length()) {
                val f = famsArr.getJSONObject(i)
                val hasGate = f.optBoolean("hasGatePapers", false)
                families += ExamFamilyEntity(
                    id = f.getString("id"),
                    slug = f.getString("slug"),
                    name = f.getString("name"),
                    orgId = f.getString("orgId"),
                    category = f.getString("category"),
                    description = f.getString("description"),
                    papersJson = if (hasGate) GATE_PAPERS_JSON else null,
                    active = true,
                    sector = f.optString("sector", "central"),
                    stateCode = f.optString("stateCode").takeIf { it.isNotBlank() && it != "null" },
                    qualificationLevel = f.optString("qualificationLevel").takeIf { it.isNotBlank() && it != "null" }
                )
            }
            dao.insertFamilies(families)
            dao.updateFamilies(families)

            val srcArr = root.getJSONArray("sources")
            val sources = ArrayList<SourceEntity>(srcArr.length())
            for (i in 0 until srcArr.length()) {
                val s = srcArr.getJSONObject(i)
                sources += SourceEntity(
                    id = s.getString("id"),
                    name = s.getString("name"),
                    homepage = s.getString("homepage"),
                    feedUrl = s.optString("feedUrl").takeIf { it.isNotBlank() && it != "null" },
                    kind = s.getString("kind"),
                    tier = s.getInt("tier"),
                    parser = s.getString("parser"),
                    cadence = s.getString("cadence"),
                    enabled = s.optBoolean("enabled", true),
                    officialDomains = s.optString("officialDomains", ""),
                    notes = s.optString("notes", "")
                )
            }
            dao.upsertSourcesPreservingState(sources)
            prefs.edit().putString("catalog_commit", catalogCommit).apply()
        }

        // 2. Purge any legacy placeholder / fabricated sample notices immediately - zero fake jobs!
        dao.deleteSampleNotices()

        // 3. Seed baseline official calendars only when the database has no notices yet,
        //    so periodic syncs never overwrite live updates or operator edits.
        if (dao.countNotices() > 0) return

        val verifiedNotices = listOf(
            verifiedNotice(
                id = "01950001-0000-7000-8000-000000000001",
                familyId = "ugc-net",
                slug = "ugc-net-december-2026-official",
                title = "UGC NET December 2026 Examination (NTA)",
                kind = "exam",
                officialUrl = "https://ugcnet.nta.nic.in/",
                summary = "Official NTA CBT schedule for JRF, Assistant Professor & PhD admission: Dec 14, 15, 16, 17, 18 & 21, 2026 in two shifts (9 AM–12 PM & 3 PM–6 PM).",
                publishedAt = "2026-11-19",
                sourceId = "ugcnet",
                cycleLabel = "Dec 2026",
                papers = null,
                sector = "teaching",
                vacancies = "JRF & Asst. Prof.",
                qualification = "Post Graduate",
                advtNo = "NTA-UGCNET-DEC2026",
                location = "All India CBT"
            ),
            verifiedNotice(
                id = "01950001-0000-7000-8000-000000000002",
                familyId = "ibps-rrb",
                slug = "ibps-rrb-officer-scale-2026-official",
                title = "IBPS RRB Officer Scale I, II & III 2026 Mains / Single Exam",
                kind = "job",
                officialUrl = "https://www.ibps.in/",
                summary = "Official IBPS CRP RRB-XV schedule: Officer Scale-I Mains and Officer Scale-II & III Single Examination scheduled on Dec 20, 2026.",
                publishedAt = "2026-01-16",
                sourceId = "ibps",
                cycleLabel = "2026-27",
                papers = null,
                sector = "banking",
                vacancies = "Officer Scale I / II / III",
                qualification = "Graduate",
                advtNo = "CRP-RRB-XV",
                location = "All India RRBs"
            ),
            verifiedNotice(
                id = "01950001-0000-7000-8000-000000000003",
                familyId = "upsc-nda",
                slug = "upsc-nda-1-2027-official",
                title = "UPSC NDA & NA Examination (I) 2027",
                kind = "exam",
                officialUrl = "https://upsc.gov.in/",
                summary = "Official UPSC Annual Calendar 2027: Notification published Dec 2, 2026; last date for online application Dec 22, 2026 (6:00 PM); exam on Apr 11, 2027.",
                publishedAt = "2026-12-02",
                sourceId = "upsc",
                cycleLabel = "I 2027",
                papers = null,
                sector = "police_defence",
                vacancies = "Army / Navy / Air Force",
                qualification = "12th Pass",
                advtNo = "UPSC-NDA-I-2027",
                location = "All India"
            ),
            verifiedNotice(
                id = "01950001-0000-7000-8000-000000000004",
                familyId = "upsc-cds",
                slug = "upsc-cds-1-2027-official",
                title = "UPSC Combined Defence Services (CDS I) 2027",
                kind = "job",
                officialUrl = "https://upsc.gov.in/",
                summary = "Official UPSC Annual Calendar 2027: Notification published Dec 2, 2026; last date to apply Dec 22, 2026 (6:00 PM); written exam on Apr 11, 2027.",
                publishedAt = "2026-12-02",
                sourceId = "upsc",
                cycleLabel = "I 2027",
                papers = null,
                sector = "police_defence",
                vacancies = "IMA / INA / AFA / OTA",
                qualification = "Graduate",
                advtNo = "UPSC-CDS-I-2027",
                location = "All India"
            ),
            verifiedNotice(
                id = "01950001-0000-7000-8000-000000000005",
                familyId = "ibps-clerk",
                slug = "ibps-clerk-csa-xvi-2026-official",
                title = "IBPS Customer Service Associate (Clerk) CRP CSA-XVI Mains",
                kind = "job",
                officialUrl = "https://www.ibps.in/",
                summary = "Official IBPS 2026–27 calendar: CRP CSA-XVI Mains Examination scheduled for Dec 27, 2026 across participating public sector banks.",
                publishedAt = "2026-01-16",
                sourceId = "ibps",
                cycleLabel = "2026-27",
                papers = null,
                sector = "banking",
                vacancies = "Public Sector Banks",
                qualification = "Graduate",
                advtNo = "CRP-CSA-XVI",
                location = "All India"
            ),
            verifiedNotice(
                id = "01950001-0000-7000-8000-000000000006",
                familyId = "jee-main",
                slug = "nta-jee-main-2027-session-1-official",
                title = "NTA JEE (Main) 2027 Session 1 & 2 Examination",
                kind = "exam",
                officialUrl = "https://jeemain.nta.nic.in/",
                summary = "Official NTA JEE Main 2027 schedule: Session 1 CBT on Jan 20, 21, 22, 23, 24 & 28, 2027; Session 2 registration Jan 5 – Feb 3, 2027; Session 2 exam Apr 2–7, 2027.",
                publishedAt = "2026-10-24",
                sourceId = "nta",
                cycleLabel = "2027",
                papers = null,
                sector = "engineering",
                vacancies = "NITs / IIITs / GFTIs",
                qualification = "12th Pass",
                advtNo = "NTA-JEEMAIN-2027",
                location = "All India CBT"
            ),
            verifiedNotice(
                id = "01950001-0000-7000-8000-000000000007",
                familyId = "ibps-rrb",
                slug = "ibps-rrb-office-assistant-2027-official",
                title = "IBPS RRB Office Assistant (Clerk) Mains 2027",
                kind = "job",
                officialUrl = "https://www.ibps.in/",
                summary = "Official IBPS CRP RRB-XV calendar: Office Assistant (Multipurpose) Mains Examination on Jan 30, 2027.",
                publishedAt = "2026-01-16",
                sourceId = "ibps",
                cycleLabel = "2026-27",
                papers = null,
                sector = "banking",
                vacancies = "Regional Rural Banks",
                qualification = "Graduate",
                advtNo = "CRP-RRB-XV-OA",
                location = "All India RRBs"
            ),
            verifiedNotice(
                id = "01950001-0000-7000-8000-000000000008",
                familyId = "upsc-ese",
                slug = "upsc-ese-ies-2027-official",
                title = "UPSC Engineering Services (ESE / IES) 2027",
                kind = "job",
                officialUrl = "https://upsc.gov.in/",
                summary = "Official UPSC Annual Calendar 2027: ESE Preliminary Exam on Jan 31, 2027; Mains Exam on Jun 18, 2027.",
                publishedAt = "2026-09-16",
                sourceId = "upsc",
                cycleLabel = "2027",
                papers = null,
                sector = "engineering",
                vacancies = "Central Engg. Services",
                qualification = "B.E./B.Tech",
                advtNo = "UPSC-ESE-2027",
                location = "All India"
            ),
            verifiedNotice(
                id = "01940001-0000-7000-8000-000000000001",
                familyId = "gate",
                slug = "gate-2027-schedule-iit-madras",
                title = "GATE 2027 Examination (IIT Madras)",
                kind = "exam",
                officialUrl = "https://gate2027.iitm.ac.in/",
                summary = "Official GATE 2027 organising institute is IIT Madras. Examinations across 30 papers (including CS, DA, XH & RA) on Feb 6, 7, 13, 14, 20 & 21, 2027; results on Mar 19, 2027.",
                publishedAt = "2026-08-25",
                sourceId = "gate",
                cycleLabel = "2027",
                papers = "CS,DA,EC,EE,ME,CE,XH,M.Tech",
                sector = "engineering",
                vacancies = "M.Tech / PSU Score",
                qualification = "B.E./B.Tech, Graduate",
                advtNo = "GATE-2027",
                location = "All India CBT"
            ),
            verifiedNotice(
                id = "01950001-0000-7000-8000-000000000009",
                familyId = "upsc-cse",
                slug = "upsc-cse-2027-official-calendar",
                title = "UPSC Civil Services (CSE / IAS) 2027",
                kind = "exam",
                officialUrl = "https://upsc.gov.in/",
                summary = "Official UPSC Annual Calendar 2027: Notification Jan 12, 2027; last date to apply Feb 2, 2027; Prelims May 23, 2027; Mains Aug 20, 2027.",
                publishedAt = "2026-06-01",
                sourceId = "upsc",
                cycleLabel = "2027",
                papers = null,
                sector = "central",
                vacancies = "IAS / IPS / IFS / Group A",
                qualification = "Graduate",
                advtNo = "UPSC-CSP-2027",
                location = "All India"
            ),
            verifiedNotice(
                id = "01950001-0000-7000-8000-000000000010",
                familyId = "upsc-capf",
                slug = "upsc-capf-ac-2027-official-calendar",
                title = "UPSC CAPF Assistant Commandant (AC) 2027",
                kind = "job",
                officialUrl = "https://upsc.gov.in/",
                summary = "Official UPSC Annual Calendar 2027: Notification Feb 17, 2027; last date to apply Mar 9, 2027; written exam Jul 4, 2027 (BSF, CRPF, CISF, ITBP, SSB).",
                publishedAt = "2026-06-01",
                sourceId = "upsc",
                cycleLabel = "2027",
                papers = null,
                sector = "police_defence",
                vacancies = "CAPF Group A Officers",
                qualification = "Graduate",
                advtNo = "UPSC-CAPF-2027",
                location = "All India"
            ),
            verifiedNotice(
                id = "01950001-0000-7000-8000-000000000011",
                familyId = "upsc-nda",
                slug = "upsc-nda-2-2027-official",
                title = "UPSC NDA & NA Examination (II) 2027",
                kind = "exam",
                officialUrl = "https://upsc.gov.in/",
                summary = "Official UPSC Annual Calendar 2027: Notification May 12, 2027; last date to apply Jun 1, 2027; written examination on Sep 19, 2027.",
                publishedAt = "2026-06-01",
                sourceId = "upsc",
                cycleLabel = "II 2027",
                papers = null,
                sector = "police_defence",
                vacancies = "Army / Navy / Air Force",
                qualification = "12th Pass",
                advtNo = "UPSC-NDA-II-2027",
                location = "All India"
            ),
            verifiedNotice(
                id = "01950001-0000-7000-8000-000000000012",
                familyId = "upsc-cds",
                slug = "upsc-cds-2-2027-official",
                title = "UPSC Combined Defence Services (CDS II) 2027",
                kind = "job",
                officialUrl = "https://upsc.gov.in/",
                summary = "Official UPSC Annual Calendar 2027: Notification May 12, 2027; last date to apply Jun 1, 2027; written examination on Sep 19, 2027.",
                publishedAt = "2026-06-01",
                sourceId = "upsc",
                cycleLabel = "II 2027",
                papers = null,
                sector = "police_defence",
                vacancies = "IMA / INA / AFA / OTA",
                qualification = "Graduate",
                advtNo = "UPSC-CDS-II-2027",
                location = "All India"
            ),
            verifiedNotice(
                id = "01950001-0000-7000-8000-000000000013",
                familyId = "rbi-grade-b",
                slug = "rbi-grade-a-dr-general-2026-official",
                title = "RBI Officers in Grade 'A' (DR) General - CSG Cadre 2026",
                kind = "job",
                officialUrl = "https://www.rbi.org.in/",
                summary = "Official RBI Services Board recruitment (Advt. RBISB/DA/03/2026-27) for 40 Grade 'A' Officers. Apply Dec 4 – Dec 24, 2026 (6:00 PM); online exam on Jan 18, 2027.",
                publishedAt = "2026-12-04",
                sourceId = "rbi",
                cycleLabel = "2026-27",
                papers = null,
                sector = "banking",
                vacancies = "40 Posts",
                qualification = "Graduate",
                advtNo = "RBISB/DA/03/2026-27",
                location = "All India RBI"
            ),
            verifiedNotice(
                id = "01950001-0000-7000-8000-000000000014",
                familyId = "sbi-so",
                slug = "sbi-rajbhasha-adhikari-sco-2026-official",
                title = "SBI Rajbhasha Adhikari (Specialist Cadre Officer JMGS-I) 2026",
                kind = "job",
                officialUrl = "https://sbi.bank.in/web/careers",
                summary = "Official SBI CRPD notification (CRPD/SCO/2026-27/32) for 21 regular Rajbhasha Adhikari posts. Online registration closes Dec 20, 2026; test tentatively in Jan 2027.",
                publishedAt = "2026-11-30",
                sourceId = "sbi",
                cycleLabel = "2026-27",
                papers = null,
                sector = "banking",
                vacancies = "21 Posts",
                qualification = "Post Graduate",
                advtNo = "CRPD/SCO/2026-27/32",
                location = "All India SBI"
            ),
            verifiedNotice(
                id = "01950001-0000-7000-8000-000000000015",
                familyId = "sbi-so",
                slug = "sbi-sco-circle-defence-capf-advisor-2026-official",
                title = "SBI Specialist Cadre Officer (Circle Defence & CAPF Advisor) 2026",
                kind = "job",
                officialUrl = "https://sbi.bank.in/web/careers",
                summary = "Official SBI CRPD engagement (CRPD/SCO/2026-27/33) for Circle Defence Banking Advisor & Circle Advisor (CAPF). Last date to apply online: Dec 31, 2026.",
                publishedAt = "2026-12-10",
                sourceId = "sbi",
                cycleLabel = "2026-27",
                papers = null,
                sector = "banking",
                vacancies = "Specialist Cadre",
                qualification = "Graduate",
                advtNo = "CRPD/SCO/2026-27/33",
                location = "All India SBI"
            )
        )
        dao.upsertNotices(verifiedNotices)

        val verifiedDates = listOf(
            NoticeDateEntity("01950002-0000-7000-8000-000000000001", "01950001-0000-7000-8000-000000000001", "exam", "2026-12-14", "day", "official", "ugcnet", "https://ugcnet.nta.nic.in/", "Official NTA CBT dates: Dec 14–18 & Dec 21, 2026.", false, "2026-12-01T06:00:00Z"),
            NoticeDateEntity("01950002-0000-7000-8000-000000000002", "01950001-0000-7000-8000-000000000002", "exam", "2026-12-20", "day", "official", "ibps", "https://www.ibps.in/", "IBPS RRB Officer Scale I Mains & Scale II/III Single Exam.", false, "2026-12-01T06:00:00Z"),
            NoticeDateEntity("01950002-0000-7000-8000-000000000003", "01950001-0000-7000-8000-000000000003", "application_end", "2026-12-22", "day", "official", "upsc", "https://upsc.gov.in/", "Last date to apply online (up to 6:00 PM IST).", false, "2026-12-02T06:00:00Z"),
            NoticeDateEntity("01950002-0000-7000-8000-000000000004", "01950001-0000-7000-8000-000000000003", "exam", "2027-04-11", "day", "official", "upsc", "https://upsc.gov.in/", "UPSC NDA & NA (I) 2027 written examination.", false, "2026-12-02T06:00:00Z"),
            NoticeDateEntity("01950002-0000-7000-8000-000000000005", "01950001-0000-7000-8000-000000000004", "application_end", "2026-12-22", "day", "official", "upsc", "https://upsc.gov.in/", "Last date to apply online (up to 6:00 PM IST).", false, "2026-12-02T06:00:00Z"),
            NoticeDateEntity("01950002-0000-7000-8000-000000000006", "01950001-0000-7000-8000-000000000004", "exam", "2027-04-11", "day", "official", "upsc", "https://upsc.gov.in/", "UPSC CDS (I) 2027 written examination.", false, "2026-12-02T06:00:00Z"),
            NoticeDateEntity("01950002-0000-7000-8000-000000000007", "01950001-0000-7000-8000-000000000005", "exam", "2026-12-27", "day", "official", "ibps", "https://www.ibps.in/", "IBPS CSA-XVI (Clerk) Mains Exam.", false, "2026-12-01T06:00:00Z"),
            NoticeDateEntity("01950002-0000-7000-8000-000000000008", "01950001-0000-7000-8000-000000000006", "exam", "2027-01-20", "day", "official", "nta", "https://jeemain.nta.nic.in/", "JEE Main 2027 Session 1 CBT: Jan 20, 21, 22, 23, 24 & 28, 2027.", false, "2026-12-13T06:00:00Z"),
            NoticeDateEntity("01950002-0000-7000-8000-000000000024", "01950001-0000-7000-8000-000000000006", "application_end", "2027-02-03", "day", "official", "nta", "https://jeemain.nta.nic.in/", "JEE Main 2027 Session 2 online registration closes.", false, "2026-12-13T06:00:00Z"),
            NoticeDateEntity("01950002-0000-7000-8000-000000000017", "01950001-0000-7000-8000-000000000006", "exam", "2027-04-02", "day", "official", "nta", "https://jeemain.nta.nic.in/", "JEE Main 2027 Session 2 CBT window: Apr 2–7, 2027.", false, "2026-12-13T06:00:00Z"),
            NoticeDateEntity("01950002-0000-7000-8000-000000000009", "01950001-0000-7000-8000-000000000007", "exam", "2027-01-30", "day", "official", "ibps", "https://www.ibps.in/", "IBPS RRB Office Assistant (Clerk) Mains Exam.", false, "2026-12-01T06:00:00Z"),
            NoticeDateEntity("01950002-0000-7000-8000-000000000010", "01950001-0000-7000-8000-000000000008", "exam", "2027-01-31", "day", "official", "upsc", "https://upsc.gov.in/", "UPSC ESE / IES 2027 Preliminary Examination.", false, "2026-12-01T06:00:00Z"),
            NoticeDateEntity("01950002-0000-7000-8000-000000000025", "01950001-0000-7000-8000-000000000008", "exam", "2027-06-18", "day", "official", "upsc", "https://upsc.gov.in/", "UPSC ESE / IES 2027 Main Examination.", false, "2026-12-13T06:00:00Z"),
            NoticeDateEntity("01940002-0000-7000-8000-000000000001", "01940001-0000-7000-8000-000000000001", "exam", "2027-02-06", "day", "official", "gate", "https://gate2027.iitm.ac.in/", "GATE 2027 CBT: Feb 6, 7, 13, 14, 20 & 21, 2027.", false, "2026-12-01T06:00:00Z"),
            NoticeDateEntity("01950002-0000-7000-8000-000000000011", "01950001-0000-7000-8000-000000000009", "notification", "2027-01-12", "day", "official", "upsc", "https://upsc.gov.in/", "UPSC CSE 2027 official notification release.", false, "2026-12-13T06:00:00Z"),
            NoticeDateEntity("01950002-0000-7000-8000-000000000012", "01950001-0000-7000-8000-000000000009", "application_end", "2027-02-02", "day", "official", "upsc", "https://upsc.gov.in/", "UPSC CSE 2027 last date for online application.", false, "2026-12-01T06:00:00Z"),
            NoticeDateEntity("01950002-0000-7000-8000-000000000013", "01950001-0000-7000-8000-000000000009", "exam", "2027-05-23", "day", "official", "upsc", "https://upsc.gov.in/", "UPSC Civil Services Prelims 2027.", false, "2026-12-01T06:00:00Z"),
            NoticeDateEntity("01950002-0000-7000-8000-000000000026", "01950001-0000-7000-8000-000000000009", "exam", "2027-08-20", "day", "official", "upsc", "https://upsc.gov.in/", "UPSC Civil Services Mains 2027.", false, "2026-12-13T06:00:00Z"),
            NoticeDateEntity("01950002-0000-7000-8000-000000000014", "01950001-0000-7000-8000-000000000010", "notification", "2027-02-17", "day", "official", "upsc", "https://upsc.gov.in/", "UPSC CAPF (AC) 2027 official notification release.", false, "2026-12-01T06:00:00Z"),
            NoticeDateEntity("01950002-0000-7000-8000-000000000015", "01950001-0000-7000-8000-000000000010", "application_end", "2027-03-09", "day", "official", "upsc", "https://upsc.gov.in/", "UPSC CAPF (AC) 2027 last date to apply.", false, "2026-12-01T06:00:00Z"),
            NoticeDateEntity("01950002-0000-7000-8000-000000000016", "01950001-0000-7000-8000-000000000010", "exam", "2027-07-04", "day", "official", "upsc", "https://upsc.gov.in/", "UPSC CAPF (AC) 2027 written examination.", false, "2026-12-01T06:00:00Z"),
            NoticeDateEntity("01950002-0000-7000-8000-000000000018", "01950001-0000-7000-8000-000000000011", "notification", "2027-05-12", "day", "official", "upsc", "https://upsc.gov.in/", "UPSC NDA & NA (II) 2027 official notification release.", false, "2026-12-13T06:00:00Z"),
            NoticeDateEntity("01950002-0000-7000-8000-000000000019", "01950001-0000-7000-8000-000000000011", "application_end", "2027-06-01", "day", "official", "upsc", "https://upsc.gov.in/", "UPSC NDA & NA (II) 2027 last date to apply online.", false, "2026-12-13T06:00:00Z"),
            NoticeDateEntity("01950002-0000-7000-8000-000000000020", "01950001-0000-7000-8000-000000000011", "exam", "2027-09-19", "day", "official", "upsc", "https://upsc.gov.in/", "UPSC NDA & NA (II) 2027 written examination.", false, "2026-12-13T06:00:00Z"),
            NoticeDateEntity("01950002-0000-7000-8000-000000000021", "01950001-0000-7000-8000-000000000012", "notification", "2027-05-12", "day", "official", "upsc", "https://upsc.gov.in/", "UPSC CDS (II) 2027 official notification release.", false, "2026-12-13T06:00:00Z"),
            NoticeDateEntity("01950002-0000-7000-8000-000000000022", "01950001-0000-7000-8000-000000000012", "application_end", "2027-06-01", "day", "official", "upsc", "https://upsc.gov.in/", "UPSC CDS (II) 2027 last date to apply online.", false, "2026-12-13T06:00:00Z"),
            NoticeDateEntity("01950002-0000-7000-8000-000000000023", "01950001-0000-7000-8000-000000000012", "exam", "2027-09-19", "day", "official", "upsc", "https://upsc.gov.in/", "UPSC CDS (II) 2027 written examination.", false, "2026-12-13T06:00:00Z"),
            NoticeDateEntity("01950002-0000-7000-8000-000000000027", "01950001-0000-7000-8000-000000000013", "application_end", "2026-12-24", "day", "official", "rbi", "https://www.rbi.org.in/", "RBI Grade 'A' (DR) General online application & fee closes (6:00 PM IST).", false, "2026-12-13T06:00:00Z"),
            NoticeDateEntity("01950002-0000-7000-8000-000000000028", "01950001-0000-7000-8000-000000000013", "exam", "2027-01-18", "day", "official", "rbi", "https://www.rbi.org.in/", "RBI Grade 'A' (DR) General Online Exam (Paper I & II).", false, "2026-12-13T06:00:00Z"),
            NoticeDateEntity("01950002-0000-7000-8000-000000000029", "01950001-0000-7000-8000-000000000014", "application_end", "2026-12-20", "day", "official", "sbi", "https://sbi.bank.in/web/careers", "SBI Rajbhasha Adhikari (CRPD/SCO/2026-27/32) last date to apply.", false, "2026-12-13T06:00:00Z"),
            NoticeDateEntity("01950002-0000-7000-8000-000000000030", "01950001-0000-7000-8000-000000000015", "application_end", "2026-12-31", "day", "official", "sbi", "https://sbi.bank.in/web/careers", "SBI CDBA & CAPF Advisor (CRPD/SCO/2026-27/33) last date to apply.", false, "2026-12-13T06:00:00Z")
        )
        dao.upsertNoticeDates(verifiedDates)

        val noticeSources = verifiedNotices.map {
            NoticeSourceEntity(it.id, it.sourceId, it.officialUrl ?: it.canonicalUrl, "${it.publishedAt}T06:00:00Z")
        }
        dao.insertNoticeSources(noticeSources)
    }

    private fun verifiedNotice(
        id: String,
        familyId: String,
        slug: String,
        title: String,
        kind: String,
        officialUrl: String,
        summary: String,
        publishedAt: String,
        sourceId: String,
        cycleLabel: String,
        papers: String?,
        sector: String,
        vacancies: String?,
        qualification: String?,
        advtNo: String?,
        location: String?
    ): NoticeEntity {
        val seenTs = "${publishedAt}T06:00:00Z"
        return NoticeEntity(
            id = id,
            familyId = familyId,
            slug = slug,
            title = title,
            kind = kind,
            status = "verified",
            officialUrl = officialUrl,
            summary = summary,
            publishedAt = publishedAt,
            firstSeenAt = seenTs,
            lastVerifiedAt = seenTs,
            verifiedBy = "official:calendar",
            sourceId = sourceId,
            contentHash = ExamNormalizer.contentHash("$title|$summary"),
            canonicalUrl = officialUrl,
            cycleLabel = cycleLabel,
            papers = papers,
            isSample = false,
            dateConflict = false,
            sector = sector,
            stateCode = null,
            vacancies = vacancies,
            qualification = qualification,
            advtNo = advtNo,
            location = location
        )
    }
}
