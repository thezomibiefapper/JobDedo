import { useEffect, useState } from "react";
import { Icon, type IconName } from "./Icon";
import { SearchBar } from "./SearchBar";
import { useApp } from "../lib/store";
import { playClick, playPaperFlip } from "../lib/sound";
import { SOURCES, useCuratedData } from "../lib/data";
import { FreshnessChip } from "./Fresh";

const navItems: { path: string; label: string; icon: IconName; title?: string }[] = [
  { path: "/", label: "Board", icon: "home" },
  { path: "/eligibility", label: "Eligibility", icon: "target" },
  { path: "/calendar", label: "Calendar", icon: "calendar" },
  { path: "/career", label: "Career Compass", icon: "compass" },
  { path: "/ask-ai", label: "Ask AI", icon: "sparkles", title: "Temporarily under maintenance" },
  { path: "/saved", label: "Saved", icon: "bookmark" },
  { path: "/sources", label: "News Feed", icon: "list" },
];

export function Brand({ compact = false }: { compact?: boolean }) {
  return (
    <a className="brand" href="#/" aria-label="JobDedo home">
      <span className="brand-sticker">
        <img
          className="brand-img"
          src="/static/img/jobdedo-mark.svg"
          alt=""
          width={42}
          height={42}
          loading="eager"
          decoding="sync"
          fetchPriority="high"
        />
      </span>
      <span className="brand-word">
        <span className="brand-job">Job</span>
        <span className="brand-dedo">Dedo</span>
      </span>
      {!compact && <span className="brand-beta">BETA</span>}
    </a>
  );
}

