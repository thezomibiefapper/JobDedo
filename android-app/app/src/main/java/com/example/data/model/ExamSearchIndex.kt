package com.example.data.model

/**
 * Smart keyword, acronym, and shortcut search index covering India's major competitive exams
 * and all 127 tracked exam families.
 *
 * Ensures short prefixes like "UP" instantly suggest UPSC, UPPSC, UPSSSC, UP Police;
 * "UG" immediately surfaces UGC NET, CSIR UGC NET, CUET UG, NEET UG; and full names
 * or role keywords ("ias", "jrf", "lekhpal", "bank po", "constable") resolve effortlessly.
 */
data class ExamQuickShortcut(
    val chipLabel: String,
    val familyId: String,
    val subtitle: String,
    val keywords: List<String>
)

data class SmartFamilyMatch(
    val family: FamilySummaryUi,
    val matchedShortcutTag: String?,
    val score: Int,
    val activeNoticeCount: Int,
    val nearestDaysLeft: Int?
)

object ExamSearchIndex {

    /**
     * Featured instant-tap chips shown inside the search bar before the user even starts typing.
     */
    val FEATURED_SHORTCUTS: List<ExamQuickShortcut> = listOf(
        ExamQuickShortcut("UPSC CSE", "upsc-cse", "IAS / IPS / IFS", listOf("up", "upsc", "ias", "ips", "ifs", "cse", "civil services")),
        ExamQuickShortcut("UGC NET", "ugc-net", "NTA JRF & Asst. Prof.", listOf("ug", "ugc", "ugc net", "net", "jrf", "nta net", "assistant professor")),
        ExamQuickShortcut("SSC CGL", "ssc-cgl", "Central Group B & C", listOf("ss", "ssc", "cgl", "ssc cgl", "income tax", "inspector")),
        ExamQuickShortcut("GATE", "gate", "IIT M.Tech & PSUs", listOf("ga", "gate", "gate xh", "gate cs", "mtech", "psu")),
        ExamQuickShortcut("UPPSC", "uppsc", "UP PCS & RO/ARO", listOf("up", "upp", "uppsc", "up pcs", "pcs", "ro aro", "uttar pradesh")),
        ExamQuickShortcut("IBPS PO", "ibps-po", "Public Sector Bank PO", listOf("ib", "ibps", "po", "bank po", "banking")),
        ExamQuickShortcut("SBI PO", "sbi-po", "State Bank PO", listOf("sb", "sbi", "sbi po", "state bank")),
        ExamQuickShortcut("RRB NTPC", "rrb-ntpc", "Indian Railways", listOf("rr", "rrb", "ntpc", "railway", "station master")),
        ExamQuickShortcut("UPSC NDA", "upsc-nda", "Army / Navy / Air Force", listOf("up", "upsc", "nd", "nda", "defence", "army", "officer")),
        ExamQuickShortcut("NEET UG", "neet-ug", "MBBS / BDS Medical", listOf("ne", "neet", "neet ug", "ug", "mbbs", "medical")),
        ExamQuickShortcut("JEE Main", "jee-main", "NIT / IIIT B.Tech", listOf("je", "jee", "jee main", "iit", "nit", "engineering")),
        ExamQuickShortcut("RBI Grade B", "rbi-grade-b", "Central Bank Officer", listOf("rb", "rbi", "rbi grade b", "grade b", "central bank")),
        ExamQuickShortcut("SSC CHSL", "ssc-chsl", "10+2 LDC / DEO", listOf("ss", "ssc", "ch", "chsl", "12th", "ldc", "deo")),
        ExamQuickShortcut("CTET", "ctet", "CBSE Teacher Eligibility", listOf("ct", "ctet", "tet", "teacher", "cbse")),
        ExamQuickShortcut("UP Police", "up-police", "UPPRPB Constable & SI", listOf("up", "up police", "upprpb", "constable", "daroga", "si")),
        ExamQuickShortcut("BPSC", "bpsc", "Bihar PCS & TRE", listOf("bp", "bpsc", "bihar", "tre", "bihar teacher")),
        ExamQuickShortcut("MPSC", "mpsc-mh", "Maharashtra Rajyaseva", listOf("mp", "mpsc", "maharashtra", "rajyaseva")),
        ExamQuickShortcut("TNPSC", "tnpsc", "Tamil Nadu Group I-IV", listOf("tn", "tnpsc", "tamil nadu", "group 4", "group 2")),
        ExamQuickShortcut("ISRO", "isro", "Scientist / Engineer", listOf("is", "isro", "icrb", "space", "scientist")),
        ExamQuickShortcut("DRDO", "drdo", "CEPTAM / RAC Defence", listOf("dr", "drdo", "ceptam", "rac", "defence tech")),
        ExamQuickShortcut("AFCAT", "afcat", "Indian Air Force", listOf("af", "afcat", "air force", "iaf", "flying")),
        ExamQuickShortcut("AIIMS NORCET", "aiims", "Nursing & Medical", listOf("ai", "aiims", "norcet", "nursing", "inicet"))
    )

