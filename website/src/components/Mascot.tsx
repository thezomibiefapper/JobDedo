/* The JobDedo frog portrait.
   The supplied PNG is rendered exactly once - never duplicated or masked -
   so the face can never ghost into a "third eye". Motion comes from six
   independent, very slow layers around the single portrait:
     1. idle bob + breath
     2. lazy left/right sway
     3. head-tilt lean (follows the pointer on desktop, subtle on mobile)
     4. eyelid blink (an ink line drawn over the eye, aligned to the art)
     5. incoming-call rings + status dot
     6. orbiting stationery marks (spark, deadline dot, mini stamp)
   All of it respects prefers-reduced-motion. */

import { useEffect, useRef, useState } from "react";

export function Mascot({ badge = "" }: { badge?: string }) {
  const frameRef = useRef<HTMLDivElement>(null);
  const [tilt, setTilt] = useState({ x: 0, y: 0 });
  const [blinkKey, setBlinkKey] = useState(0);
  const motionRef = useRef(true);

  useEffect(() => {
    const media = window.matchMedia("(prefers-reduced-motion: reduce)");
    motionRef.current = !media.matches;
    const onChange = () => {
      motionRef.current = !media.matches;
    };
    media.addEventListener("change", onChange);

    // Deliberate, human-ish blink rhythm: a normal blink, a double blink,
    // then a long rest. Never on a strict metronome.
    let timer: number;
    const schedule = (delay: number) => {
      timer = window.setTimeout(() => {
        if (motionRef.current) setBlinkKey((k) => k + 1);
        const pattern = Math.random();
        schedule(pattern > 0.72 ? 190 : 2600 + Math.random() * 3200);
      }, delay);
    };
    schedule(2400 + Math.random() * 1800);

    return () => {
      window.clearTimeout(timer);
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
              {/* Motion 4: blink & eye glance on both eyes. */}
              <span className="mascot-eye-glint glint-left" />
              <span className="mascot-eye-glint glint-right" />
              <span key={`l-${blinkKey}`} className="mascot-lid mascot-lid-left" />
              <span key={`r-${blinkKey}`} className="mascot-lid mascot-lid-right" />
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