export function Topbar() {
  const app = useApp();
  const path = app.route.path;
  const [compact, setCompact] = useState(false);
  const [scrollPct, setScrollPct] = useState(0);
  const [searchExpanded, setSearchExpanded] = useState(false);

  useEffect(() => {
    const onScroll = () => {
      setCompact(window.scrollY > 70);
      const max = document.documentElement.scrollHeight - window.innerHeight;
      setScrollPct(max > 0 ? Math.min(100, Math.max(0, (window.scrollY / max) * 100)) : 0);
    };
    onScroll();
    window.addEventListener("scroll", onScroll, { passive: true });
    return () => window.removeEventListener("scroll", onScroll);
  }, []);
  const isActive = (item: string) => {
    if (item === "/") {
      return ["/", "/notice", "/exam", "/search"].some((p) => path === p || path.startsWith(`${p}/`));
    }
    return path === item || path.startsWith(`${item}/`);
  };
  const displayName = app.account?.name || app.profile?.name || "";
  const initials = displayName
    ? displayName
        .split(" ")
        .map((x) => x[0])
        .join("")
        .slice(0, 2)
        .toUpperCase()
    : "";
  const avatar = app.account?.picture;

  return (
    <header
      className={`topbar ${compact ? "is-compact" : ""} ${searchExpanded ? "is-expanded" : ""}`}
    >
      <div className="topbar-main">
        <div className="brand-group">
          <Brand />
          <span className="brand-tag">
            <span className="live-dot" /> Exam Hall Notice Board · India
          </span>
        </div>

        <div className="topbar-search-slot">
          <SearchBar />
        </div>

        <div className="topbar-actions">
          <button
            type="button"
            className="icon-btn compact-search-btn"
            aria-label={searchExpanded ? "Close search" : "Search JobDedo"}
            aria-pressed={searchExpanded}
            onClick={() => {
              setSearchExpanded((v) => !v);
              window.setTimeout(() => document.getElementById("global-search")?.focus(), 80);
            }}
          >
            <Icon name={searchExpanded ? "close" : "search"} size={19} />
          </button>
          <button
            type="button"
            id="sound-toggle"
            className={`icon-btn sound-btn ${app.soundOn ? "is-on" : ""}`}
            aria-pressed={app.soundOn}
            aria-label={app.soundOn ? "Turn interface sounds off" : "Turn subtle interface sounds on"}
            title={app.soundOn ? "Sounds on · click to mute" : "Sounds off · click for subtle tap sounds"}
            onClick={app.toggleSound}
          >
            <Icon name={app.soundOn ? "sound" : "mute"} size={19} />
          </button>
          <button
            type="button"
            id="theme-toggle"
            className="icon-btn"
            aria-pressed={app.theme === "night"}
            aria-label={app.theme === "night" ? "Switch to day paper" : "Night before lamp"}
            title={app.theme === "night" ? "Day paper" : "Night lamp"}
            onClick={() => {
              playClick();
              app.toggleTheme();
            }}
          >
            <Icon name={app.theme === "night" ? "sun" : "moon"} size={20} />
          </button>
          <span className="topbar-rule" aria-hidden="true" />
          <button
            type="button"
            className={`signin-trigger ${app.account ? "is-connected" : ""}`}
            aria-label={app.account ? "Your JobDedo account" : "Sign in to JobDedo"}
            title={app.account ? "Your desk" : "Sign in · save, filter & sync"}
            onClick={() => {
              playPaperFlip();
              app.openDialog("account");
            }}
          >
            {app.account ? (
              <span className="account-avatar" aria-hidden="true">
                {avatar ? <img src={avatar} alt="" referrerPolicy="no-referrer" /> : <span>{initials || "ME"}</span>}
                <i className="account-verified-dot" />
              </span>
            ) : (
              <span className="signin-avatar" aria-hidden="true">
                <Icon name="user" size={17} />
              </span>
            )}
            <span className="signin-label">
              {app.account ? displayName.split(" ")[0] || "My desk" : "Sign in"}
            </span>
          </button>
        </div>
      </div>

      <nav className="tabbar" aria-label="Primary">
        {navItems.map((item) => (
          <a
            key={item.path}
            className={`tabbar-link ${item.path === "/career" ? "tabbar-feature" : ""}`}
            href={`#${item.path}`}
            title={item.title}
            aria-current={isActive(item.path) ? "page" : undefined}
            onClick={() => playPaperFlip()}
          >
            <Icon name={item.icon} size={17} />
            <span>{item.label}</span>
            {item.path === "/sources" && <sup className="nav-new-blink">NEW</sup>}
            {item.path === "/career" && <em className="nav-new">NEW</em>}
            {item.path === "/saved" && app.saved.length > 0 && (
              <em className="nav-count">{app.saved.length}</em>
            )}
          </a>
        ))}
      </nav>
      <div className="neon-scroll-ribbon" aria-hidden="true">
        <div className="neon-ribbon-fill" style={{ width: `${scrollPct}%` }} />
        <span
          className="neon-ribbon-sparkle"
          style={{ left: `clamp(10px, ${scrollPct}%, calc(100% - 14px))` }}
        >
          <svg viewBox="0 0 24 24" width="18" height="18" fill="none">
            <path
              d="M12 2L14.4 9.6L22 12L14.4 14.4L12 22L9.6 14.4L2 12L9.6 9.6L12 2Z"
              fill="currentColor"
            />
          </svg>
        </span>
      </div>
    </header>
  );
}

