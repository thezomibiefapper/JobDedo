package com.example.data.model

object PyqDirectory {
    fun officialPyqUrl(familyId: String, sector: String? = null, fallbackUrl: String? = null): String {
        val id = familyId.lowercase()
        return when {
            id.contains("upsc") || id.contains("cse") || id.contains("cds") ||
                id.contains("nda") || id.contains("capf") || id.contains("ese") ->
                "https://upsc.gov.in/examinations/previous-question-papers"
            id.contains("neet") || id.contains("jee") || id.contains("cuet") ||
                id.contains("ugc") || id.contains("net") ->
                "https://www.nta.ac.in/Downloads"
            id.contains("gate") -> "https://gate.iitk.ac.in/gate_archives.html"
            id.contains("ssc") -> "https://ssc.gov.in"
            id.contains("tnpsc") -> "https://www.tnpsc.gov.in"
            id.contains("icai") || id == "ca" -> "https://www.icai.org/post/question-papers"
            id.contains("cbse") -> "https://cbseacademic.nic.in"
            !fallbackUrl.isNullOrBlank() -> fallbackUrl
            sector == "engineering" || sector == "psu" -> "https://gate.iitk.ac.in/gate_archives.html"
            sector == "medical" || sector == "teaching" -> "https://www.nta.ac.in/Downloads"
            else -> "https://upsc.gov.in/examinations/previous-question-papers"
        }
    }
}
