/* Original JobDedo brand emblem with subtle ambient motion.
   Respects prefers-reduced-motion. */

import { useEffect, useRef, useState } from "react";

export function Mascot({ badge = "" }: { badge?: string }) {
  const frameRef = useRef<HTMLDivElement>(null);
  const [tilt, setTilt] = useState({ x: 0, y: 0 });
  const motionRef = useRef(true);

  useEffect(() => {
    const media = window.matchMedia("(prefers-reduced-motion: reduce)");
    motionRef.current = !media.matches;
    const onChange = () => {
      motionRef.current = !media.matches;
    };
    media.addEventListener("change", onChange);
    return () => {
      media.removeEventListener("change", onChange);
    };
  }, []);

  const onPointerMove = (e: React.PointerEvent<HTMLDivElement>) => {
    if (!motionRef.current || e.pointerType === "touch") return;
    const rect = frameRef.current?.getBoundingClientRect();
    if (!rect) return;
    const nx = (e.clientX - rect.left) / rect.width - 0.5;
    const ny = (e.clientY - rect.top) / rect.height - 0.5;
    setTilt({ x: Math.max(-1, Math.min(1, nx * 2)), y: Math.max(-1, Math.min(1, ny * 2)) });
  };

  const onPointerLeave = () => setTilt({ x: 0, y: 0 });

  return (
    <div
      className="hero-frame mascot-stage"
      aria-hidden="true"
      ref={frameRef}
      onPointerMove={onPointerMove}
      onPointerLeave={onPointerLeave}
    >
      <span className="mascot-halo" />
      <span className="mascot-glow" />

      {/* Motion 1 + 2 + 3: the single portrait breathes, sways and leans. */}
      <div
        className="mascot-lean"
        style={{
          transform: `rotateX(${(-tilt.y * 3.2).toFixed(2)}deg) rotateY(${(tilt.x * 4.2).toFixed(2)}deg) translate(${(tilt.x * 3).toFixed(2)}px, ${(tilt.y * 2).toFixed(2)}px)`,
        }}
      >
        <div className="mascot-bob">
          <div className="mascot-sway">
            <div className="mascot-art">
              <img
                className="hero-mascot"
                src="/static/img/jobdedo-mascot.png"
                alt=""
                width={420}
                height={434}
                loading="eager"
                decoding="sync"
                fetchPriority="high"
                draggable={false}
              />
            </div>
          </div>
        </div>
      </div>

      {/* Motion 5: phone rings and a live status dot pulses. */}
      <span className="mascot-ring ring-one" />
      <span className="mascot-ring ring-two" />
      <span className="mascot-call-dot" />
      <span className="mascot-spark spark-a" />
      <span className="mascot-spark spark-b" />

      {/* Motion 6: orbiting stationery - a deadline dot and a tiny stamp. */}
      <span className="mascot-orbit">
        <span className="mascot-orbit-item orbit-dot" />
        <span className="mascot-orbit-item orbit-stamp">JD</span>
      </span>

      {badge ? <span className="hero-badge">{badge}</span> : null}
    </div>
  );
}