export function BottomNav() {
  const app = useApp();
  const path = app.route.path;
  const items: { path: string; label: string; icon: IconName; action?: () => void; badge?: number }[] = [
    { path: "/", label: "Home", icon: "home" },
    { path: "/calendar", label: "Calendar", icon: "calendar" },
    { path: "/career", label: "Compass", icon: "compass" },
    { path: "/saved", label: "Saved", icon: "bookmark", badge: app.saved.length },
    { path: "/account", label: app.account ? "You" : "Sign in", icon: "user", action: () => app.openDialog("account") },
  ];
  const active = (itemPath: string) =>
    itemPath === "/" ? path === "/" || path.startsWith("/notice") || path.startsWith("/exam") : path === itemPath;

  return (
    <nav className="bottom-nav" aria-label="Mobile primary">
      {items.map((item) => {
        const inner = (
          <>
            <span className="bn-icon">
              <Icon name={item.icon} size={20} />
              {item.badge ? <i className="bn-badge">{item.badge > 9 ? "9+" : item.badge}</i> : null}
            </span>
            <span>{item.label}</span>
          </>
        );
        return item.action ? (
          <button
            key={item.label}
            type="button"
            className={`bn-link ${item.path === "/account" && app.account ? "is-account" : ""}`}
            onClick={item.action}
          >
            {inner}
          </button>
        ) : (
          <a
            key={item.path}
            href={`#${item.path}`}
            className={`bn-link ${active(item.path) ? "active" : ""} ${
              item.path === "/career" ? "bn-feature" : ""
            }`}
            aria-current={active(item.path) ? "page" : undefined}
          >
            {inner}
          </a>
        );
      })}
    </nav>
  );
}

export function Footer() {
  const app = useApp();
  const curated = useCuratedData();
  const enabled = SOURCES.filter((s) => s.enabled).length;
  return (
    <footer className="site-footer">
      <div className="footer-inner">
        <div className="footer-brand-col">
          <Brand compact />
          <p>
            Checked daily · {enabled || SOURCES.length} sources · {curated.milestones.length} upcoming dates · no ads
            <br />
            <small>
              We link to official notices. Always confirm dates on the conducting body&apos;s
              website.
            </small>
          </p>
          <button type="button" className="footer-account-cta" onClick={() => app.openDialog("account")}>
            <Icon name="user" size={13} />
            {app.account ? `${app.account.name} · sync desk` : "Sign in · save & sync your desk"}
          </button>
          <span className="footer-pledge">
            <Icon name="lock" size={13} /> No phone, no OTP · your slip stays yours.
          </span>
        </div>
        <div className="footer-cols">
          <div>
            <h4>The board</h4>
            <a href="#/">All deadlines</a>
            <a href="#/search">Search {curated.families.length} boards</a>
            <a href="#/calendar">Calendar (.ics)</a>
            <a href="#/sources">Sources</a>
            <a href="#/status">Status</a>
          </div>
          <div>
            <h4>What next</h4>
            <a href="#/career">Career Compass</a>
            <a href="#/career?view=degrees">IGNOU / DUSOL / NIOS</a>
            <a href="#/career?view=skills">Free skills</a>
            <a href="#/eligibility">Eligibility engine</a>
            <a href="#/eligibility?tab=overlap">Syllabus overlap</a>
            <a href="#/saved">Saved desk</a>
          </div>
          <div>
            <h4>Small print</h4>
            <a href="#/privacy">Privacy (DPDP)</a>
            <a href="#/terms">Terms</a>
            <a href="#/about">About &amp; AI policy</a>
            <a href="#/opt-out">Publisher opt-out</a>
            <a href="#/status">Telemetry</a>
          </div>
        </div>
      </div>
      <div className="footer-baseline">
        <span>© {curated.todayIso.slice(0, 4)} JobDedo · Not affiliated with any recruiting body or university.</span>
        <span className="mono">
          {Object.keys(curated.notices).length} official notices · 36 States/UTs · ₹0 server bill
        </span>
        <FreshnessChip />
      </div>
    </footer>
  );
}

export function ScrollPencil() {
  const [progress, setProgress] = useState(0);
  useEffect(() => {
    const onScroll = () => {
      const max = document.documentElement.scrollHeight - window.innerHeight;
      setProgress(max > 0 ? Math.min(100, (window.scrollY / max) * 100) : 0);
    };
    onScroll();
    window.addEventListener("scroll", onScroll, { passive: true });
    return () => window.removeEventListener("scroll", onScroll);
  }, []);
  return <div className="pencil-progress" style={{ height: `${progress}%` }} aria-hidden="true" />;
}
