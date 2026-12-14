import type { ReactNode, SVGProps } from "react";

export type IconName =
  | "home"
  | "target"
  | "calendar"
  | "list"
  | "search"
  | "moon"
  | "sun"
  | "user"
  | "bookmark"
  | "external"
  | "bell"
  | "download"
  | "close"
  | "check"
  | "chevron"
  | "filter"
  | "arrow"
  | "spark"
  | "lock"
  | "clock"
  | "stamp"
  | "grid"
  | "compass"
  | "sound"
  | "mute"
  | "copy"
  | "logout"
  | "refresh"
  | "route"
  | "wallet"
  | "shield"
  | "sparkles"
  | "google";

const shapes: Record<IconName, ReactNode> = {
  home: (
    <>
      <path d="M3 10.5 12 3l9 7.5" />
      <path d="M5.5 9.5V21h13V9.5" />
    </>
  ),
  target: (
    <>
      <circle cx="12" cy="12" r="8.5" />
      <circle cx="12" cy="12" r="3.5" />
      <path d="M12 1.5v3M12 19.5v3M1.5 12h3M19.5 12h3" />
    </>
  ),
  calendar: (
    <>
      <rect x="3.5" y="5" width="17" height="16" rx="2.5" />
      <path d="M3.5 10h17M8 3v4M16 3v4" />
    </>
  ),
  list: <path d="M4 5.5h16M4 12h16M4 18.5h10" />,
  search: (
    <>
      <circle cx="11" cy="11" r="7" />
      <path d="M16.5 16.5 21 21" />
    </>
  ),
  moon: <path d="M20 14.5A8.5 8.5 0 0 1 9.5 4a8.5 8.5 0 1 0 10.5 10.5Z" />,
  sun: (
    <>
      <circle cx="12" cy="12" r="4" />
      <path d="M12 2v2M12 20v2M4.9 4.9l1.4 1.4M17.7 17.7l1.4 1.4M2 12h2M20 12h2M4.9 19.1l1.4-1.4M17.7 6.3l1.4-1.4" />
    </>
  ),
  user: (
    <>
      <circle cx="12" cy="9.5" r="3.4" />
      <path d="M5 20a7 7 0 0 1 14 0" />
    </>
  ),
  bookmark: <path d="M6 3.5h12v17L12 16l-6 4.5Z" />,
  external: (
    <>
      <path d="M14 4h6v6M20 4l-9 9" />
      <path d="M18.5 13.5V20H4V5.5h6.5" />
    </>
  ),
  bell: (
    <>
      <path d="M6 9a6 6 0 0 1 12 0c0 5 2 6 2 6H4s2-1 2-6Z" />
      <path d="M10 19a2 2 0 0 0 4 0" />
    </>
  ),
  download: (
    <>
      <path d="M12 3v12M7 10.5 12 15l5-4.5" />
      <path d="M4.5 20.5h15" />
    </>
  ),
  close: <path d="M5 5l14 14M19 5 5 19" />,
  check: <path d="M4.5 12.5 9.5 18 20 6" />,
  chevron: <path d="m8 5 7 7-7 7" />,
  filter: (
    <>
      <path d="M3.5 6h17M6.5 12h11M10 18h4" />
    </>
  ),
  arrow: <path d="M4 12h15M13 5.5 19.5 12 13 18.5" />,
  spark: (
    <path d="M12 2.5c.8 5 2.7 7 7.5 7.5-4.8.6-6.7 2.6-7.5 7.5-.8-4.9-2.7-6.9-7.5-7.5 4.8-.5 6.7-2.5 7.5-7.5ZM19 16.5c.35 2 1.1 2.8 3 3-1.9.35-2.65 1.1-3 3-.35-1.9-1.1-2.65-3-3 1.9-.2 2.65-1 3-3Z" />
  ),
  lock: (
    <>
      <rect x="4.5" y="10" width="15" height="10.5" rx="2" />
      <path d="M8 10V7.5a4 4 0 0 1 8 0V10" />
    </>
  ),
  clock: (
    <>
      <circle cx="12" cy="12" r="8.5" />
      <path d="M12 7v5.2l3.5 2" />
    </>
  ),
  stamp: (
    <>
      <path d="M5 20.5h14M7 17h10l-1-4H8l-1 4Z" />
      <path d="M10 13V8a2 2 0 1 1 4 0v5" />
    </>
  ),
  grid: (
    <>
      <rect x="3.5" y="3.5" width="7" height="7" rx="1" />
      <rect x="13.5" y="3.5" width="7" height="7" rx="1" />
      <rect x="3.5" y="13.5" width="7" height="7" rx="1" />
      <rect x="13.5" y="13.5" width="7" height="7" rx="1" />
    </>
  ),
  compass: (
    <>
      <circle cx="12" cy="12" r="9" />
      <path d="m15.5 8.5-2.2 5-5 2.2 2.2-5Z" />
      <circle cx="12" cy="12" r="1.1" />
    </>
  ),
  sound: (
    <>
      <path d="M4 9.5v5h3.5L13 19V5L7.5 9.5Z" />
      <path d="M16.5 8.5a5 5 0 0 1 0 7M19.5 6a8.5 8.5 0 0 1 0 12" />
    </>
  ),
  mute: (
    <>
      <path d="M4 9.5v5h3.5L13 19V5L7.5 9.5Z" />
      <path d="m16.5 9.5 5 5M21.5 9.5l-5 5" />
    </>
  ),
  copy: (
    <>
      <rect x="8.5" y="8.5" width="11" height="12" rx="2" />
      <path d="M15.5 8.5V5.5a2 2 0 0 0-2-2h-8a2 2 0 0 0-2 2v9a2 2 0 0 0 2 2h2" />
    </>
  ),
  logout: (
    <>
      <path d="M14 4.5H6.5a2 2 0 0 0-2 2v11a2 2 0 0 0 2 2H14" />
      <path d="M17 8.5 20.5 12 17 15.5M10 12h10.5" />
    </>
  ),
  refresh: (
    <>
      <path d="M20 6.5V11h-4.5" />
      <path d="M19.2 11a7.5 7.5 0 1 0 .9 4.5" />
    </>
  ),
  route: (
    <>
      <circle cx="6" cy="18.5" r="2.5" />
      <circle cx="18" cy="5.5" r="2.5" />
      <path d="M8.5 18.5h5a4 4 0 0 0 0-8h-3a4 4 0 0 1 0-8h2" />
    </>
  ),
  wallet: (
    <>
      <path d="M4 7.5A2.5 2.5 0 0 1 6.5 5H19a1 1 0 0 1 1 1v13H6.5A2.5 2.5 0 0 1 4 16.5Z" />
      <path d="M4 7.5h14M16 12h4M15.5 12v3H20" />
    </>
  ),
  shield: (
    <path d="M12 3 5 6v5.5c0 4.2 2.8 7.5 7 9.5 4.2-2 7-5.3 7-9.5V6Z" />
  ),
  sparkles: (
    <>
      <path d="M12 3.5c.6 4 2 5.4 6 6-4 .6-5.4 2-6 6-.6-4-2-5.4-6-6 4-.6 5.4-2 6-6Z" />
      <path d="M19 15.5c.3 1.8 1 2.4 2.7 2.7-1.8.3-2.4 1-2.7 2.8-.3-1.8-1-2.5-2.8-2.8 1.8-.3 2.5-.9 2.8-2.7Z" />
    </>
  ),
  google: (
    <>
      <path d="M21 12.2c0-.7-.06-1.4-.17-2H12v3.9h5a4.3 4.3 0 0 1-1.85 2.8v2.3h3a9 9 0 0 0 2.85-7Z" />
      <path d="M12 21.2a8.8 8.8 0 0 0 6.1-2.1l-3-2.3a5.5 5.5 0 0 1-8.2-2.9H3.8v2.4A9.2 9.2 0 0 0 12 21.2Z" />
      <path d="M6.9 13.9a5.5 5.5 0 0 1 0-3.5V8H3.8a9.2 9.2 0 0 0 0 8.3Z" />
      <path d="M12 6.1a5 5 0 0 1 3.5 1.4l2.6-2.6A8.8 8.8 0 0 0 12 2.8 9.2 9.2 0 0 0 3.8 8L6.9 10a5.5 5.5 0 0 1 5.1-3.9Z" />
    </>
  ),
};

type IconProps = SVGProps<SVGSVGElement> & {
  name: IconName;
  size?: number;
};

export function Icon({ name, size = 18, ...rest }: IconProps) {
  return (
    <svg
      viewBox="0 0 24 24"
      width={size}
      height={size}
      fill="none"
      stroke="currentColor"
      strokeWidth={1.8}
      strokeLinecap="round"
      strokeLinejoin="round"
      aria-hidden="true"
      focusable="false"
      {...rest}
    >
      {shapes[name]}
    </svg>
  );
}
