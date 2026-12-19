import {
  createContext,
  useCallback,
  useContext,
  useEffect,
  useMemo,
  useRef,
  useState,
  type ReactNode,
} from "react";
import type { CandidateProfile, Milestone } from "./data";
import { downloadText } from "./data";
import { isSoundOn, playChime, playStamp, playTick, setSoundOn } from "./sound";

export type Route = {
  path: string;
  segments: string[];
  query: URLSearchParams;
};

export type ReminderTarget = {
  noticeId: string;
  familyId: string;
  title: string;
  when: string;
  date: string;
  days: number;
};

export type Reminder = {
  noticeId: string;
  familyId: string;
  title: string;
  date: string;
  daysBefore: number;
  channel: "email" | "telegram" | "push";
  contact: string;
  notifyNew: boolean;
  createdAt: string;
};

export type Account = {
  id: string;
  name: string;
  email: string;
  picture?: string;
  provider: "google" | "device";
  createdAt: string;
};

type Dialog = "reminder" | "slip" | "account" | null;

type AppContextValue = {
  route: Route;
  navigate: (path: string) => void;
  theme: "day" | "night";
  toggleTheme: () => void;
  saved: string[];
  toggleSaved: (noticeId: string) => void;
  isSaved: (noticeId: string) => boolean;
  profile: CandidateProfile | null;
  saveProfile: (p: CandidateProfile | null) => void;
  reminders: Reminder[];
  saveReminder: (r: Reminder) => void;
  removeReminder: (noticeId: string, date: string) => void;
  watched: string[];
  toggleWatch: (familyId: string) => void;
  sourceOverrides: Record<string, boolean>;
  toggleSource: (id: string, enabled: boolean) => void;
  dialog: Dialog;
  openDialog: (d: Dialog) => void;
  closeDialog: () => void;
  reminderTarget: ReminderTarget | null;
  openReminder: (m: Milestone | ReminderTarget) => void;
  toast: string;
  showToast: (msg: string) => void;
  account: Account | null;
  signIn: (account: Account) => void;
  signOut: () => void;
  syncCode: string;
  restoreSyncCode: (code: string) => boolean;
  downloadBackup: () => void;
  importBackup: (file: File) => Promise<boolean>;
  resetDevice: () => void;
  soundOn: boolean;
  toggleSound: () => void;
};

const AppContext = createContext<AppContextValue | null>(null);

const LS = {
  theme: "jobalert_theme_v1",
  saved: "jobalert_saved_v1",
  profile: "jobalert_profile_v1",
  reminders: "jobalert_reminders_v1",
  watched: "jobalert_watched_v1",
  sources: "jobalert_sources_v1",
  account: "jobalert_account_v1",
};

function read<T>(key: string, fallback: T): T {
  try {
    const raw = localStorage.getItem(key);
    return raw ? (JSON.parse(raw) as T) : fallback;
  } catch {
    return fallback;
  }
}

function write(key: string, value: unknown) {
  try {
    localStorage.setItem(key, JSON.stringify(value));
  } catch {
    /* local-only storage may be unavailable */
  }
}

