import { useEffect, useRef, useState } from "react";
import { Icon } from "./Icon";
import { Modal, Stamp } from "./Bits";
import { useApp, type Account } from "../lib/store";
import { fmtDate, useCuratedData } from "../lib/data";
import { CAREER_VERIFIED_ON } from "../lib/career";
import { normalizeProfile } from "./ProfileForm";

type GoogleApi = {
  accounts?: {
    oauth2?: {
      initTokenClient: (config: {
        client_id: string;
        scope: string;
        callback: (response: { access_token?: string; error?: string }) => void;
        error_callback?: (err: { type?: string }) => void;
      }) => { requestAccessToken: () => void };
    };
  };
};

const CLIENT_KEY = "jobalert_google_client_v1";
const DEFAULT_GOOGLE_CLIENT_ID =
  "727433769796-33ofg0am1p88r909s28d89fhpne4du5b.apps.googleusercontent.com";
const DEFAULT_SHEETS_WEBHOOK_URL =
  "https://script.google.com/macros/s/AKfycbx770KhvvaAZxT65UzDefavl96Et2KRpESww0Z-OW0r_kJ593TyCC1EzqpdVPny_0BUqQ/exec";
const APPS_SCRIPT_RE = /^https:\/\/script\.google\.com\/macros\/s\/[A-Za-z0-9_-]+\/exec$/;

function logWebsiteSignInToSheet(webhookUrl: string, accessToken: string): void {
  const clean = webhookUrl.trim();
  if (!APPS_SCRIPT_RE.test(clean) || !accessToken) return;
  // text/plain + no-cors skips CORS preflight because Google Apps Script Web Apps do not answer OPTIONS.
  void fetch(clean, {
    method: "POST",
    mode: "no-cors",
    headers: { "Content-Type": "text/plain;charset=utf-8" },
    body: JSON.stringify({ accessToken, source: "JobDedo Website" }),
  }).catch(() => {
    /* keep sign-in working even if optional sheet logging is offline */
  });
}

function loadGoogle(): Promise<GoogleApi> {
  return new Promise((resolve, reject) => {
    const g = (window as unknown as { google?: GoogleApi }).google;
    if (g?.accounts?.oauth2) return resolve(g);
    const existing = document.querySelector<HTMLScriptElement>("script[data-gsi]");
    if (existing) {
      existing.addEventListener("load", () =>
        resolve((window as unknown as { google?: GoogleApi }).google || {}),
      );
      existing.addEventListener("error", () => reject(new Error("Google SDK failed to load")));
      return;
    }
    const script = document.createElement("script");
    script.src = "https://accounts.google.com/gsi/client";
    script.async = true;
    script.defer = true;
    script.dataset.gsi = "true";
    script.onload = () => resolve((window as unknown as { google?: GoogleApi }).google || {});
    script.onerror = () => reject(new Error("Google SDK failed to load"));
    document.head.appendChild(script);
  });
}

export function GoogleGlyph({ size = 18 }: { size?: number }) {
  return (
    <svg width={size} height={size} viewBox="0 0 24 24" aria-hidden="true">
      <path fill="#4285F4" d="M21.6 12.23c0-.71-.06-1.4-.18-2.05H12v3.88h5.38a4.6 4.6 0 0 1-2 3.02v2.5h3.24c1.9-1.74 2.98-4.3 2.98-7.35Z" />
      <path fill="#34A853" d="M12 22c2.7 0 4.96-.9 6.62-2.42l-3.24-2.5c-.9.6-2.04.96-3.38.96-2.6 0-4.8-1.76-5.59-4.12H3.07v2.58A10 10 0 0 0 12 22Z" />
      <path fill="#FBBC05" d="M6.41 13.92a6 6 0 0 1 0-3.84V7.5H3.07a10 10 0 0 0 0 9l3.34-2.58Z" />
      <path fill="#EA4335" d="M12 5.96c1.47 0 2.79.5 3.82 1.5l2.87-2.87A9.6 9.6 0 0 0 12 2a10 10 0 0 0-8.93 5.5l3.34 2.58C7.2 7.72 9.4 5.96 12 5.96Z" />
    </svg>
  );
}

