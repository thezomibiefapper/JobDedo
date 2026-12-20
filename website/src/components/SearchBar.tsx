import { useEffect, useMemo, useRef, useState } from "react";
import { Icon } from "./Icon";
import { useApp } from "../lib/store";
import {
  SOURCES,
  emblemForFamily,
  fmtDate,
  useCuratedData,
  type Family,
  type Notice,
} from "../lib/data";
import { PATHWAYS } from "../lib/career";

type Hit = {
  id: string;
  title: string;
  meta: string;
  path: string;
  group: string;
  icon: React.ReactNode;
  badge?: string;
};

function getPages(milestoneCount: number, sourceCount: number) {
  return [
    { title: "Verified deadline board", meta: `${milestoneCount} official milestones`, path: "/", group: "Pages" },
    { title: "Career Compass - what next?", meta: "Degrees, open schooling & free skills", path: "/career", group: "Pages" },
    { title: "Eligibility & overlap radar", meta: "Candidate slip, DOB & category", path: "/eligibility", group: "Pages" },
    { title: "Calendar & .ics export", meta: "Month grid + saved filter", path: "/calendar", group: "Pages" },
    { title: "Saved desk", meta: "Your bookmarks & reminders", path: "/saved", group: "Pages" },
    { title: "Ask AI (Under maintenance)", meta: "Temporarily paused - use Career Compass", path: "/ask-ai", group: "Pages" },
    { title: "News Feed & sources", meta: `Daily updates & ${sourceCount} portals`, path: "/sources", group: "Pages" },
  ];
}

function buildHits(
  query: string,
  allFamilies: Family[],
  allNotices: Record<string, Notice>,
  milestoneCount: number,
  sourceCount: number,
): Hit[] {
  const pagesList = getPages(milestoneCount, sourceCount);
  const q = query.trim().toLowerCase();
  if (!q) {
    return [
      ...pagesList.slice(0, 4).map((p) => ({
        id: p.path,
        title: p.title,
        meta: p.meta,
        path: p.path,
        group: p.group,
        icon: <Icon name="arrow" size={16} />,
      })),
      {
        id: "ask-career",
        title: "Ask the free Career Compass",
        meta: "What can I do with my qualification?",
        path: "/career",
        group: "Start here",
        icon: <Icon name="compass" size={16} />,
        badge: "NEW",
      },
    ];
  }

  const families = allFamilies.filter(
    (f) =>
      f.name.toLowerCase().includes(q) ||
      f.org_abbr.toLowerCase().includes(q) ||
      f.id.toLowerCase().includes(q) ||
      (f.description || "").toLowerCase().includes(q) ||
      f.sector.replace(/_/g, " ").includes(q),
  )
    .slice(0, 5)
    .map((f) => ({
      id: `f-${f.id}`,
      title: f.name,
      meta: `${f.org_abbr} · ${f.sector.replace(/_/g, " ")} · ${
        f.next_date ? `next ${fmtDate(f.next_date)}` : "watchlist"
      }`,
      path: `/exam/${f.id}`,
      group: "Boards",
      icon: <img src={emblemForFamily(f.id, f.sector)} alt="" className="search-hit-emblem" />,
      badge: f.notice_count ? "official" : undefined,
    }));

  const notices = Object.values(allNotices)
    .filter(
      (n) =>
        n.title.toLowerCase().includes(q) ||
        n.org.toLowerCase().includes(q) ||
        n.qualification?.toLowerCase().includes(q) ||
        n.slug.toLowerCase().includes(q),
    )
    .slice(0, 4)
    .map((n) => ({
      id: `n-${n.slug}`,
      title: n.title,
      meta: `${n.org} · ${n.qualification || "see notice"} · official notice`,
      path: `/notice/${n.slug}`,
      group: "Notices",
      icon: <Icon name="stamp" size={16} />,
    }));

  const pathways = PATHWAYS.filter(
    (p) =>
      p.title.toLowerCase().includes(q) ||
      p.provider.toLowerCase().includes(q) ||
      p.providerShort.toLowerCase().includes(q) ||
      p.tags.some((t) => t.toLowerCase().includes(q)) ||
      p.category.includes(q),
  )
    .slice(0, 4)
    .map((p) => ({
      id: `p-${p.id}`,
      title: p.title,
      meta: `${p.providerShort} · ${p.modes.join(" / ")} · ${p.cost.split(";")[0]}`,
      path: `/career?focus=${p.id}`,
      group: "Career options",
      icon: <Icon name="compass" size={16} />,
      badge: p.costClass === "free" ? "FREE" : "official",
    }));

  const pages = pagesList.filter(
    (p) =>
      p.title.toLowerCase().includes(q) ||
      p.meta.toLowerCase().includes(q) ||
      p.group.toLowerCase().includes(q),
  ).map((p) => ({
    id: p.path,
    title: p.title,
    meta: p.meta,
    path: p.path,
    group: "Pages",
    icon: <Icon name="arrow" size={16} />,
  }));

  const careers =
    /what|career|next|after|degree|ignou|dusol|nios|job|course|study|option/.test(q) &&
    !pathways.length
      ? [
          {
            id: "career-ask",
            title: `Ask Career Compass about “${query.trim()}”`,
            meta: "Free plan · verified official options",
            path: `/career?q=${encodeURIComponent(query.trim())}`,
            group: "Career options",
            icon: <Icon name="compass" size={16} />,
          },
        ]
      : [];

  return [...families, ...notices, ...pathways, ...careers, ...pages];
}

