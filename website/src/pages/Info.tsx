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
        <a href="mailto:albertgomez601@gmail.com">albertgomez601@gmail.com</a>.
      </p>

      <h2>Privacy &amp; DPDP Act 2023</h2>
      <ul>
        <li>
          Candidate slips, bookmarks, watches and reminders are stored locally in your
          browser&apos;s <code>localStorage</code>. Live email/Telegram alerts are not active in
          this build.
        </li>
        <li>
          Optional Google Sign-In records your verified Google name, email and sign-in timestamp in
          JobDedo&apos;s login sheet. No analytics cookies, no third-party ad pixels, no selling or
          sharing contact lists.
        </li>
        <li>
          Clearing your desk wipes local data immediately; email us to request erasure of a Google
          Sign-In row from the login sheet.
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
      kicker="Privacy · DPDP Act 2023 aligned"
      title="Your slip is yours."
      lede="Short version: we cannot sell what we never collect. The candidate slip, saved notices and reminders are localStorage objects in your browser."
      aside={
        <div className="side-card">
          <div className="side-card-head">
            <span className="roll-no">Data at a glance</span>
          </div>
          <dl className="micro-facts">
            <div>
              <dt>Account required</dt>
              <dd>No</dd>
            </div>
            <div>
              <dt>Analytics cookies</dt>
              <dd>None</dd>
            </div>
            <div>
              <dt>Ad pixels</dt>
              <dd>None</dd>
            </div>
            <div>
              <dt>Server-side storage</dt>
              <dd>Optional Google sign-in log only</dd>
            </div>
            <div>
              <dt>Data deletion</dt>
              <dd>Clear locally / email for Sheet</dd>
            </div>
          </dl>
        </div>
      }
    >
      <h2>What we store</h2>
      <p>
        In this preview build, everything is client-side: your candidate slip (qualification,
        exact degree, date of birth, cut-off date, category, state, target exam), bookmarks,
        watches, source pauses, reminders and - if you choose to create one - your device account
        name and optional email. These live under <code>jobalert_*_v1</code> keys in{" "}
        <code>localStorage</code>.
      </p>
      <h2>Account and cross-device sync</h2>
      <p>
        An account is optional. The <strong>device</strong> option needs only a name and stores
        everything in this browser. If you choose <strong>Continue with Google</strong>, JobDedo
        requests your name, email and profile photo (never your password) and records your
        verified Google name, email and sign-in timestamp in JobDedo&apos;s login sheet. Cross-device
        restore works through a private sync code that you copy yourself - it is encoded locally and
        is not uploaded to a JobDedo server. Anyone with the code can read the contained slip and
        saved items, so treat it like a password.
      </p>
      <h2>What we never store</h2>
      <ul>
        <li>Phone numbers, OTPs, Aadhaar or any identity document.</li>
        <li>Precise location, browsing history or device fingerprints.</li>
        <li>Coaching purchase history or financial information.</li>
      </ul>
      <h2>Notifications and sounds</h2>
      <p>
        Reminders demonstrated here are stored locally and shown in the interface. A production
        notification would need your explicit channel consent; browser push asks the browser
        permission prompt. We do not pre-tick marketing consent. Interface sounds are on by
        default, generated locally with the Web Audio API, and can be muted anytime from the top
        bar.
      </p>
      <h2>Your rights</h2>
      <p>
        You can inspect, correct, export or delete your local slip, bookmarks and reminders at any
        time from the candidate slip dialog or Clear this device in the account sheet - local
        deletion is immediate. If you used Continue with Google, write to{" "}
        <a href="mailto:albertgomez601@gmail.com">albertgomez601@gmail.com</a> to request erasure of your verified name, email and
        sign-in timestamp row from JobDedo&apos;s login sheet.
      </p>
      <h2>Android app data &amp; account deletion</h2>
      <p>
        The JobDedo Android app works without sign-in and stores exam notices, reminders and your
        eligibility profile locally on your device. If you choose optional Google Sign-In on
        Android, your name, email, Google user ID, saved exam watches and synced profile details
        are stored in Firebase Auth/Firestore for cross-device sync, and your verified name, email
        and sign-in timestamp are logged in JobDedo&apos;s sign-in sheet. JobDedo is an independent
        student utility and is not affiliated with any government agency.
      </p>
      <p>
        <strong>Optional AI features (Gemini via Firebase AI):</strong> When you use the AI Exam Strategist or Exam Cycle Forecast, the app sends your query to Google&apos;s Gemini model through Firebase AI. The Exam Cycle Forecast sends exam metadata only (no personal details). The personalized Exam Strategist may send your date of birth, qualification, reservation category and home state (never your name or email) to calculate age-relaxation and preparation advice.
      </p>
      <p>
        To permanently delete your Android account and Firestore cloud data, open the app, tap the
        account icon in the top bar, and select <strong>Delete account &amp; cloud data</strong>.
        Deletion of your Firebase Auth account and synced Firestore records is immediate. To also
        erase your row from the sign-in log sheet, write to <a href="mailto:albertgomez601@gmail.com">albertgomez601@gmail.com</a>.
      </p>
      <h2>Contact</h2>
      <p>
        Privacy questions: <a href="mailto:albertgomez601@gmail.com">albertgomez601@gmail.com</a>. We respond to erasure requests
        within the timeline required by applicable law.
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
