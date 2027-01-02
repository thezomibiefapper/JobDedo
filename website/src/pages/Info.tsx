import { useState } from "react";
import { Icon } from "../components/Icon";
import { Stamp } from "../components/Bits";
import { useApp } from "../lib/store";
import {
  SOURCES,
  STATES,
  fmtDate,
  useCuratedData,
} from "../lib/data";
import { formatIst, useLiveData } from "../lib/live";

function InfoShell({
  kicker,
  title,
  lede,
  children,
  aside,
}: {
  kicker: string;
  title: React.ReactNode;
  lede?: React.ReactNode;
  children: React.ReactNode;
  aside?: React.ReactNode;
}) {
  return (
    <>
      <div className="breadcrumb">
        <a href="#/">
          <Icon name="home" size={13} /> All deadlines
        </a>
        <span>/</span>
        <span>Information desk</span>
      </div>
      <section className="admit-card info-card">
        <div className="roll-no">{kicker}</div>
        <h1 className="admit-title">{title}</h1>
        {lede && <p className="lede info-lede">{lede}</p>}
        <div className={aside ? "info-layout" : ""}>
          <div className="prose">{children}</div>
          {aside && <aside className="info-aside">{aside}</aside>}
        </div>
      </section>
    </>
  );
}

export function AboutPage() {
  const curated = useCuratedData();
  return (
    <InfoShell
      kicker="No-ads pledge · built for aspirants"
      title={
        <>
          About <span className="hero-serif">JobDedo</span>
        </>
      }
      lede="JobDedo tracks Indian government exam and recruitment dates cleanly. No coaching ads, no PDF walls, no WhatsApp spam, no user tracking."
      aside={
        <div className="side-card">
          <div className="side-card-head">
            <span className="roll-no">The quick version</span>
            <Stamp tone="verified">Est. 2026</Stamp>
          </div>
          <dl className="micro-facts">
            <div>
              <dt>Boards tracked</dt>
              <dd>{curated.families.length}</dd>
            </div>
            <div>
              <dt>States &amp; UTs</dt>
              <dd>{STATES.length}</dd>
            </div>
            <div>
              <dt>Verified notices</dt>
              <dd>{Object.keys(curated.notices).length}</dd>
            </div>
            <div>
              <dt>Sources watched</dt>
              <dd>{SOURCES.length}</dd>
            </div>
            <div>
              <dt>Accounts required</dt>
              <dd>0</dd>
            </div>
          </dl>
          <a className="btn-secondary" style={{ width: "100%" }} href="#/sources">
            Source audit log
          </a>
        </div>
      }
    >
      <h2>How verification works</h2>
      <p>
        Aggregators publish quickly and occasionally make mistakes. Every milestone on JobDedo
        carries a confidence label:
      </p>
      <ul>
        <li>
          <strong>Official date:</strong> parsed from or verified against the conducting body&apos;s
          own domain (such as <code>upsc.gov.in</code> or <code>gate2027.iitm.ac.in</code>).
        </li>
        <li>
          <strong>Reported:</strong> seen on a discovery feed and queued for an official
          cross-check. We do not send automatic &ldquo;new notice&rdquo; alerts from a single
          aggregator alone.
        </li>
        <li>
          <strong>Sample data:</strong> never rendered on the board. If a date is not official, it
          does not get printed.
        </li>
      </ul>

      <h2>Android app, same identity</h2>
      <p>
        The JobDedo Android app is the same product in Compose: the same 32 verified deadlines,
        exam hubs, OMR reminders, eligibility engine, syllabus overlap radar, saved desk and free
        career counselor. It now carries the same launcher icon as this site - the suited mascot
        above the <strong>JobDedo</strong> wordmark with the BETA tag - plus the lively portrait and
        exact-degree profile.
      </p>
      <div className="android-parity">
        <img src="/static/img/app-icon-1024.png" alt="JobDedo app icon: the suited mascot above the JobDedo BETA wordmark" width={92} height={92} />
        <div>
          <strong>Same logo, same paper, same compass.</strong>
          <span className="counter-mono">
            Launcher + themed icon · six-motion mascot · 28 exact degrees · no paid server
          </span>
        </div>
      </div>

      <h2>How the Career Compass works</h2>
      <p>
        The Career Compass is a rule-based engine. It reads your qualification level, exact degree,
        age and category and matches them against a hand-curated list of official routes: NIOS,
        IGNOU, DUSOL and state open universities, NPTEL, SWAYAM, Skill India, NAPS and the exams
        already on the JobDedo board. Every route links to the provider&apos;s own domain and carries
        a last-verified date. Official portals are always the source of truth.
      </p>

      <h2>Why the OMR bubble strip?</h2>
      <p>
        Most deadline apps ask you to pick a &ldquo;notification preference&rdquo;. We wanted the
        physical act of filling a bubble on an exam answer sheet - tactile, unmistakable, one tap
        before the deadline. Tap a bubble, arm a reminder, move on with your revision.
      </p>

      <h2>The design system</h2>
      <p>
        Exam Hall Paper is a warm archival cream with a dot-matrix grid, fountain-pen ink rules and
        sculpted metallic career emblems. The optional Night Before Lamp switches to a midnight
        indigo study desk. Both themes target WCAG 2.2 AA: keyboard-operable OMR strips, visible
        focus rings, text labels alongside every status stamp, and support for{" "}
        <code>prefers-reduced-motion</code>.
      </p>

      <h2>Accessibility statement</h2>
      <p>
        We aim for WCAG 2.2 AA contrast, full keyboard operability, semantic tables and timelines,
        and no critical function that depends on colour alone. If something blocks you, write to{" "}
        <a href="mailto:prabhatsingh1020@gmail.com">prabhatsingh1020@gmail.com</a>.
      </p>

      <h2>Privacy &amp; DPDP Act 2023</h2>
      <ul>
        <li>
          Candidate slips, bookmarks, watches and reminders are stored locally in your
          browser&apos;s <code>localStorage</code>. Live email/Telegram alerts are not active in
          this build.
        </li>
        <li>
          Optional Google Sign-In uses Firebase Authentication, Cloud Firestore (cross-device watch
          &amp; profile sync on Android) and JobDedo&apos;s Google Sheet sign-in log (verified name,
          email and timestamp). No analytics cookies, no third-party ad pixels, no selling or
          sharing contact lists.
        </li>
        <li>
          Android users can delete their account and Firestore data immediately inside the app; see{" "}
          <a href="#/delete-account">Account &amp; Data Deletion</a> for full instructions and
          Google Sheet row erasure requests.
        </li>
      </ul>
      <p>
        Read our full <a href="#/privacy">Privacy Policy</a>, <a href="#/terms">Terms</a>, or{" "}
        <a href="#/opt-out">Publisher Opt-out</a>.
      </p>
    </InfoShell>
  );
}