    /**
     * Comprehensive alias dictionary keyed by ExamFamilyEntity.id so short prefixes ("UP", "UG", "SS",
     * "RB", "IB", "DR", "CS", "CU", "BP", "MP", "OP", "TN", "WB", "HP", "HR", "RJ", "JK", "DL")
     * and common colloquial terms ("ias", "daroga", "lekhpal", "patwari", "talati", "net", "jrf",
     * "bank clerk", "railway group d", "loco pilot", "judge") instantly surface the right exams.
     */
    private val FAMILY_ALIASES: Map<String, List<String>> = mapOf(
        // NTA & National Entrances
        "gate" to listOf("GATE", "GATE CS", "GATE XH", "GATE DA", "GATE EC", "GATE ME", "GATE EE", "GATE CE", "IIT", "M.Tech", "PSU GATE"),
        "ugc-net" to listOf("UGC", "UGC NET", "NET", "JRF", "NTA NET", "Assistant Professor", "PhD", "UGC-NET"),
        "csir-net" to listOf("CSIR", "CSIR NET", "CSIR UGC NET", "UGC", "NET", "JRF Science", "Lectureship"),
        "cuet-ug" to listOf("CUET", "CUET UG", "UG", "DU Entrance", "Central University", "NTA CUET"),
        "cuet-pg" to listOf("CUET", "CUET PG", "PG", "Postgraduate Entrance", "NTA CUET PG"),
        "neet-ug" to listOf("NEET", "NEET UG", "UG", "MBBS", "BDS", "Medical Entrance", "NTA NEET"),
        "neet-pg" to listOf("NEET", "NEET PG", "PG", "FMGE", "NBEMS", "MD", "MS", "Medical PG"),
        "jee-main" to listOf("JEE", "JEE Main", "IIT JEE", "NIT", "IIIT", "B.Tech Entrance", "NTA JEE"),

        // UPSC
        "upsc-cse" to listOf("UPSC", "UPSC CSE", "IAS", "IPS", "IFS", "IRS", "Civil Services", "Prelims", "Mains"),
        "upsc-cds" to listOf("UPSC", "UPSC CDS", "CDS", "IMA", "INA", "AFA", "OTA", "Combined Defence"),
        "upsc-nda" to listOf("UPSC", "UPSC NDA", "NDA", "NA", "National Defence Academy", "Khadakwasla"),
        "upsc-capf" to listOf("UPSC", "UPSC CAPF", "CAPF", "AC", "Assistant Commandant", "BSF", "CRPF", "CISF", "ITBP", "SSB"),
        "upsc-ese" to listOf("UPSC", "UPSC ESE", "ESE", "IES", "Indian Engineering Services"),

        // SSC
        "ssc-cgl" to listOf("SSC", "SSC CGL", "CGL", "ASO", "Income Tax Inspector", "MEA", "Central Excise"),
        "ssc-chsl" to listOf("SSC", "SSC CHSL", "CHSL", "10+2", "LDC", "JSA", "DEO"),
        "ssc-mts" to listOf("SSC", "SSC MTS", "MTS", "Havaldar", "10th Pass"),
        "ssc-gd" to listOf("SSC", "SSC GD", "GD Constable", "Assam Rifles", "CAPF Constable"),
        "ssc-cpo" to listOf("SSC", "SSC CPO", "CPO", "Delhi Police SI", "CAPF SI", "Sub Inspector"),
        "ssc-je" to listOf("SSC", "SSC JE", "JE", "Junior Engineer", "Civil", "Electrical", "Mechanical"),
        "ssc-steno" to listOf("SSC", "SSC Steno", "Stenographer", "Selection Post", "Phase"),

        // Central Misc
        "india-post-gds" to listOf("GDS", "India Post", "Dak Sevak", "Post Office", "BPM", "ABPM", "10th Merit"),
        "fci" to listOf("FCI", "Food Corporation", "AG 3", "FCI Manager"),
        "esic" to listOf("ESIC", "UDC", "IMO", "ESIC Nursing", "ESIC MTS"),
        "epfo" to listOf("EPFO", "UPSC EPFO", "APFC", "EO AO", "SSA", "Enforcement Officer"),
        "nielit-cdac" to listOf("NIELIT", "CDAC", "Scientist B", "NIC", "IT Govt"),
        "anganwadi" to listOf("Anganwadi", "WCD", "Supervisor", "ICDS"),
        "forest-dept" to listOf("Forest", "Forest Guard", "RFO", "Forester", "Vanrakshak", "IFS"),

        // Banking & Insurance
        "ibps-po" to listOf("IBPS", "IBPS PO", "Bank PO", "Probationary Officer", "MT"),
        "ibps-clerk" to listOf("IBPS", "IBPS Clerk", "CSA", "Bank Clerk"),
        "ibps-rrb" to listOf("IBPS", "IBPS RRB", "RRB PO", "RRB Clerk", "Gramin Bank", "Officer Scale"),
        "ibps-so" to listOf("IBPS", "IBPS SO", "Specialist Officer", "AFO", "IT Officer", "Law Officer"),
        "sbi-po" to listOf("SBI", "SBI PO", "State Bank PO"),
        "sbi-clerk" to listOf("SBI", "SBI Clerk", "JA", "Junior Associate"),
        "sbi-so" to listOf("SBI", "SBI SO", "SBI SCO", "SBI CBO", "Circle Based Officer"),
        "rbi-grade-b" to listOf("RBI", "RBI Grade B", "Grade B", "DEPR", "DSIM", "Reserve Bank"),
        "rbi-assistant" to listOf("RBI", "RBI Assistant", "Reserve Bank Clerk"),
        "nabard" to listOf("NABARD", "Grade A", "Grade B", "Agriculture Bank"),
        "sebi-rbi-reg" to listOf("SEBI", "SEBI Grade A", "EXIM", "SIDBI", "IFSCA", "Regulatory"),
        "lic-insurance" to listOf("LIC", "LIC AAO", "LIC ADO", "NIACL", "UIIC", "OICL", "GIC", "Insurance"),
        "bank-so-local" to listOf("BOB", "PNB", "Union Bank", "Canara Bank", "Bank Apprentice", "Cooperative Bank"),

        // Railways
        "rrb-ntpc" to listOf("RRB", "RRB NTPC", "NTPC", "Railway", "Station Master", "Goods Guard"),
        "rrb-group-d" to listOf("RRB", "Group D", "Railway Group D", "Level 1", "RRC"),
        "rrb-alp" to listOf("RRB", "ALP", "Assistant Loco Pilot", "Railway Driver"),
        "rrb-je" to listOf("RRB", "RRB JE", "Railway JE", "Technician", "DMS", "CMA"),
        "rpf" to listOf("RPF", "RPF SI", "RPF Constable", "Railway Police"),
        "metro-rail" to listOf("DMRC", "Metro", "UPMRC", "RITES", "IRCTC", "KRCL", "Railway Apprentice"),

        // PSUs
        "isro" to listOf("ISRO", "ICRB", "VSSC", "SAC", "LPSC", "Space Scientist"),
        "ongc" to listOf("ONGC", "Graduate Trainee", "Oil Gas PSU"),
        "iocl" to listOf("IOCL", "Indian Oil", "Refinery", "PSU"),
        "ntpc" to listOf("NTPC", "NTPC EET", "Power PSU"),
        "bhel" to listOf("BHEL", "Engineer Trainee", "Artisan"),
        "pgcil" to listOf("PGCIL", "POWERGRID", "Power Grid", "Field Engineer"),
        "bel" to listOf("BEL", "Bharat Electronics", "Trainee Engineer", "Project Engineer"),
        "hal" to listOf("HAL", "Hindustan Aeronautics", "Design Trainee"),
        "hpcl-bpcl" to listOf("HPCL", "BPCL", "GAIL", "Oil PSU"),
        "coal-india" to listOf("CIL", "Coal India", "NCL", "SECL", "MCL", "Mining Sirdar"),
        "sail-nmdc" to listOf("SAIL", "NMDC", "OCT", "ACT", "Steel PSU"),
        "nhpc-nlc" to listOf("NHPC", "SJVN", "NLC", "Hydro Power"),
        "barc-npcil" to listOf("BARC", "OCES", "DGFS", "NPCIL", "Nuclear", "Scientific Officer"),
        "psu-recruitments" to listOf("PSU", "BSNL", "EIL", "MDL", "HURL", "RCF", "Maharatna", "Navratna"),

        // Defence & Paramilitary
        "drdo" to listOf("DRDO", "CEPTAM", "RAC", "STA B", "Scientist B"),
        "afcat" to listOf("AFCAT", "IAF", "Air Force", "Flying Branch"),
        "agniveer-army" to listOf("Army", "Agniveer", "Indian Army", "TES", "Rally", "JAG"),
        "agniveer-navy" to listOf("Navy", "Indian Navy", "SSR", "MR", "Agniveer Navy"),
        "agniveer-airforce" to listOf("Air Force", "Agniveervayu", "IAF X Y"),
        "coast-guard" to listOf("ICG", "Coast Guard", "Navik", "Yantrik", "CGCAT"),
        "capf-paramilitary" to listOf("CRPF", "BSF", "CISF", "ITBP", "SSB", "HCM", "ASI Steno", "Paramilitary"),

        // Teaching, Medical, Law
        "ctet" to listOf("CTET", "CBSE TET", "Central Teacher", "PRT", "TGT"),
        "kvs-nvs-emrs" to listOf("KVS", "NVS", "EMRS", "Kendriya Vidyalaya", "Navodaya", "PGT", "TGT", "PRT"),
        "iit-nit-faculty" to listOf("IIT", "NIT", "IIIT", "Central University", "Faculty", "Assistant Professor", "JRF"),
        "state-tet" to listOf("TET", "UPTET", "REET", "HTET", "MPTET", "BTET", "STET", "SUPER TET"),
        "aiims" to listOf("AIIMS", "NORCET", "INI-CET", "INICET", "CRE", "Nursing Officer"),
        "nhm-esic-jipmer" to listOf("JIPMER", "ICMR", "NHM", "CHO", "Staff Nurse", "ANM", "DHS"),
        "high-court-jobs" to listOf("High Court", "Supreme Court", "SCI", "PCS J", "Judiciary", "Civil Judge", "JJA", "Law Clerk"),

        // State PSCs & State Police (including UP, Bihar, MH, RJ, MP, TN, WB, KA, KL, GJ, HR, PB, OD, etc.)
        "uppsc" to listOf("UP", "UPPSC", "UP PCS", "PCS", "RO ARO", "BEO", "Uttar Pradesh PSC"),
        "upsssc" to listOf("UP", "UPSSSC", "UP PET", "PET", "Lekhpal", "VDO", "Junior Assistant", "Uttar Pradesh"),
        "up-police" to listOf("UP", "UP Police", "UPPRPB", "UPP", "UP SI", "Daroga", "Constable"),
        "ukpsc" to listOf("UK", "UKPSC", "UKSSSC", "Uttarakhand", "Uttarakhand PCS"),
        "bpsc" to listOf("BPSC", "Bihar", "Bihar PCS", "BPSC TRE", "Bihar Teacher"),
        "bssc" to listOf("BSSC", "CSBC", "Bihar SSC", "Bihar Police", "Bihar Daroga", "BPSSC"),
        "mpsc-mh" to listOf("MPSC", "Maharashtra", "Rajyaseva", "Combine", "MahaBharti", "Talathi", "MH Police"),
        "mppsc" to listOf("MPPSC", "MP PCS", "Madhya Pradesh"),
        "mpesb" to listOf("MPESB", "Vyapam", "MP Police", "MP Patwari", "MP TET"),
        "rpsc" to listOf("RPSC", "RAS", "Rajasthan PCS", "1st Grade", "2nd Grade"),
        "rssb" to listOf("RSSB", "RSMSSB", "Rajasthan CET", "Patwari", "VDO", "REET", "LDC"),
        "tnpsc" to listOf("TNPSC", "Tamil Nadu", "Group 1", "Group 2", "Group 4", "VAO"),
        "tnusrb" to listOf("TNUSRB", "TN Police", "TN TRB", "TN MRB"),
        "tgpsc" to listOf("TGPSC", "TSPSC", "Telangana", "TSLPRB", "TG DSC"),
        "appsc" to listOf("APPSC", "Andhra Pradesh", "AP DSC", "AP Police", "Group 1", "Group 2"),
        "wbpsc" to listOf("WBPSC", "WBCS", "West Bengal", "Food SI", "Clerkship"),
        "wbprb" to listOf("WBPRB", "WB Police", "WBP", "WBSSC", "Kolkata Police"),
        "kpsc-ka" to listOf("KPSC", "KAS", "Karnataka", "KEA", "KSP Police", "FDA", "SDA", "PDO"),
        "keralapsc" to listOf("Kerala PSC", "KAS", "Kerala LDC", "KPSC Kerala"),
        "gpsc" to listOf("GPSC", "Gujarat", "DySO", "Class 1 2"),
        "gsssb" to listOf("GSSSB", "GPSSB", "Gujarat Police", "LRD", "Talati", "CCE Gujarat"),
        "hpsc" to listOf("HPSC", "HCS", "Haryana", "Haryana Civil Services"),
        "hssc" to listOf("HSSC", "Haryana CET", "Haryana Police", "HKRNL"),
        "hppsc" to listOf("HPPSC", "HAS", "HPRCA", "Himachal", "JOA IT"),
        "jpsc" to listOf("JPSC", "JSSC", "Jharkhand", "JSSC CGL"),
        "opsc" to listOf("OPSC", "OAS", "Odisha", "Odisha Civil Services", "ASO"),
        "ossc-osssc" to listOf("OSSC", "OSSSC", "Odisha CGL", "RI", "ARI", "Amin"),
        "ppsc" to listOf("PPSC", "Punjab PCS", "Naib Tehsildar"),
        "psssb" to listOf("PSSSB", "Punjab Police", "Punjab Patwari", "Punjab Clerk"),
        "cgpsc" to listOf("CGPSC", "CG Vyapam", "Chhattisgarh"),
        "apsc-assam" to listOf("APSC", "Assam", "ADRE", "SLPRB", "Assam Police"),
        "dsssb" to listOf("DSSSB", "Delhi", "Delhi Police", "Delhi Teacher", "PRT", "TGT"),
        "jkssb" to listOf("JKPSC", "JKSSB", "JKAS", "Jammu Kashmir", "JK Police"),

        // Private / Campus
        "tcs-nqt" to listOf("TCS", "TCS NQT", "NQT", "Ninja", "Digital", "Prime", "NextStep"),
        "infosys-careers" to listOf("Infosys", "InfyTQ", "HackWithInfy", "SP", "DSE"),
        "apprentice-india" to listOf("NAPS", "NATS", "Apprentice", "Apprenticeship"),
        "private-tech-corp" to listOf("Wipro", "Accenture", "Cognizant", "Capgemini", "Off Campus", "Fresher"),
        "private-banks" to listOf("HDFC", "ICICI", "Axis Bank", "Federal Bank", "Private Bank")
    )