function parseHash(): Route {
  const raw = (window.location.hash.replace(/^#/, "") || "/").split("#")[0];
  const [pathPart, queryPart] = raw.split("?");
  const path = pathPart || "/";
  return {
    path,
    segments: path.split("/").filter(Boolean),
    query: new URLSearchParams(queryPart || ""),
  };
}

export function AppProvider({ children }: { children: ReactNode }) {
  const [route, setRoute] = useState<Route>(parseHash);
  const [theme, setTheme] = useState<"day" | "night">(() =>
    read<"day" | "night">(LS.theme, "day"),
  );
  const [saved, setSaved] = useState<string[]>(() => read<string[]>(LS.saved, []));
  const [profile, setProfile] = useState<CandidateProfile | null>(() =>
    read<CandidateProfile | null>(LS.profile, null),
  );
  const [reminders, setReminders] = useState<Reminder[]>(() =>
    read<Reminder[]>(LS.reminders, []),
  );
  const [watched, setWatched] = useState<string[]>(() => read<string[]>(LS.watched, []));
  const [sourceOverrides, setSourceOverrides] = useState<Record<string, boolean>>(
    () => read<Record<string, boolean>>(LS.sources, {}),
  );
  const [account, setAccount] = useState<Account | null>(() =>
    read<Account | null>(LS.account, null),
  );
  const [soundOn, setSoundState] = useState<boolean>(() => isSoundOn());
  const [dialog, setDialog] = useState<Dialog>(null);
  const [reminderTarget, setReminderTarget] = useState<ReminderTarget | null>(null);
  const [toast, setToast] = useState("");
  const toastTimerRef = useRef<number | null>(null);

  const showToast = useCallback((msg: string) => {
    setToast(msg);
    if (toastTimerRef.current !== null) {
      window.clearTimeout(toastTimerRef.current);
    }
    toastTimerRef.current = window.setTimeout(() => {
      toastTimerRef.current = null;
      setToast("");
    }, 3600);
  }, []);

  const navigate = useCallback((path: string) => {
    const hash = `#${path}`;
    if (window.location.hash === hash) {
      setRoute(parseHash());
    } else {
      window.location.hash = hash;
    }
    window.scrollTo({ top: 0, behavior: "smooth" });
  }, []);

  useEffect(() => {
    const onHash = () => {
      setRoute(parseHash());
      setDialog(null);
      window.scrollTo({ top: 0 });
    };
    window.addEventListener("hashchange", onHash);
    return () => window.removeEventListener("hashchange", onHash);
  }, []);

  useEffect(() => {
    document.documentElement.dataset.theme = theme;
    write(LS.theme, theme);
  }, [theme]);

  useEffect(() => {
    write(LS.saved, saved);
  }, [saved]);

  useEffect(() => {
    write(LS.profile, profile);
  }, [profile]);

  useEffect(() => {
    write(LS.reminders, reminders);
  }, [reminders]);

  useEffect(() => {
    write(LS.watched, watched);
  }, [watched]);

  useEffect(() => {
    write(LS.sources, sourceOverrides);
  }, [sourceOverrides]);

  useEffect(() => {
    write(LS.account, account);
  }, [account]);

  useEffect(() => {
    const onKey = (e: KeyboardEvent) => {
      if ((e.metaKey || e.ctrlKey) && e.key.toLowerCase() === "k") {
        e.preventDefault();
        const input = document.getElementById("global-search") as HTMLInputElement | null;
        input?.focus();
        input?.select();
      }
      if (
        e.key === "/" &&
        !(e.target instanceof HTMLInputElement) &&
        !(e.target instanceof HTMLTextAreaElement) &&
        !(e.target instanceof HTMLSelectElement) &&
        !(e.target instanceof HTMLElement && e.target.isContentEditable)
      ) {
        e.preventDefault();
        document.getElementById("global-search")?.focus();
      }
      if (e.key === "Escape") setDialog(null);
    };
    window.addEventListener("keydown", onKey);
    return () => window.removeEventListener("keydown", onKey);
  }, []);

  const toggleSaved = useCallback(
    (noticeId: string) => {
      setSaved((prev) => {
        const has = prev.includes(noticeId);
        showToast(has ? "Removed from saved" : "Saved to your personal desk");
        if (!has) playStamp();
        return has ? prev.filter((id) => id !== noticeId) : [...prev, noticeId];
      });
    },
    [showToast],
  );

  const saveProfile = useCallback((p: CandidateProfile | null) => {
    setProfile(p);
    if (p) playChime();
  }, []);

  const saveReminder = useCallback(
    (r: Reminder) => {
      setReminders((prev) => [
        r,
        ...prev.filter((x) => !(x.noticeId === r.noticeId && x.date === r.date)),
      ]);
      showToast(
        `Reminder armed ${r.daysBefore === 1 ? "1 day" : `${r.daysBefore} days`} before the deadline`,
      );
      playStamp();
    },
    [showToast],
  );

  const removeReminder = useCallback(
    (noticeId: string, date: string) => {
      setReminders((prev) =>
        prev.filter((x) => !(x.noticeId === noticeId && x.date === date)),
      );
      showToast("Reminder removed");
    },
    [showToast],
  );

  const toggleWatch = useCallback(
    (familyId: string) => {
      setWatched((prev) => {
        const has = prev.includes(familyId);
        showToast(has ? "Stopped watching this exam" : "Watching this exam");
        if (!has) playTick();
        return has
          ? prev.filter((x) => x !== familyId)
          : Array.from(new Set([...prev, familyId]));
      });
    },
    [showToast],
  );

  const toggleSource = useCallback((id: string, enabled: boolean) => {
    setSourceOverrides((prev) => ({ ...prev, [id]: enabled }));
  }, []);

  const openReminder = useCallback((m: Milestone | ReminderTarget) => {
    const target: ReminderTarget =
      "when" in m
        ? m
        : {
            noticeId: m.id,
            familyId: m.family,
            title: m.title,
            when: `${fmtTargetDate(m.date)} (${m.orgLine.split(" · ")[1] || "Deadline"})`,
            date: m.date,
            days: m.daysLeft >= 10 ? 10 : Math.max(1, m.daysLeft),
          };
    setReminderTarget(target);
    setDialog("reminder");
  }, []);

  const signIn = useCallback(
    (next: Account) => {
      setAccount(next);
      setProfile((prev) => (prev ? prev : null));
      showToast(`Welcome, ${next.name.split(" ")[0] || "aspirant"} - your desk is ready`);
      playChime();
    },
    [showToast],
  );

  const signOut = useCallback(() => {
    setAccount(null);
    showToast("Signed out. Your local desk is still on this device.");
  }, [showToast]);

  const backupBundle = useMemo(
    () => ({ version: 1, exportedAt: new Date().toISOString(), account, profile, saved, reminders, watched }),
    [account, profile, saved, reminders, watched],
  );

  const syncCode = useMemo(() => {
    try {
      return btoa(encodeURIComponent(JSON.stringify(backupBundle)));
    } catch {
      return "";
    }
  }, [backupBundle]);

  const restoreSyncCode = useCallback(
    (code: string) => {
      try {
        const raw = decodeURIComponent(atob(code.trim()));
        const data = JSON.parse(raw) as {
          account?: Account | null;
          profile?: CandidateProfile | null;
          saved?: string[];
          reminders?: Reminder[];
          watched?: string[];
        };
        if (!data || typeof data !== "object") return false;
        if (data.account && typeof data.account === "object") {
          const pic =
            typeof data.account.picture === "string" && data.account.picture.startsWith("https://")
              ? data.account.picture
              : undefined;
          const provider = data.account.provider === "google" ? "google" : "device";
          setAccount({ ...data.account, picture: pic, provider });
        }
        if (data.profile !== undefined) setProfile(data.profile);
        if (Array.isArray(data.saved)) setSaved(data.saved);
        if (Array.isArray(data.reminders)) setReminders(data.reminders);
        if (Array.isArray(data.watched)) setWatched(data.watched);
        showToast("Desk restored - saved items, reminders and slip are back");
        playChime();
        return true;
      } catch {
        showToast("That sync code could not be read. Paste the full code and try again.");
        return false;
      }
    },
    [showToast],
  );

  const downloadBackup = useCallback(() => {
    downloadText(
      `jobdedo-backup-${new Date().toISOString().slice(0, 10)}.json`,
      JSON.stringify(backupBundle, null, 2),
      "application/json",
    );
    showToast("Backup downloaded - keep it private");
  }, [backupBundle, showToast]);

  const importBackup = useCallback(
    async (file: File) => {
      try {
        const text = await file.text();
        return restoreSyncCode(btoa(encodeURIComponent(text)));
      } catch {
        showToast("That backup file could not be read.");
        return false;
      }
    },
    [restoreSyncCode, showToast],
  );

  const resetDevice = useCallback(() => {
    setSaved([]);
    setReminders([]);
    setWatched([]);
    setProfile(null);
    setAccount(null);
    setSourceOverrides({});
    showToast("This device's JobDedo data has been cleared");
  }, [showToast]);

  const toggleSound = useCallback(() => {
    const next = !isSoundOn();
    setSoundOn(next);
    setSoundState(next);
    if (next) playChime();
  }, []);

  const value = useMemo<AppContextValue>(
    () => ({
      route,
      navigate,
      theme,
      toggleTheme: () => setTheme((t) => (t === "day" ? "night" : "day")),
      saved,
      toggleSaved,
      isSaved: (id: string) => saved.includes(id),
      profile,
      saveProfile,
      reminders,
      saveReminder,
      removeReminder,
      watched,
      toggleWatch,
      sourceOverrides,
      toggleSource,
      dialog,
      openDialog: (d: Dialog) => setDialog(d),
      closeDialog: () => setDialog(null),
      reminderTarget,
      openReminder,
      toast,
      showToast,
      account,
      signIn,
      signOut,
      syncCode,
      restoreSyncCode,
      downloadBackup,
      importBackup,
      resetDevice,
      soundOn,
      toggleSound,
    }),
    [
      route,
      navigate,
      theme,
      saved,
      toggleSaved,
      profile,
      saveProfile,
      reminders,
      saveReminder,
      removeReminder,
      watched,
      toggleWatch,
      sourceOverrides,
      toggleSource,
      dialog,
      reminderTarget,
      openReminder,
      toast,
      showToast,
      account,
      signIn,
      signOut,
      syncCode,
      restoreSyncCode,
      downloadBackup,
      importBackup,
      resetDevice,
      soundOn,
      toggleSound,
    ],
  );

  return <AppContext.Provider value={value}>{children}</AppContext.Provider>;
}

function fmtTargetDate(iso: string): string {
  if (!iso) return "Deadline";
  return new Date(`${iso}T00:00:00+05:30`).toLocaleDateString("en-IN", {
    day: "numeric",
    month: "short",
    year: "numeric",
    timeZone: "Asia/Kolkata",
  });
}

export function useApp(): AppContextValue {
  const ctx = useContext(AppContext);
  if (!ctx) throw new Error("useApp must be used inside AppProvider");
  return ctx;
}