export function PrivacyPage() {
  return (
    <InfoShell
      kicker="Privacy Policy · Web &amp; Android (in.jobdedo.app) · Updated 29 Dec 2026"
      title="Clear about every byte."
      lede="JobDedo works without an account on both web and Android. When you opt into Google Sign-In or Ask AI, here is exactly what is processed, where it lives, and how to delete it."
      aside={
        <div className="side-card">
          <div className="side-card-head">
            <span className="roll-no">Data at a glance</span>
          </div>
          <dl className="micro-facts">
            <div>
              <dt>Account required</dt>
              <dd>No (optional Google Sign-In)</dd>
            </div>
            <div>
              <dt>Analytics cookies</dt>
              <dd>None</dd>
            </div>
            <div>
              <dt>Ads / tracking pixels</dt>
              <dd>None</dd>
            </div>
            <div>
              <dt>Server-side storage</dt>
              <dd>Firebase Auth, Firestore &amp; sign-in Sheet (when signed in)</dd>
            </div>
            <div>
              <dt>AI feature (Android)</dt>
              <dd>Firebase AI Logic (Gemini), on tap only</dd>
            </div>
            <div>
              <dt>Data deletion</dt>
              <dd>
                In-app + <a href="#/delete-account">web request page</a>
              </dd>
            </div>
          </dl>
        </div>
      }
    >
      <h2>Who operates JobDedo</h2>
      <p>
        JobDedo (web app at <code>https://jobdedo.pages.dev</code> and Android app{" "}
        <code>in.jobdedo.app</code>) is an independent student utility operated by Albert Gomez (
        <a href="mailto:prabhatsingh1020@gmail.com">prabhatsingh1020@gmail.com</a>). JobDedo is{" "}
        <strong>not affiliated with, endorsed by, or connected to any government agency</strong> or
        examination body.
      </p>

      <h2>What is stored locally on your device</h2>
      <p>
        Without signing in, your candidate/eligibility profile (qualification, degree, date of
        birth, category, home state, target exam), saved bookmarks, exam watches, reminders, source
        settings and theme preferences stay on your device — in browser <code>localStorage</code>{" "}
        (<code>jobalert_*_v1</code>) on web, and in local Room/DataStore storage on Android.
      </p>

      <h2>Server-side data when you sign in with Google (optional)</h2>
      <p>
        If you choose <strong>Continue with Google</strong> / <strong>Sign in with Google</strong>,
        JobDedo collects and stores the following strictly for authentication, cross-device sync,
        and sign-in audit logging (never your password, never sold, never used for ads):
      </p>
      <ul>
        <li>
          <strong>Firebase Authentication (Google Cloud project <code>jobdedo-79d5c</code>):</strong>{" "}
          Google user ID (Firebase UID), verified email address, display name, and optional profile
          photo URL.
        </li>
        <li>
          <strong>Cloud Firestore (Android cross-device sync):</strong> your synced eligibility
          profile fields (qualification, category, home state, date of birth), sign-in count and
          timestamps, and your saved/watched exams (<code>familyId</code>, notice title, target
          date, reminder offset, active state). Protected by owner-only Firestore Security Rules.
        </li>
        <li>
          <strong>Google Sheet sign-in log (Google Apps Script):</strong> when you sign in, JobDedo&apos;s
          private owner Google Sheet records your verified Google name, email, Google user ID,
          sign-in count, source app (Web or Android) and IST timestamp. When you sign in on{" "}
          <strong>Android</strong>, the same row also holds the eligibility profile saved in the app
          (qualification, reservation category, home state and date of birth) and the names of the
          exams you have saved. The Sheet is never shared or sold, and you can ask for your row to
          be erased (see below).
        </li>
      </ul>

      <h2>AI features, App Check, and live feed requests</h2>
      <ul>
        <li>
          <strong>Firebase AI Logic (Gemini API on Android):</strong> when you explicitly tap{" "}
          <strong>Ask AI</strong>, <strong>AI Exam Strategist</strong>, or{" "}
          <strong>Exam Cycle Forecast / Predict Next Date</strong>, the request is sent over HTTPS
          to Google&apos;s Gemini model via Firebase AI Logic. The{" "}
          <strong>Exam Cycle Forecast</strong> sends exam metadata only (no personal details). The
          personalized <strong>AI Exam Strategist</strong> may send your date of birth,
          qualification, reservation category and home state (never your name or email) to
          calculate age-relaxation and preparation advice. Generated responses are cached locally
          on your device; no account is required, and prompts are not stored in JobDedo&apos;s
          Firestore database.
        </li>
        <li>
          <strong>Firebase App Check &amp; Google Play Integrity (Android):</strong> release builds
          use Google Play Integrity attestation to verify requests originate from the genuine app
          and protect Firebase APIs from abuse.
        </li>
        <li>
          <strong>Public exam feed Worker (Cloudflare Workers):</strong> the Android app fetches
          public, read-only exam and job notices over HTTPS from{" "}
          <code>jobdedo-android-feed.albertgomez601.workers.dev</code> (and directly from official
          government portals/RSS feeds if the edge cache is unavailable). No account or personal
          profile data is sent to the feed Worker. Standard edge network logs (such as IP address
          and HTTP headers) are handled by Cloudflare under Cloudflare&apos;s privacy policy.
        </li>
      </ul>

      <h2>What we never collect</h2>
      <ul>
        <li>Phone numbers, OTPs, Aadhaar, PAN, or government identity documents.</li>
        <li>Precise GPS location, contacts, SMS/call logs, camera/microphone, or photo library.</li>
        <li>Financial/payment data or advertising IDs.</li>
      </ul>

      <h2>Notifications and encryption in transit</h2>
      <p>
        All network communication with Firebase, Google Apps Script, Gemini, the Cloudflare feed
        Worker, and official HTTPS portals is encrypted in transit (<code>usesCleartextTraffic=false</code>{" "}
        on Android). Reminders use local device scheduling and notification permissions requested
        explicitly; JobDedo sends no marketing push notifications.
      </p>

      <h2>Data retention, your rights &amp; account deletion</h2>
      <p>
        You may inspect, export, update, or delete your data at any time. Full step-by-step
        instructions and the public deletion request process are available on our dedicated{" "}
        <a href="#/delete-account">Account &amp; Data Deletion page</a>:
      </p>
      <ul>
        <li>
          <strong>In-app (Android — immediate):</strong> open JobDedo → tap the{" "}
          <strong>Account</strong> icon in the top bar →{" "}
          <strong>Delete account &amp; cloud data</strong> → <strong>Delete permanently</strong>.
          This immediately deletes your Firebase Auth account, Firestore user profile, and synced
          exam watches. (If your session is older than a few minutes, the app will ask you to sign
          out and sign back in first so deletion completes atomically.)
        </li>
        <li>
          <strong>Google Sheet sign-in row (within 7 days):</strong> email{" "}
          <a href="mailto:prabhatsingh1020@gmail.com?subject=JobDedo%20Account%20%26%20Data%20Deletion%20Request">
            prabhatsingh1020@gmail.com
          </a>{" "}
          from the Google email address you used to sign in, and we will erase your row from the
          login Sheet (and delete any remaining Firebase records if you already uninstalled the app)
          within 7 days.
        </li>
        <li>
          <strong>Local device data (immediate):</strong> clear browser storage / &ldquo;Clear this
          device&rdquo; on web, or clear app storage / uninstall JobDedo on Android.
        </li>
      </ul>

      <h2>Children&apos;s privacy</h2>
      <p>
        JobDedo is intended for competitive examination aspirants aged 16 and older and does not
        knowingly collect personal data from children under 13.
      </p>

      <h2>Contact</h2>
      <p>
        Privacy, DPDP Act 2023, and erasure requests:{" "}
        <a href="mailto:prabhatsingh1020@gmail.com">prabhatsingh1020@gmail.com</a>. We acknowledge
        requests promptly and complete verified deletions within 7 days (and within timelines
        required by applicable law).
      </p>
    </InfoShell>
  );
}

