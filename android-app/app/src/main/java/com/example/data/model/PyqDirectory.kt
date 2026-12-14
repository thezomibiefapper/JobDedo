package com.example.data.model

data class PyqArchiveItem(
    val id: String,
    val title: String,
    val category: String,
    val isOfficial: Boolean,
    val coverage: String,
    val url: String,
    val caveat: String? = null
)

object PyqDirectory {
    const val LEGAL_NOTICE =
        "JobDedo does not host, mirror, or redistribute copyrighted question papers. " +
            "Official PDFs belong to UPSC, NTA, SSC, CBSE, IITs, ICAI, and state commissions. " +
            "Community repositories are linked strictly for personal, non-commercial study."

    val archives: List<PyqArchiveItem> = listOf(
        PyqArchiveItem(
            id = "upsc-official",
            title = "UPSC Official Question Papers",
            category = "Govt & PSC",
            isOfficial = true,
            coverage = "CSE (IAS), CDS, NDA, CAPF (AC), ESE, CMS & IFS",
            url = "https://upsc.gov.in/examinations/previous-question-papers"
        ),
        PyqArchiveItem(
            id = "nta-official",
            title = "NTA Official Downloads (JEE, NEET, CUET, UGC NET)",
            category = "STEM & Medical",
            isOfficial = true,
            coverage = "Official question papers & answer keys from NTA",
            url = "https://www.nta.ac.in/Downloads"
        ),
        PyqArchiveItem(
            id = "gate-official",
            title = "GATE Official Archives",
            category = "STEM & Medical",
            isOfficial = true,
            coverage = "All GATE branches with official keys",
            url = "https://gate.iitk.ac.in/gate_archives.html"
        ),
        PyqArchiveItem(
            id = "ssc-official",
            title = "SSC Official Portal",
            category = "Govt & PSC",
            isOfficial = true,
            coverage = "CGL, CHSL, CPO, MTS, GD, JE notices & answer keys",
            url = "https://ssc.gov.in"
        ),
        PyqArchiveItem(
            id = "cbse-official",
            title = "CBSE Academic Official Papers & Marking Schemes",
            category = "School",
            isOfficial = true,
            coverage = "Class 10 & 12 board papers + official marking schemes",
            url = "https://cbseacademic.nic.in"
        ),
        PyqArchiveItem(
            id = "icai-official",
            title = "ICAI CA Question Papers",
            category = "Govt & PSC",
            isOfficial = true,
            coverage = "CA Foundation, Intermediate & Final official papers",
            url = "https://www.icai.org/post/question-papers"
        ),
        PyqArchiveItem(
            id = "tnpsc-official",
            title = "TNPSC Official Portal",
            category = "Govt & PSC",
            isOfficial = true,
            coverage = "Tamil Nadu PSC Group 1, 2, 4 & VAO papers",
            url = "https://www.tnpsc.gov.in"
        ),
        PyqArchiveItem(
            id = "awesome-indian-exams",
            title = "lakhidas168-ship-it/awesome-indian-exams",
            category = "Indexes & Tools",
            isOfficial = false,
            coverage = "Curated index of official PYQ archives (UPSC, SSC, GATE, NTA, MPSC, TNPSC, UPPSC)",
            url = "https://github.com/lakhidas168-ship-it/awesome-indian-exams"
        ),
        PyqArchiveItem(
            id = "futureself-pyqs",
            title = "Bhavishaya789/futureself-pyqs",
            category = "Indexes & Tools",
            isOfficial = false,
            coverage = "50+ exams (2000-2026) official-site downloader (JEE, NEET, UPSC, SSC, CBSE, CA, Banking)",
            url = "https://github.com/Bhavishaya789/futureself-pyqs",
            caveat = "Personal non-commercial study only."
        ),
        PyqArchiveItem(
            id = "pyqverse",
            title = "akarshdpandey-lgtm/PYQVerse",
            category = "Govt & PSC",
            isOfficial = false,
            coverage = "14,185 questions across 65 Indian exams (1988-2026)",
            url = "https://github.com/akarshdpandey-lgtm/PYQVerse",
            caveat = "Banking/police/defence items are memory-based reconstructions."
        ),
        PyqArchiveItem(
            id = "previousyearquestions-app",
            title = "previousyearquestions.app",
            category = "Indexes & Tools",
            isOfficial = false,
            coverage = "400+ exams, 2,400+ official PDF links with no login",
            url = "https://previousyearquestions.app/"
        ),
        PyqArchiveItem(
            id = "pyqsathi",
            title = "pyqsathi.com",
            category = "Indexes & Tools",
            isOfficial = false,
            coverage = "541 verified papers across major Indian exams",
            url = "https://pyqsathi.com/"
        ),
        PyqArchiveItem(
            id = "parikshafal",
            title = "parikshafal.com",
            category = "Govt & PSC",
            isOfficial = false,
            coverage = "4,341 state-board and state-exam papers across 29 states",
            url = "https://www.parikshafal.com/"
        )
    )
}