    fun aliasesFor(familyId: String): List<String> = FAMILY_ALIASES[familyId].orEmpty()

    /**
     * Returns instant autocomplete suggestion pills for what the user is currently typing
     * (e.g., typing "up" returns ["UPSC CSE", "UPPSC", "UPSSSC", "UP Police", "UPSC NDA", "UPSC CDS"];
     * typing "ug" returns ["UGC NET", "CSIR UGC NET", "CUET (UG)", "NEET (UG)"]).
     */
    fun suggestQuickPills(
        query: String,
        families: List<FamilySummaryUi>,
        limit: Int = 8
    ): List<Pair<String, FamilySummaryUi>> {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return emptyList()

        val scored = families.mapNotNull { fam ->
            val aliases = FAMILY_ALIASES[fam.id].orEmpty()
            val bestAlias = aliases.firstOrNull { it.lowercase().startsWith(q) }
                ?: aliases.firstOrNull { alias ->
                    alias.lowercase().split(" ", "-", "/").any { it.startsWith(q) }
                }

            val nameLower = fam.name.lowercase()
            val orgLower = fam.orgAbbr.lowercase()
            val idLower = fam.id.lowercase()

            val score = when {
                aliases.any { it.equals(q, ignoreCase = true) } -> 120
                orgLower == q || idLower == q -> 115
                bestAlias != null && bestAlias.lowercase().startsWith(q) -> 105
                nameLower.startsWith(q) -> 95
                orgLower.startsWith(q) || idLower.startsWith(q) -> 90
                bestAlias != null -> 85
                nameLower.split(" ", "(", ")", "/", "-").any { it.startsWith(q) } -> 75
                else -> 0
            }
            if (score == 0) return@mapNotNull null

            val pillLabel = when {
                bestAlias != null && bestAlias.length <= 16 -> bestAlias
                fam.name.length <= 18 -> fam.name
                else -> fam.name.substringBefore("(").trim().take(18)
            }
            Triple(pillLabel, fam, score)
        }
            .sortedWith(compareByDescending<Triple<String, FamilySummaryUi, Int>> { it.third }.thenBy { it.first.length })
            .distinctBy { it.second.id }
            .take(limit)

        return scored.map { it.first to it.second }
    }

