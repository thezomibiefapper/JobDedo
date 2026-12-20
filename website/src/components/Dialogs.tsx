import { useEffect, useMemo, useState } from "react";
import { Icon } from "./Icon";
import { Modal, NoLoginNote, Stamp } from "./Bits";
import { ProfileForm, normalizeProfile } from "./ProfileForm";
import { useApp } from "../lib/store";
import {
  checkEligibility,
  fmtDate,
  useCuratedData,
  type CandidateProfile,
} from "../lib/data";

export function ReminderDialog() {
  const app = useApp();
  const { todayIso } = useCuratedData();
  const target = app.reminderTarget;
  const [days, setDays] = useState(10);
  const [channel, setChannel] = useState<"email" | "telegram" | "push">("email");
  const [contact, setContact] = useState("");
  const [notifyNew, setNotifyNew] = useState(true);
  const [error, setError] = useState("");
  const [armed, setArmed] = useState(false);

  useEffect(() => {
    if (app.dialog === "reminder") {
      const existing = app.reminders.find(
        (r) => r.noticeId === target?.noticeId && r.date === target?.date,
      );
      setDays(existing?.daysBefore || target?.days || 10);
      setChannel(existing?.channel || "email");
      setContact(existing?.contact || app.account?.email || "");
      setNotifyNew(existing?.notifyNew ?? true);
      setError("");
      setArmed(false);
    }
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [app.dialog, target?.noticeId, target?.date]);

  if (!target) return null;

  const reminderDate = (() => {
    const baseMs = new Date(`${target.date}T00:00:00+05:30`).getTime();
    if (Number.isNaN(baseMs)) return fmtDate(target.date);
    const offsetDays = Number.isFinite(days) ? days : 0;
    const d = new Date(baseMs - offsetDays * 86_400_000);
    return d.toLocaleDateString("en-IN", {
      weekday: "short",
      day: "numeric",
      month: "short",
      year: "numeric",
      timeZone: "Asia/Kolkata",
    });
  })();

  const submit = (e: React.FormEvent) => {
    e.preventDefault();
    const trimmed = contact.trim();
    if (channel === "email" && !/^[^@\s]+@[^@\s]+\.[^@\s]+$/.test(trimmed)) {
      setError("Enter a valid email so the reminder can reach you.");
      return;
    }
    if (channel === "telegram" && !/^@?[a-zA-Z0-9_]{4,}$/.test(trimmed)) {
      setError("Enter your Telegram username, e.g. @aspirant.");
      return;
    }
    if (channel === "push" && "Notification" in window && Notification.permission === "default") {
      Notification.requestPermission().catch(() => undefined);
    }
    app.saveReminder({
      noticeId: target.noticeId,
      familyId: target.familyId,
      title: target.title,
      date: target.date,
      daysBefore: Math.min(90, Math.max(1, days)),
      channel,
      contact: trimmed,
      notifyNew,
      createdAt: new Date().toISOString(),
    });
    setArmed(true);
    setError("");
    window.setTimeout(() => app.closeDialog(), 850);
  };

  return (
    <Modal
      open={app.dialog === "reminder"}
      onClose={app.closeDialog}
      kicker="One tap · zero login"
      title={armed ? "Reminder set" : "Set a quiet reminder"}
      labelledBy="reminder-title"
    >
      <div className="reminder-context">
        <div>
          <strong>{target.title}</strong>
          <div className="counter-mono">{target.when || fmtDate(target.date)}</div>
        </div>
        <Icon name="bell" size={22} className="reminder-context-icon" />
      </div>

      <form onSubmit={submit}>
        <fieldset className="seg">
          <legend>Send my reminder by</legend>
          {(
            [
              ["email", "Email"],
              ["telegram", "Telegram"],
              ["push", "Browser push"],
            ] as const
          ).map(([value, label]) => (
            <label key={value} className={channel === value ? "on" : ""}>
              <input
                type="radio"
                name="channel"
                value={value}
                checked={channel === value}
                onChange={() => setChannel(value)}
              />
              <span>{label}</span>
            </label>
          ))}
        </fieldset>

        {channel !== "push" && (
          <label className="pf-field">
            <span>{channel === "email" ? "Email address" : "Telegram username"}</span>
            <input
              type={channel === "email" ? "email" : "text"}
              value={contact}
              onChange={(e) => setContact(e.target.value)}
              placeholder={channel === "email" ? "name@example.com" : "@aspirant"}
              autoComplete={channel === "email" ? "email" : "off"}
              required
            />
          </label>
        )}

        {channel === "push" && (
          <p className="inline-note">
            <Icon name="lock" size={13} /> Your browser will ask once. No contact details are stored
            on a server.
          </p>
        )}

        <div className="pf-field">
          <span>Remind me days before the deadline (1 to 90)</span>
          <div className="bubble-picker">
            {[30, 14, 7, 3].map((d) => (
              <button
                type="button"
                key={d}
                className={`bubble ${days === d ? "pick" : ""}`}
                onClick={() => setDays(d)}
                aria-pressed={days === d}
              >
                {d}d
              </button>
            ))}
            <input
              type="number"
              min={1}
              max={90}
              value={days}
              onChange={(e) => setDays(Math.min(90, Math.max(1, Number(e.target.value) || 1)))}
              aria-label="Custom days before deadline"
            />
          </div>
        </div>

        <div className="reminder-readout">
          <Icon name="clock" size={15} />
          <span>
            {target.date < todayIso ? (
              <>This deadline has passed. It will stay stamped in your reminder sheet - confirm the portal status officially.</>
            ) : target.date === todayIso ? (
              <>This deadline is today. It will stay stamped in your reminder sheet - confirm the closing time officially.</>
            ) : (
              <>
                We&apos;ll nudge you on <strong>{reminderDate}</strong>, at 09:00 IST.
              </>
            )}
          </span>
        </div>

        <label className="check-row">
          <input
            type="checkbox"
            checked={notifyNew}
            onChange={(e) => setNotifyNew(e.target.checked)}
          />
          <span>Also ping me when new official notices drop for this exam</span>
        </label>

        {!app.account && (
          <button
            type="button"
            className="signin-inline"
            onClick={() => app.openDialog("account")}
          >
            <Icon name="refresh" size={13} /> Use a sync code to restore these reminders on another device
          </button>
        )}

        {error && (
          <p className="form-msg err" role="status" aria-live="polite">
            {error}
          </p>
        )}

        <div className="actions">
          <button type="button" className="btn-secondary" onClick={app.closeDialog}>
            Close
          </button>
          <button type="submit" className="btn-cta">
            {armed ? (
              <>
                <Icon name="check" size={15} /> Reminder set
              </>
            ) : (
              <>
                <Icon name="bell" size={15} /> Set reminder
              </>
            )}
          </button>
        </div>
        <NoLoginNote>
          Demo delivery: reminders live in this browser and are not emailed. Zero account, zero
          tracking.
        </NoLoginNote>
      </form>
    </Modal>
  );
}

export function CandidateSlipDialog() {
  const app = useApp();
  const curated = useCuratedData();
  const [form, setForm] = useState<CandidateProfile>(() => {
    const p = normalizeProfile(app.profile);
    return p.name ? p : { ...p, name: app.account?.name || "" };
  });
  const [error, setError] = useState("");

  useEffect(() => {
    if (app.dialog !== "slip") return;
    const p = normalizeProfile(app.profile);
    setForm(p.name ? p : { ...p, name: app.account?.name || "" });
    setError("");
  }, [app.dialog, app.profile, app.account]);

  const eligibleCount = useMemo(() => {
    const ids = Array.from(new Set(curated.milestones.map((m) => m.family)));
    return ids.filter((id) => {
      const family = curated.familyById.get(id);
      return family ? checkEligibility(family, form).eligible : false;
    }).length;
  }, [form, curated.milestones, curated.familyById]);

  const total = new Set(curated.milestones.map((m) => m.family)).size;

  const save = (e: React.FormEvent) => {
    e.preventDefault();
    if (!form.degree) {
      setError("Pick your exact degree - this is what makes the match honest.");
      return;
    }
    if (!form.dob) {
      setError("Add your date of birth so age limits are calculated against the official cut-off.");
      return;
    }
    app.saveProfile({ ...normalizeProfile(form), name: form.name.trim() });
    try {
      window.localStorage.setItem("onboarding_done_v1", "1");
    } catch {
      /* local-only storage may be unavailable */
    }
    app.closeDialog();
    app.showToast(`Candidate slip saved - ${eligibleCount}/${total} board families fit you`);
  };

  return (
    <Modal
      open={app.dialog === "slip"}
      onClose={app.closeDialog}
      kicker="Candidate slip · 10-second setup"
      title="Match the board to you"
      wide
      labelledBy="slip-title"
    >
      <div className="slip-modal-intro">
        <div>
          <p className="hint">
            We now ask for your exact degree, date of birth and category - &ldquo;Graduate&rdquo;
            alone hides too much. Everything stays in this browser.
          </p>
        </div>
        <div className="slip-live-badge">
          <strong>{eligibleCount}</strong>
          <span>of {total} fit</span>
        </div>
      </div>

      <form onSubmit={save} className="slip-form">
        <ProfileForm value={form} onChange={setForm} showMatch={false} />

        {!app.account && (
          <button
            type="button"
            className="signin-inline"
            onClick={() => app.openDialog("account")}
          >
            <Icon name="refresh" size={13} /> Want this on your phone too? Use a sync code
          </button>
        )}
        {app.account && (
          <div className="slip-account-note">
            <Stamp tone="verified">Desk connected</Stamp>
            <span>
              This slip is linked to {app.account.name}. Use your sync code to restore it on another
              device.
            </span>
          </div>
        )}

        {error && (
          <p className="form-msg err" role="status">
            {error}
          </p>
        )}

        <div className="actions">
          {app.profile && (
            <button
              type="button"
              className="text-btn danger"
              onClick={() => {
                app.saveProfile(null);
                app.closeDialog();
                app.showToast("Candidate slip cleared from this browser");
              }}
            >
              Delete my slip
            </button>
          )}
          <span className="spacer" />
          <button type="button" className="btn-secondary" onClick={app.closeDialog}>
            Not now
          </button>
          <button type="submit" className="btn-cta">
            <Icon name="check" size={15} /> Save my slip
          </button>
        </div>
        <NoLoginNote />
      </form>
    </Modal>
  );
}

export function Toast() {
  const app = useApp();
  if (!app.toast) return null;
  return (
    <div className="toast" role="status" aria-live="polite">
      <Icon name="check" size={16} />
      {app.toast}
    </div>
  );
}