export function AccountSheet() {
  const app = useApp();
  const curated = useCuratedData();
  const [mode, setMode] = useState<"signin" | "device">("signin");
  const [name, setName] = useState("");
  const [email, setEmail] = useState("");
  const [error, setError] = useState("");
  const [busy, setBusy] = useState(false);
  const [showSetup, setShowSetup] = useState(false);
  const [clientId, setClientId] = useState("");
  const [syncInput, setSyncInput] = useState("");
  const [copied, setCopied] = useState(false);
  const [connectGoogle, setConnectGoogle] = useState(false);
  const fileRef = useRef<HTMLInputElement>(null);

  const envId =
    (import.meta as unknown as { env?: Record<string, string> }).env?.VITE_GOOGLE_CLIENT_ID ||
    DEFAULT_GOOGLE_CLIENT_ID;
  const sheetsWebhookUrl =
    (import.meta as unknown as { env?: Record<string, string> }).env?.VITE_SHEETS_WEBHOOK_URL ||
    DEFAULT_SHEETS_WEBHOOK_URL;
  const hasSheetLogging = APPS_SCRIPT_RE.test(sheetsWebhookUrl.trim());
  const storedId = (() => {
    if (typeof window === "undefined") return "";
    try {
      return window.localStorage.getItem(CLIENT_KEY) || "";
    } catch {
      return "";
    }
  })();
  const activeClientId = clientId || storedId || envId;

  useEffect(() => {
    if (app.dialog !== "account") return;
    setError("");
    setBusy(false);
    setCopied(false);
    setSyncInput("");
    setConnectGoogle(false);
    setMode("signin");
    setName(app.account?.name || app.profile?.name || "");
    setEmail(app.account?.email || "");
  }, [app.dialog, app.account, app.profile]);

  const completeLocal = (e: React.FormEvent) => {
    e.preventDefault();
    const n = name.trim();
    const mail = email.trim();
    if (n.length < 2) {
      setError("Tell us your name so your saved desk feels like yours.");
      return;
    }
    if (mail && !/^[^@\s]+@[^@\s]+\.[^@\s]+$/.test(mail)) {
      setError("That email doesn't look right. You can also leave it blank.");
      return;
    }
    const account: Account = {
      id: `device-${Date.now()}`,
      name: n,
      email: mail,
      provider: "device",
      createdAt: new Date().toISOString(),
    };
    app.signIn(account);
    if (app.profile) {
      app.saveProfile({ ...normalizeProfile(app.profile), name: n });
    }
    setBusy(false);
  };

  const startGoogle = async () => {
    if (!activeClientId) {
      setShowSetup(true);
      return;
    }
    setBusy(true);
    setError("");
    try {
      const google = await loadGoogle();
      const oauth = google.accounts?.oauth2;
      if (!oauth) throw new Error("Google sign-in could not start.");
      const client = oauth.initTokenClient({
        client_id: activeClientId,
        scope: "openid email profile",
        error_callback: () => {
          setBusy(false);
          setError("Google sign-in was closed before it finished.");
        },
        callback: async (response) => {
          if (!response.access_token) {
            setBusy(false);
            setError("Google sign-in was closed before it finished.");
            return;
          }
          try {
            const res = await fetch("https://www.googleapis.com/oauth2/v3/userinfo", {
              headers: { Authorization: `Bearer ${response.access_token}` },
            });
            if (!res.ok) throw new Error("Google profile could not be read.");
            const user = (await res.json()) as {
              sub?: string;
              name?: string;
              email?: string;
              picture?: string;
            };
            app.signIn({
              id: user.sub || `google-${Date.now()}`,
              name: user.name || "Aspirant",
              email: user.email || "",
              picture: user.picture,
              provider: "google",
              createdAt: new Date().toISOString(),
            });
            if (hasSheetLogging && response.access_token) {
              logWebsiteSignInToSheet(sheetsWebhookUrl, response.access_token);
            }
            if (user.name && app.profile) {
              app.saveProfile({ ...normalizeProfile(app.profile), name: user.name });
            }
            setBusy(false);
          } catch {
            setBusy(false);
            setError("Google connected, but the profile couldn't be read. Try again.");
          }
        },
      });
      client.requestAccessToken();
    } catch {
      setBusy(false);
      setError("Google sign-in couldn't start. Use the free setup or continue on this device.");
    }
  };

  const saveClientId = (e: React.FormEvent) => {
    e.preventDefault();
    const value = clientId.trim();
    if (!value.includes(".apps.googleusercontent.com")) {
      setError("Paste the OAuth client ID ending in .apps.googleusercontent.com.");
      return;
    }
    try {
      window.localStorage.setItem(CLIENT_KEY, value);
    } catch {
      setError("Browser storage is unavailable, so the client ID could not be saved.");
      return;
    }
    setShowSetup(false);
    setError("");
    app.showToast("Google client ID saved on this device - try Continue with Google now");
  };

  const copySync = async () => {
    try {
      await navigator.clipboard.writeText(app.syncCode);
      setCopied(true);
      app.showToast("Sync code copied - keep it private");
      window.setTimeout(() => setCopied(false), 2200);
    } catch {
      app.showToast("Copy failed. Select the code and copy it manually.");
    }
  };

  const savedCount = app.saved.length;
  const reminderCount = app.reminders.length;

  return (
    <Modal
      open={app.dialog === "account"}
      onClose={app.closeDialog}
      kicker={app.account ? "Your JobDedo account" : "Free account · optional"}
      title={app.account ? "Your desk is connected" : "Sign in to JobDedo"}
      labelledBy="account-title"
      wide
    >
      {!app.account ? (
        <>
          <div className="signin-hero">
            {mode === "signin" ? (
              <>
                <span className="google-badge">
                  <GoogleGlyph size={26} />
                </span>
                <h4>Save your exam plan</h4>
                <p>Keep your saved exams, calendar, and reminders in this browser - move them via sync code.</p>
              </>
            ) : (
              <>
                <span className="google-badge device">
                  <Icon name="user" size={26} />
                </span>
                <h4>Continue privately on this device</h4>
                <p>No email needed. Your saved desk will live in this browser until you add a sync code.</p>
              </>
            )}
          </div>

          <ul className="signin-benefits clean-benefits">
            <li>
              <Icon name="bookmark" size={16} />
              <span>Save exams &amp; jobs to your personal desk</span>
            </li>
            <li>
              <Icon name="calendar" size={16} />
              <span>Filter the Calendar to only your exams</span>
            </li>
            <li>
              <Icon name="refresh" size={16} />
              <span>Move reminders &amp; profile between devices via sync code</span>
            </li>
          </ul>

          {mode === "signin" ? (
            <>
              <button
                type="button"
                className="google-btn"
                onClick={startGoogle}
                disabled={busy}
              >
                {busy ? <span className="tiny-spinner" /> : <GoogleGlyph size={18} />}
                {busy ? "Connecting to Google…" : "Continue with Google"}
              </button>
              <button
                type="button"
                className="signin-device-link"
                onClick={() => setMode("device")}
              >
                Continue on this device without signing in
              </button>
              {showSetup && (
                <form className="account-setup" onSubmit={saveClientId}>
                  <p>
                    Paste your Google OAuth Web Client ID to enable Google sign-in in this browser.
                  </p>
                  <a
                    className="mini-link"
                    href="https://console.cloud.google.com/apis/credentials"
                    target="_blank"
                    rel="noopener noreferrer"
                  >
                    Open Google Cloud credentials <Icon name="external" size={12} />
                  </a>
                  <label className="pf-field">
                    <span>OAuth Web Client ID</span>
                    <input
                      value={clientId}
                      onChange={(e) => setClientId(e.target.value)}
                      placeholder="1234567890-abc.apps.googleusercontent.com"
                    />
                  </label>
                  <button type="submit" className="btn-secondary btn-sm">
                    Save client ID on this device
                  </button>
                </form>
              )}
            </>
          ) : (
            <form className="account-local-form" onSubmit={completeLocal}>
              <label className="pf-field">
                <span>Your name</span>
                <input
                  value={name}
                  onChange={(e) => setName(e.target.value)}
                  placeholder="Aarav Sharma"
                  autoComplete="name"
                  required
                />
              </label>
              <label className="pf-field">
                <span>Email (optional - only stored on this device)</span>
                <input
                  type="email"
                  value={email}
                  onChange={(e) => setEmail(e.target.value)}
                  placeholder="aarav@example.com"
                  autoComplete="email"
                />
              </label>
              <div className="side-actions">
                <button type="button" className="btn-secondary" onClick={() => setMode("signin")}>
                  Back
                </button>
                <button type="submit" className="btn-cta">
                  <Icon name="check" size={15} /> Create my desk
                </button>
              </div>
            </form>
          )}

          {error && (
            <p className="form-msg err" role="status">
              {error}
            </p>
          )}

          <p className="signin-privacy">
            <Icon name="shield" size={14} />{" "}
            {hasSheetLogging
              ? "Google name, email & sign-in time are recorded by JobDedo. No phone number, no OTP."
              : "Name & email only. No phone number, no OTP."}
            {mode === "signin" && (
              <>
                {" · "}
                <button
                  type="button"
                  className="signin-setup-link"
                  onClick={() => setShowSetup((v) => !v)}
                >
                  OAuth key
                </button>
              </>
            )}
          </p>
        </>
      ) : (
        <div className="account-desk">
          <div className="account-identity">
            <span className="account-big-avatar">
              {app.account.picture ? (
                <img src={app.account.picture} alt="" referrerPolicy="no-referrer" />
              ) : (
                app.account.name.slice(0, 2).toUpperCase()
              )}
            </span>
            <div>
              <h4>{app.account.name}</h4>
              <div className="counter-mono">
                {app.account.email || "Local device account"} ·{" "}
                {app.account.provider === "google" ? "Google connected" : "Private on this device"}
              </div>
              <div className="account-badges">
                <Stamp tone="verified">
                  {app.account.provider === "google" ? "Google" : "Device account"}
                </Stamp>
                <Stamp tone="saved">Zero spam</Stamp>
              </div>
            </div>
          </div>

          <div className="account-stats">
            <a href="#/saved" onClick={app.closeDialog}>
              <strong>{savedCount}</strong>
              <span>saved items</span>
            </a>
            <a href="#/saved" onClick={app.closeDialog}>
              <strong>{reminderCount}</strong>
              <span>OMR reminders</span>
            </a>
            <a href="#/calendar" onClick={app.closeDialog}>
              <strong>{app.watched.length}</strong>
              <span>watched exams</span>
            </a>
          </div>

          <div className="account-benefit-state">
            <div>
              <Icon name="bookmark" size={15} />
              <span>
                <strong>Saved desk</strong> - {savedCount ? `${savedCount} bookmarks ready` : "save your first exam from the board"}
              </span>
              <a href="#/saved" onClick={app.closeDialog}>Open</a>
            </div>
            <div>
              <Icon name="calendar" size={15} />
              <span>
                <strong>Calendar filter</strong> - see only your saved exams
              </span>
              <a href="#/calendar" onClick={app.closeDialog}>Filter</a>
            </div>
            <div>
              <Icon name="refresh" size={15} />
              <span>
                <strong>Sync code</strong> - restore on another phone or browser
              </span>
              <button type="button" onClick={copySync}>
                {copied ? "Copied" : "Copy"}
              </button>
            </div>
          </div>

          <details className="account-sync">
            <summary>
              <Icon name="refresh" size={14} /> Cross-device sync &amp; backup
            </summary>
            <p>
              Your data has no paid server. Copy this code to another device, or download a JSON
              backup. It contains your slip, saved sheet and reminders - treat it like a password.
            </p>
            <textarea readOnly value={app.syncCode} aria-label="Your sync code" rows={3} />
            <div className="sync-actions">
              <button type="button" className="btn-secondary btn-sm" onClick={copySync}>
                <Icon name="copy" size={14} /> {copied ? "Copied" : "Copy sync code"}
              </button>
              <button type="button" className="btn-secondary btn-sm" onClick={app.downloadBackup}>
                <Icon name="download" size={14} /> Download backup
              </button>
              <button type="button" className="btn-secondary btn-sm" onClick={() => fileRef.current?.click()}>
                <Icon name="download" size={14} /> Restore file
              </button>
              <input
                ref={fileRef}
                type="file"
                accept="application/json"
                hidden
                onChange={async (e) => {
                  const file = e.target.files?.[0];
                  if (file) await app.importBackup(file);
                  e.target.value = "";
                }}
              />
            </div>
            <label className="pf-field" style={{ marginTop: ".65rem" }}>
              <span>Paste a sync code from another device</span>
              <textarea
                value={syncInput}
                onChange={(e) => setSyncInput(e.target.value)}
                placeholder="Paste the long code here…"
                rows={2}
              />
            </label>
            <button
              type="button"
              className="btn-cta btn-sm"
              onClick={() => {
                if (syncInput.trim()) app.restoreSyncCode(syncInput.trim());
              }}
            >
              Restore my desk
            </button>
            <p className="signin-privacy">
              <Icon name="shield" size={12} /> Sync codes are encoded locally, not uploaded to
              JobDedo. Last verified career data: {CAREER_VERIFIED_ON}.
            </p>
          </details>

          <div className="account-footer-actions">
            <button type="button" className="text-btn danger" onClick={app.resetDevice}>
              Clear this device
            </button>
            <span className="spacer" />
            {app.account.provider === "device" && (
              <button
                type="button"
                className="btn-secondary btn-sm"
                onClick={() => setConnectGoogle((v) => !v)}
              >
                <GoogleGlyph size={14} /> Connect Google
              </button>
            )}
            <button type="button" className="btn-secondary btn-sm" onClick={app.signOut}>
              <Icon name="logout" size={14} /> Sign out
            </button>
            <button type="button" className="btn-cta btn-sm" onClick={app.closeDialog}>
              Keep browsing
            </button>
          </div>

          {connectGoogle && app.account.provider === "device" && (
            <div className="account-google-connect">
              <div>
                <GoogleGlyph size={18} />
                <strong>Connect Google to this desk</strong>
              </div>
              <p>
                {hasSheetLogging
                  ? "Free, optional. Records your Google name, email & sign-in time in JobDedo's login sheet. Your desk stays in this browser; move it via sync code. Never receives your Google password."
                  : "Free, optional. Keeps your name and email on this device; move your desk via sync code. Never receives your Google password."}
              </p>
              <button type="button" className="google-btn" onClick={startGoogle} disabled={busy}>
                {busy ? <span className="tiny-spinner" /> : <GoogleGlyph size={17} />}
                {busy ? "Connecting…" : "Continue with Google"}
              </button>
              <button
                type="button"
                className="account-setup-toggle"
                onClick={() => setShowSetup((v) => !v)}
              >
                <Icon name="shield" size={13} />
                {storedId
                  ? "Google client ID saved in this browser"
                  : activeClientId
                    ? "Use a custom Google OAuth key"
                    : "Set up free Google sign-in"}
                <Icon name="chevron" size={12} />
              </button>
              {showSetup && (
                <form className="account-setup" onSubmit={saveClientId}>
                  <p>
                    Create a free OAuth Web Client ID in Google Cloud (no billing), add this
                    site&apos;s URL to <em>Authorised JavaScript origins</em>, then paste the ID
                    here. It stays in this browser.
                  </p>
                  <a
                    className="mini-link"
                    href="https://console.cloud.google.com/apis/credentials"
                    target="_blank"
                    rel="noopener noreferrer"
                  >
                    Open Google Cloud credentials <Icon name="external" size={12} />
                  </a>
                  <label className="pf-field">
                    <span>OAuth Web Client ID</span>
                    <input
                      value={clientId}
                      onChange={(e) => setClientId(e.target.value)}
                      placeholder="1234567890-abc.apps.googleusercontent.com"
                    />
                  </label>
                  <button type="submit" className="btn-secondary btn-sm">
                    Save client ID on this device
                  </button>
                </form>
              )}
              {error && <p className="form-msg err">{error}</p>}
            </div>
          )}

          {app.reminders.length > 0 && (
            <div className="account-mini-reminders">
              <div className="roll-no">Next reminders on your desk</div>
              {app.reminders.slice(0, 3).map((r) => {
                const m = curated.milestones.find((x) => x.id === r.noticeId && x.date === r.date);
                return (
                  <div key={`${r.noticeId}-${r.date}`}>
                    <span>{m?.displayTitle || r.title}</span>
                    <strong>{fmtDate(r.date)} · {r.daysBefore}d before</strong>
                  </div>
                );
              })}
            </div>
          )}
        </div>
      )}
    </Modal>
  );
}