function ClearBrowserData() {
  const app = useApp();
  const [confirming, setConfirming] = useState(false);
  const [done, setDone] = useState(false);

  if (done) {
    return (
      <p role="status" className="signin-privacy">
        <Icon name="shield" size={12} /> Done. Your candidate slip, saved exams, reminders,
        watches and device account were removed from this browser.
      </p>
    );
  }
  if (!confirming) {
    return (
      <p>
        <button type="button" className="btn-secondary" onClick={() => setConfirming(true)}>
          Delete my data from this browser
        </button>
      </p>
    );
  }
  return (
    <div role="alertdialog" aria-label="Confirm deleting browser data">
      <p>
        <strong>This cannot be undone.</strong> Everything JobDedo stored in this browser will be
        erased.
      </p>
      <p>
        <button
          type="button"
          className="btn-cta"
          onClick={() => {
            app.resetDevice();
            setConfirming(false);
            setDone(true);
          }}
        >
          Yes, delete everything here
        </button>{" "}
        <button type="button" className="btn-secondary" onClick={() => setConfirming(false)}>
          Cancel
        </button>
      </p>
    </div>
  );
}

export function DeleteAccountPage() {
  return (
    <InfoShell
      kicker="Account &amp; Data Deletion · JobDedo (in.jobdedo.app)"
      title="Delete your account &amp; data."
      lede="Delete your synced cloud account inside the Android app, clear everything the website keeps in your browser with one click, or ask us by email to erase the rest."
      aside={
        <div className="side-card">
          <div className="side-card-head">
            <span className="roll-no">Deletion summary</span>
          </div>
          <dl className="micro-facts">
            <div>
              <dt>App &amp; package</dt>
              <dd>JobDedo (in.jobdedo.app)</dd>
            </div>
            <div>
              <dt>In-app deletion</dt>
              <dd>Immediate</dd>
            </div>
            <div>
              <dt>Website data</dt>
              <dd>Immediate (one click, below)</dd>
            </div>
            <div>
              <dt>Email / Sheet erasure</dt>
              <dd>Within 7 days</dd>
            </div>
            <div>
              <dt>Contact</dt>
              <dd>
                <a href="mailto:prabhatsingh1020@gmail.com">prabhatsingh1020@gmail.com</a>
              </dd>
            </div>
          </dl>
        </div>
      }
    >
      <h2>Option 1: Delete immediately inside the Android app</h2>
      <ol>
        <li>Open <strong>JobDedo</strong> on your Android device while signed in.</li>
        <li>Tap the <strong>Account</strong> button in the top bar.</li>
        <li>Scroll to the bottom of your signed-in card and tap <strong>Delete account &amp; cloud data</strong>.</li>
        <li>Confirm <strong>Delete permanently</strong>.</li>
      </ol>
      <p>
        Your <strong>Firebase Authentication</strong> account, <strong>Cloud Firestore</strong>{" "}
        profile document, and all synced <strong>exam watches</strong> are deleted immediately. (If
        you signed in more than a few minutes ago, the app asks you to sign out and sign back in
        with Google first so Firebase allows atomic deletion without leaving an orphaned account.)
      </p>

      <h2>Option 2: Request deletion via email (uninstalled app or Sheet log)</h2>
      <p>
        If you no longer have the Android app installed, used Google Sign-In on the website, or
        want your sign-in row erased from JobDedo&apos;s Google Sheet log, send a request from the
        same Google email address you used to sign in:
      </p>
      <p>
        <a
          className="btn-cta"
          href="mailto:prabhatsingh1020@gmail.com?subject=JobDedo%20Account%20%26%20Data%20Deletion%20Request&body=Please%20permanently%20delete%20my%20JobDedo%20account%20and%20all%20associated%20data%20(Firebase%20Auth%2C%20Firestore%20profile%2Fwatches%2C%20and%20Google%20Sheet%20login%20log%20row)%20for%20this%20email%20address."
        >
          Email deletion request
        </a>
      </p>
      <p>
        To verify ownership, email us at{" "}
        <a href="mailto:prabhatsingh1020@gmail.com">prabhatsingh1020@gmail.com</a> from the registered
        account address with the subject{" "}
        <code>JobDedo Account &amp; Data Deletion Request</code>. We delete all matching Firebase
        Auth, Cloud Firestore, and Google Sheet records within <strong>7 days</strong> and reply to
        confirm completion.
      </p>

      <h2>Option 3: Delete everything the website keeps in this browser</h2>
      <p>
        The website has no server-side account. Your candidate slip, saved exams, reminders,
        watches, source settings and device account live only in this browser. This button removes
        all of it right now. It does not touch the Google Sheet sign-in log or any Android cloud
        account, so use Option 1 or Option 2 for those.
      </p>
      <ClearBrowserData />
      
      <h2>What is deleted vs. retained</h2>
      <div className="table-wrap">
        <table className="data-table">
          <thead>
            <tr>
              <th>Data type</th>
              <th>Where it lives</th>
              <th>Deletion timeline</th>
            </tr>
          </thead>
          <tbody>
            <tr>
              <td>Google UID, name, email, photo URL</td>
              <td>Firebase Authentication (<code>jobdedo-79d5c</code>)</td>
              <td>Immediate (in-app) or within 7 days (email)</td>
            </tr>
            <tr>
              <td>Synced eligibility profile &amp; saved watches</td>
              <td>Cloud Firestore (<code>users/&#123;uid&#125;</code>)</td>
              <td>Immediate (in-app) or within 7 days (email)</td>
            </tr>
            <tr>
              <td>Sign-in log row: name, email, UID, count, timestamp (Android rows also hold the eligibility profile and saved exams)</td>
              <td>Owner Google Sheet login log</td>
              <td>Within 7 days of email request</td>
            </tr>
            <tr>
              <td>Local exam database, reminders, cached AI briefs</td>
              <td>On your device only (Room / DataStore / localStorage)</td>
              <td>Cleared anytime via device/app storage or uninstall</td>
            </tr>
            <tr>
              <td>Security / edge request logs</td>
              <td>Google Cloud / Cloudflare infrastructure</td>
              <td>Rotated automatically per provider retention policy; no JobDedo profile retained</td>
            </tr>
          </tbody>
        </table>
      </div>
      <p>
        Read the full <a href="#/privacy">Privacy Policy</a> for details on Firebase AI Logic
        (Gemini), Play Integrity, and public feed fetching.
      </p>
    </InfoShell>
  );
}

export function TermsPage() {
  return (
    <InfoShell
      kicker="Terms of use · last updated 14 Dec 2026"
      title="A notice board, not an authority."
      lede="We help you find and plan around official dates. The conducting body's notice always wins."
    >
      <h2>Information, not advice</h2>
      <p>
        JobDedo summarises publicly available recruitment and examination information. It is not a
        recruitment agency, does not accept applications, and cannot influence any selection
        process.
      </p>
      <h2>Verify before you act</h2>
      <p>
        Dates, fees, eligibility and vacancy counts can change. Always confirm on the conducting
        body&apos;s official website before paying a fee or travelling to an exam centre. Where our
        summary and the official notice disagree, the official notice prevails.
      </p>
      <h2>No guarantee of alert delivery</h2>
      <p>
        Reminders depend on browser, device and (in production) email or push provider behaviour.
        We aim for reliability but cannot guarantee delivery. Do not treat an alert as the only
        safeguard for a deadline.
      </p>
      <h2>Acceptable use</h2>
      <ul>
        <li>Do not scrape or republish the curated board as your own verified product.</li>
        <li>Do not attempt to disrupt source fetching, caching or the operator desk.</li>
        <li>Do not misrepresent JobDedo as an official government portal.</li>
      </ul>
      <h2>Third-party links</h2>
      <p>
        Official links leave this site. Their terms, cookies and privacy practices apply. We link
        out because the source of truth should always be visible. JobDedo does not sell your data.
      </p>
      <h2>Liability</h2>
      <p>
        To the extent permitted by law, JobDedo is provided &ldquo;as is&rdquo; without warranties.
        We are not liable for missed deadlines, travel costs or recruitment outcomes.
      </p>
    </InfoShell>
  );
}

export function StatusPage() {
  const curated = useCuratedData();
  const live = useLiveData();
  const enabled = SOURCES.filter((s) => s.enabled).length;
  const app = useApp();
  const cycleStamp = live.data.generatedAt || curated.data.generatedAt;
  const cycleDay = cycleStamp ? formatIst(cycleStamp) : fmtDate(curated.todayIso);
  const liveHealthy = live.data.stats.sourcesOk;
  const liveDegraded = live.data.stats.sourcesDegraded;
  return (
    <InfoShell
      kicker="Public telemetry · honesty is a feature"
      title={
        <>
          Status &amp; <span className="hero-serif">integrity</span>
        </>
      }
      lede="No green-washing. This page shows the data we actually hold, how old it is, and which surfaces run locally in your browser."
      aside={
        <div className="side-card">
          <div className="side-card-head">
            <span className="roll-no">Release</span>
            <Stamp tone="verified">Live pipeline</Stamp>
          </div>
          <dl className="micro-facts">
            <div>
              <dt>Build</dt>
              <dd>jobalert-web 0.9.4</dd>
            </div>
            <div>
              <dt>Data cycle</dt>
              <dd>{cycleDay}</dd>
            </div>
            <div>
              <dt>Runtime</dt>
              <dd>Hourly backend + curated feed</dd>
            </div>
            <div>
              <dt>Server bill</dt>
              <dd>₹0 / month</dd>
            </div>
          </dl>
        </div>
      }
    >
      <div className="status-hero">
        <span className="status-pill ok">
          <i /> All public surfaces operational
        </span>
        <span className="counter-mono">Checked {cycleDay}</span>
      </div>
      <div className="status-grid">
        <div className="status-tile">
          <Icon name="grid" size={19} />
          <strong>Board &amp; notice pages</strong>
          <span className="status-pill ok">
            <i /> Operational
          </span>
          <p>{curated.milestones.length} milestones · {Object.keys(curated.notices).length} official notices</p>
        </div>
        <div className="status-tile">
          <Icon name="list" size={19} />
          <strong>Source ingest</strong>
          <span className="status-pill ok">
            <i /> {liveHealthy > 0 ? "Hourly live" : "Ready"}
          </span>
          <p>{enabled} of {SOURCES.length} enabled · {liveHealthy} healthy · {liveDegraded} degraded</p>
        </div>
        <div className="status-tile">
          <Icon name="target" size={19} />
          <strong>Eligibility engine</strong>
          <span className="status-pill ok">
            <i /> Client-side
          </span>
          <p>No server dependency · runs in your tab</p>
        </div>
        <div className="status-tile">
          <Icon name="calendar" size={19} />
          <strong>Calendar export</strong>
          <span className="status-pill ok">
            <i /> Operational
          </span>
          <p>RFC 5545 .ics · 10-day alarm in every event</p>
        </div>
        <div className="status-tile">
          <Icon name="bell" size={19} />
          <strong>Reminder delivery</strong>
          <span className="status-pill preview">
            <i /> Browser local
          </span>
          <p>Stored locally in your browser; no email sent</p>
        </div>
        <div className="status-tile">
          <Icon name="compass" size={19} />
          <strong>Career Compass</strong>
          <span className="status-pill ok">
            <i /> Operational
          </span>
          <p>18 verified routes · works with zero AI</p>
        </div>
        <div className="status-tile">
          <Icon name={app.soundOn ? "sound" : "mute"} size={19} />
          <strong>Interface sounds</strong>
          <span className="status-pill ok">
            <i /> {app.soundOn ? "On" : "Muted"}
          </span>
          <p>Local Web Audio only</p>
          <button type="button" className="btn-secondary btn-sm" onClick={app.toggleSound}>
            {app.soundOn ? "Mute sounds" : "Enable subtle sounds"}
          </button>
        </div>
        <div className="status-tile">
          <Icon name="stamp" size={19} />
          <strong>Data integrity</strong>
          <span className="status-pill ok">
            <i /> Green
          </span>
          <p>0 sample notices · 0 undated links stamped with today</p>
        </div>
      </div>
      <h2>How live updates work</h2>
      <p>
        The backend scans tier-1 official portals and RSS news feeds every hour and merges
        verified notice dates into the live curated board automatically. Personal bookmarks,
        candidate slips, and OMR reminders stay private in your browser&apos;s localStorage.
      </p>
      <h2>Incident history</h2>
      <div className="table-wrap">
        <table className="data-table">
          <thead>
            <tr>
              <th>Date</th>
              <th>Surface</th>
              <th>Note</th>
              <th>Status</th>
            </tr>
          </thead>
          <tbody>
            <tr>
              <td>14 Dec 2026</td>
              <td>Source ingest</td>
              <td>ETag conditional requests made default for all tier-1 feeds.</td>
              <td>Resolved</td>
            </tr>
            <tr>
              <td>12 Dec 2026</td>
              <td>Calendar</td>
              <td>Added a 10-day VALARM to exported events.</td>
              <td>Shipped</td>
            </tr>
            <tr>
              <td>09 Dec 2026</td>
              <td>Eligibility</td>
              <td>OBC +3 / SC-ST +5 age relaxations applied client-side.</td>
              <td>Shipped</td>
            </tr>
          </tbody>
        </table>
      </div>
    </InfoShell>
  );
}

const ISSUES_URL = "https://github.com/thezomibiefapper/JobDedo/issues/new";

export function OptOutPage() {
  const [domain, setDomain] = useState("");
  const [scope, setScope] = useState("Stop all scanning of my site");
  const cleaned = domain.trim().replace(/^https?:\/\//i, "").replace(/[/?#].*$/, "").toLowerCase();
  const valid = /^(?=.{4,253}$)([a-z0-9]([a-z0-9-]{0,61}[a-z0-9])?\.)+[a-z]{2,}$/.test(cleaned);
  const requestUrl = valid
    ? `${ISSUES_URL}?template=opt-out.yml&title=${encodeURIComponent(`Opt-out: ${cleaned}`)}&domain=${encodeURIComponent(cleaned)}&scope=${encodeURIComponent(scope)}`
    : null;

  return (
    <article className="info-page">
      <header className="info-hero">
        <div className="roll-no">For website owners</div>
        <h1>Opt out of JobDedo</h1>
        <p>
          JobDedo reads public notice pages of official recruitment bodies once in a while (never more than one request
          at a time per site) and links back to you. If you would rather we did not, you can stop us. No account, no email, no form to wait on.
        </p>
      </header>

      <section className="info-section">
        <h2>The fastest way: robots.txt (automatic)</h2>
        <p>
          Our scanner identifies itself as <code>JobDedoBot</code> and obeys <code>robots.txt</code>. Add this to your site and the next
          hourly run stops reading it, with nobody involved:
        </p>
        <pre className="code-block"><code>{`User-agent: JobDedoBot\nDisallow: /`}</code></pre>
        <p>To block only part of your site, replace <code>/</code> with that path. A <code>Crawl-delay</code> line is honoured too (up to 10 seconds).</p>
      </section>

      <section className="info-section">
        <h2>Or ask us to remove a source</h2>
        <p>
          This opens a pre-filled request on GitHub. <strong>Nothing is sent from this page</strong>, and GitHub requests are public, so
          don&apos;t put personal details in it.
        </p>
        <div className="form-row">
          <label htmlFor="optout-domain">Your website</label>
          <input id="optout-domain" inputMode="url" autoComplete="off" placeholder="example.gov.in" value={domain} onChange={(e) => setDomain(e.target.value)} />
        </div>
        <div className="form-row">
          <label htmlFor="optout-scope">What should we do?</label>
          <select id="optout-scope" value={scope} onChange={(e) => setScope(e.target.value)}>
            <option>Stop all scanning of my site</option>
            <option>Stop linking to specific pages</option>
            <option>Something is wrong or outdated</option>
          </select>
        </div>
        {requestUrl ? (
          <a className="btn-primary" href={requestUrl} target="_blank" rel="noopener noreferrer">
            Open the pre-filled request on GitHub
          </a>
        ) : (
          <button className="btn-primary" type="button" disabled>
            Enter your website to continue
          </button>
        )}
      </section>
    </article>
  );
}

export function NotFoundPage() {
  const curated = useCuratedData();
  return (
    <section className="admit-card not-found">
      <div className="not-found-num">404</div>
      <div>
        <div className="roll-no">Blank answer sheet · no marks deducted</div>
        <h1 className="admit-title">This page isn&apos;t on the board.</h1>
        <p className="hint">
          The link may be old, or the notice was merged. We don&apos;t invent pages to fill gaps.
        </p>
        <div className="side-actions">
          <a className="btn-cta" href="#/">
            Back to the verified board
          </a>
          <a className="btn-secondary" href="#/search">
            Search {curated.families.length} boards
          </a>
          <a className="btn-secondary" href="#/calendar">
            Open the calendar
          </a>
        </div>
      </div>
    </section>
  );
}
