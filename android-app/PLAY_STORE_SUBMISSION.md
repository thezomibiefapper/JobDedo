# Google Play Console Submission Guide — JobDedo (`in.jobdedo.app`)

All code, Firebase setup, release signing, Privacy Policy, and Data Safety alignment are complete. Paste the values below directly into **Google Play Console**. (Store icon artwork is left untouched for the frontend owner to supply.)

---

## 1. Upload Artifact & App Identity
- **Package Name (`applicationId`):** `in.jobdedo.app`
- **App Name:** `JobDedo`
- **Signed Release Bundle:** `android-app/app/build/outputs/bundle/release/app-release.aab`
- **Play Store App Icon (512×512 PNG):** *(use `website/public/static/img/icon-512.png` or frontend team's approved 512×512 export)*
- **Category:** Education (or News & Magazines)
- **Contact Email:** `prabhatsingh1020@gmail.com`
- **Privacy Policy URL:** `https://jobdedo.pages.dev/#/privacy`
- **Account Deletion URL:** `https://jobdedo.pages.dev/#/delete-account`
- **After upload:** Copy the **Play App Signing SHA-1 & SHA-256** from Play Console → *App integrity* and add them to Firebase Console → Project `jobdedo-b11d7` → *Project Settings → Your apps → `in.jobdedo.app`*.

---

## 2. Store Listing Copy

### Short Description (78 chars, max 80)
```
Independent Indian exam & job deadline alerts from official portals. No ads.
```

### Full Description (paste as-is; includes required non-government disclaimer + official sources)
```
JobDedo is an independent student utility that tracks Indian government exam calendars, recruitment notifications, and application deadlines in one calm, ad-free notice board.

KEY FEATURES
• Fast 5-minute updates: fetches a dedicated 5-minute edge feed (with ETag caching to save battery and data) and automatically falls back to direct on-device checks of official portals and feeds (every 5 minutes while open; every 15 minutes in background via Android WorkManager, subject to device battery/Doze policies).
• Official source links: every deadline links straight to the conducting body's website so you can always verify dates directly.
• Eligibility Checker: instant age-limit, category relaxation, and qualification screening across major central and state exams.
• Syllabus Overlap Radar: spot exams sharing common prep subjects so one study plan unlocks multiple doors.
• Quiet Reminders & Calendar Export: set OMR-style deadline reminders around 09:00 IST, export .ics calendar events, and save offline backup copies.
• Works without sign-in: no phone number, no OTP, no Aadhaar, no ads, no tracking pixels. Optional Google Sign-In syncs saved exam watches across devices, with in-app permanent account & cloud data deletion.

IMPORTANT DISCLAIMER — NOT A GOVERNMENT APP
JobDedo is an independent educational utility and is NOT affiliated with, endorsed by, authorized by, or connected to the Government of India, any State Government, or any government agency or examination body. All information is provided for convenience only. Always verify dates, eligibility criteria, fees, and instructions directly on the official conducting body website linked from each notice.

OFFICIAL SOURCES REFERENCED
• Union Public Service Commission (UPSC): https://upsc.gov.in/
• Staff Selection Commission (SSC): https://ssc.gov.in/
• National Testing Agency (NTA): https://exams.nta.ac.in/
• UGC NET (NTA): https://ugcnet.nta.ac.in/
• CSIR UGC NET (NTA): https://csirnet.nta.ac.in/
• CUET UG (NTA): https://cuet.nta.nic.in/
• NEET UG (NTA): https://neet.nta.nic.in/
• CTET (CBSE): https://ctet.nic.in/
• NBEMS: https://nbe.edu.in/
• AIIMS Examinations: https://aiimsexams.ac.in/
• GATE 2027 (IIT Madras): https://gate2027.iitm.ac.in/
• Railway Recruitment Boards (RRB): https://rrbapply.gov.in/
• IBPS: https://www.ibps.in/
• SBI Careers: https://sbi.bank.in/web/careers
• Reserve Bank of India (RBI): https://www.rbi.org.in/
• LIC of India: https://licindia.in/en/web/guest/careers
• SEBI: https://www.sebi.gov.in/sebiweb/other/careerdetail.jsp
• ISRO: https://www.isro.gov.in/
• DRDO: https://drdo.gov.in/
• Indian Army: https://joinindianarmy.nic.in/
• Indian Navy: https://www.joinindiannavy.gov.in/
• Indian Air Force: https://indianairforce.nic.in/
• Indian Coast Guard: https://joinindiancoastguard.cdac.in/
• KVS: https://kvs.gov.in/en/recruitment/
• ESIC: https://www.esic.gov.in/recruitments
• DSSSB: https://dsssb.delhi.gov.in/
• Supreme Court of India: https://www.sci.gov.in/recruitments/
• Apprenticeship India: https://www.apprenticeshipindia.gov.in/
• BHEL: https://careers.bhel.in/
• HAL: https://hal-india.co.in/Career
• ONGC: https://ongcindia.com/
• POWERGRID: https://www.powergrid.in/job-opportunities
• State PSCs: UPPSC (https://uppsc.up.nic.in/), MPSC (https://mpsc.gov.in/), OPSC (https://www.opsc.gov.in/), TNPSC (https://www.tnpsc.gov.in/), UKPSC (https://psc.uk.gov.in/), APPSC (https://psc.ap.gov.in/), APSC (https://apsc.nic.in/), CGPSC (https://psc.cg.gov.in/), GPSC (https://gpsc.gujarat.gov.in/), HPSC (https://hpsc.gov.in/), JPSC (https://www.jpsc.gov.in/), Kerala PSC (https://www.keralapsc.gov.in/), MPPSC (https://mppsc.mp.gov.in/), RPSC (https://rpsc.rajasthan.gov.in/)
```

---

## 3. Data Safety Form Answers (Play Console → *App content → Data safety*)

| Question | Answer |
|---|---|
| Does your app collect or share any required user data types? | **Yes** (collected **optionally** only when user chooses Google Sign-In) |
| Is all user data encrypted in transit? | **Yes** (HTTPS/TLS enforced; `usesCleartextTraffic="false"`) |
| Do you provide a way for users to request that their data be deleted? | **Yes** — in-app (**Account → Delete account & cloud data**) + dedicated web URL `https://jobdedo.pages.dev/#/delete-account` |
| Does your app contain ads? | **No** |
| Do you share user data with third parties for advertising/selling? | **No** |

**Data types to check as Collected (NOT Shared, Optional, App functionality):**
1. **Personal info → Name** — optional Google Sign-In display name (stored in Firebase Auth/Firestore + sign-in log Sheet).
2. **Personal info → Email address** — optional Google Sign-In email (stored in Firebase Auth/Firestore + sign-in log Sheet).
3. **Personal info → User IDs** — Firebase Auth UID / Google User ID for account & watch sync.
4. **App info and performance / App activity → Other actions (saved exam watches & profile preferences)** — synced to Firestore **only** when signed in (otherwise stays local on-device). *(Note: DOB, qualification, category, and home state are synced to Firestore when signed in; declare under Personal info → Other info if applicable, Optional, App functionality.)*

**Do NOT check:** Location, Financial info, Health, Contacts, Photos/Videos, Audio, Files/Docs, Calendar (export uses system Intent), SMS/Call logs, Browsing history, Advertising ID.

---

## 4. App Content Declarations
- **Government Apps Declaration:** Select **No** (JobDedo is not affiliated with any government entity) and keep the disclaimer + official source links in the listing above.
- **News Apps Declaration:** If asked, JobDedo is an exam-calendar & recruitment-notification student utility (not a general news publisher); every notice links to the official source URL.
- **Target Audience:** Ages 16+ / 18+ (competitive exam aspirants).
- **Content Rating:** Everyone / IARC general utility.