    /**
     * Ranks all tracked exam families against the user's query (supports short prefixes, full names,
     * colloquial aliases, sector names, state names, and qualification tags) and attaches live notice status.
     */
    fun rankFamilies(
        query: String,
        families: List<FamilySummaryUi>,
        notices: List<NoticeListItemUi>,
        deadlines: List<DeadlineRowUi>,
        limit: Int = 25
    ): List<SmartFamilyMatch> {
        val q = query.trim().lowercase()
        val noticesByFamily = notices.groupBy { it.familyId }
        val nearestDaysByFamily = deadlines
            .filter { it.daysLeft >= 0 }
            .groupBy { it.familyId }
            .mapValues { (_, list) -> list.minOfOrNull { it.daysLeft } }

        if (q.isEmpty()) {
            // Prioritize exams that have active live notices first, then India's top flagship exams
            val flagshipIds = FEATURED_SHORTCUTS.map { it.familyId }
            return families
                .sortedWith(
                    compareByDescending<FamilySummaryUi> { (noticesByFamily[it.id]?.size ?: 0) > 0 }
                        .thenBy { flagshipIds.indexOf(it.id).let { idx -> if (idx == -1) 999 else idx } }
                        .thenBy { it.name }
                )
                .take(12)
                .map { fam ->
                    SmartFamilyMatch(
                        family = fam,
                        matchedShortcutTag = FAMILY_ALIASES[fam.id]?.firstOrNull(),
                        score = 100,
                        activeNoticeCount = noticesByFamily[fam.id]?.size ?: 0,
                        nearestDaysLeft = nearestDaysByFamily[fam.id]
                    )
                }
        }

        val tokens = q.split(Regex("\\s+")).filter { it.isNotBlank() }

        return families.mapNotNull { fam ->
            val aliases = FAMILY_ALIASES[fam.id].orEmpty()
            val secLabel = SectorTaxonomy.sectorLabel(fam.sector).lowercase()
            val stName = SectorTaxonomy.stateName(fam.stateCode)?.lowercase().orEmpty()
            val nameLower = fam.name.lowercase()
            val orgLower = fam.orgAbbr.lowercase()
            val idLower = fam.id.lowercase()
            val qualLower = fam.qualificationLevel?.lowercase().orEmpty()

            val searchableBlob = buildString {
                append(nameLower).append(' ')
                append(idLower).append(' ')
                append(orgLower).append(' ')
                append(secLabel).append(' ')
                append(fam.sector.lowercase()).append(' ')
                append(fam.stateCode?.lowercase().orEmpty()).append(' ')
                append(stName).append(' ')
                append(qualLower).append(' ')
                aliases.forEach { append(it.lowercase()).append(' ') }
            }

            // Every word in multi-word query must match somewhere in the family's searchable fields
            val allTokensMatch = tokens.all { token -> searchableBlob.contains(token) }
            if (!allTokensMatch) return@mapNotNull null

            val exactAlias = aliases.firstOrNull { it.equals(q, ignoreCase = true) }
            val prefixAlias = aliases.firstOrNull { it.lowercase().startsWith(q) }
            val tokenPrefixAlias = aliases.firstOrNull { alias ->
                alias.lowercase().split(" ", "-", "/").any { it.startsWith(q) }
            }

            var score = when {
                exactAlias != null || idLower == q || orgLower == q -> 130
                prefixAlias != null -> 115
                nameLower.startsWith(q) -> 105
                orgLower.startsWith(q) || idLower.startsWith(q) -> 100
                tokenPrefixAlias != null -> 95
                nameLower.split(" ", "(", ")", "/", "-").any { it.startsWith(q) } -> 85
                nameLower.contains(q) -> 75
                aliases.any { it.lowercase().contains(q) } -> 70
                stName.startsWith(q) || fam.stateCode?.equals(q, ignoreCase = true) == true -> 65
                else -> 55
            }

            val activeCount = noticesByFamily[fam.id]?.size ?: 0
            // Slight boost when live notification exists, without burying an exact prefix match
            if (activeCount > 0) score += 6

            SmartFamilyMatch(
                family = fam,
                matchedShortcutTag = exactAlias ?: prefixAlias ?: tokenPrefixAlias ?: aliases.firstOrNull(),
                score = score,
                activeNoticeCount = activeCount,
                nearestDaysLeft = nearestDaysByFamily[fam.id]
            )
        }
            .sortedWith(
                compareByDescending<SmartFamilyMatch> { it.score }
                    .thenByDescending { it.activeNoticeCount }
                    .thenBy { it.family.name }
            )
            .take(limit)
    }
}