export function SearchBar({ onNavigate }: { onNavigate?: () => void }) {
  const app = useApp();
  const curated = useCuratedData();
  const [query, setQuery] = useState("");
  const [open, setOpen] = useState(false);
  const [active, setActive] = useState(0);
  const wrapRef = useRef<HTMLDivElement>(null);
  const inputRef = useRef<HTMLInputElement>(null);
  const hits = useMemo(
    () =>
      buildHits(
        query,
        curated.families,
        curated.notices,
        curated.milestones.length,
        SOURCES.length,
      ),
    [query, curated.families, curated.notices, curated.milestones.length],
  );
  const grouped = useMemo(() => {
    const map = new Map<string, Hit[]>();
    hits.forEach((h) => {
      const list = map.get(h.group) || [];
      list.push(h);
      map.set(h.group, list);
    });
    return Array.from(map.entries());
  }, [hits]);

  useEffect(() => {
    const onDoc = (e: MouseEvent) => {
      if (wrapRef.current && !wrapRef.current.contains(e.target as Node)) setOpen(false);
    };
    document.addEventListener("mousedown", onDoc);
    return () => document.removeEventListener("mousedown", onDoc);
  }, []);

  const go = (path: string) => {
    setOpen(false);
    setQuery("");
    onNavigate?.();
    app.navigate(path);
  };

  const submit = (e: React.FormEvent) => {
    e.preventDefault();
    if (hits[active]) {
      go(hits[active].path);
      return;
    }
    if (query.trim()) go(`/search?q=${encodeURIComponent(query.trim())}`);
  };

  return (
    <div className={`global-search ${open ? "is-open" : ""}`} ref={wrapRef}>
      <form onSubmit={submit} role="search" className="global-search-form">
        <Icon name="search" size={18} />
        <input
          ref={inputRef}
          id="global-search"
          type="search"
          value={query}
          placeholder={`Search ${curated.families.length} boards, notices, IGNOU / DUSOL routes…`}
          aria-label="Search exams, notices, career routes and pages"
          aria-expanded={open}
          aria-controls="global-search-results"
          autoComplete="off"
          onFocus={() => setOpen(true)}
          onChange={(e) => {
            setQuery(e.target.value);
            setActive(0);
            setOpen(true);
          }}
          onKeyDown={(e) => {
            if (e.key === "ArrowDown") {
              e.preventDefault();
              setActive((a) => Math.min(a + 1, hits.length - 1));
            }
            if (e.key === "ArrowUp") {
              e.preventDefault();
              setActive((a) => Math.max(a - 1, 0));
            }
            if (e.key === "Escape") setOpen(false);
          }}
        />
        {query ? (
          <button
            type="button"
            className="gs-clear"
            onClick={() => {
              setQuery("");
              inputRef.current?.focus();
            }}
            aria-label="Clear search"
          >
            <Icon name="close" size={14} />
          </button>
        ) : (
          <kbd className="gs-kbd">⌘K</kbd>
        )}
      </form>

      {open && (
        <div className="global-search-panel" id="global-search-results" role="listbox">
          <div className="gs-panel-head">
            <span className="counter-mono">
              {query ? `${hits.length} results for “${query}”` : "Jump to anything"}
            </span>
            <button type="button" className="gs-close" onClick={() => setOpen(false)}>
              Esc
            </button>
          </div>
          {hits.length === 0 ? (
            <div className="gs-empty">
              <Icon name="compass" size={22} />
              <p>
                No board called “{query}”. Try an acronym (SSC, GATE), a state, or a degree route.
              </p>
              <button
                type="button"
                className="btn-secondary btn-sm"
                onClick={() => go(`/career?q=${encodeURIComponent(query)}`)}
              >
                Ask Career Compass instead <Icon name="arrow" size={13} />
              </button>
            </div>
          ) : (
            <div className="gs-groups">
              {grouped.map(([group, items]) => (
                <div className="gs-group" key={group}>
                  <div className="gs-group-label">{group}</div>
                  {items.map((h) => {
                    const index = hits.findIndex((x) => x.id === h.id);
                    return (
                      <button
                        key={`${group}-${h.id}`}
                        type="button"
                        role="option"
                        aria-selected={index === active}
                        className={`gs-hit ${index === active ? "active" : ""}`}
                        onMouseEnter={() => setActive(index)}
                        onClick={() => go(h.path)}
                      >
                        <span className="gs-hit-icon">{h.icon}</span>
                        <span className="gs-hit-main">
                          <strong>{h.title}</strong>
                          <small>{h.meta}</small>
                        </span>
                        {h.badge && <span className="gs-hit-badge">{h.badge}</span>}
                        <Icon name="chevron" size={13} />
                      </button>
                    );
                  })}
                </div>
              ))}
            </div>
          )}
          <div className="gs-panel-foot">
            <span>
              <kbd>↑</kbd> <kbd>↓</kbd> move
            </span>
            <span>
              <kbd>↵</kbd> open
            </span>
            {query && (
              <button type="button" className="gs-all" onClick={() => go(`/search?q=${encodeURIComponent(query)}`)}>
                See all results <Icon name="arrow" size={12} />
              </button>
            )}
          </div>
        </div>
      )}
    </div>
  );
}
