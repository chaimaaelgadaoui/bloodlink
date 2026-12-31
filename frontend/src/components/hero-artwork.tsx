import { useEffect, useRef, useId, useState, type CSSProperties, type PointerEvent } from "react";
import { Pause, Play } from "lucide-react";
import { useTranslation } from "react-i18next";

import droplet from "@/assets/idammen-orbit-drop.webp";
import { DonationVerse } from "./donation-verse";

const ribbonShapes = {
  front: {
    resting:
      "M 50 255 C 33 269 26 286 47 302 C 73 322 85 309 112 324 C 151 347 184 328 226 319 C 268 310 286 292 320 281 C 361 267 378 242 395 225 C 411 250 360 280 329 293 C 289 306 284 318 232 333 C 180 348 152 362 102 339 C 77 327 64 340 40 313 C 18 292 28 275 50 255 Z",
    swell:
      "M 50 255 C 34 270 24 289 48 306 C 73 324 94 315 114 329 C 156 355 189 323 229 316 C 270 309 292 297 319 284 C 363 264 382 237 395 225 C 414 247 361 286 332 295 C 297 306 283 322 235 332 C 178 343 153 368 104 344 C 82 333 57 342 39 316 C 18 290 28 275 50 255 Z",
    highlight:
      "M 44 264 C 14 315 65 314 109 335 C 151 357 183 337 230 324 C 300 308 353 268 394 230",
  },
  back: {
    resting:
      "M 395 225 C 407 211 391 172 369 173 C 350 174 340 159 315 168 C 281 180 262 176 234 191 C 189 215 163 199 119 219 C 83 235 69 232 50 255 C 63 255 85 244 123 234 C 166 224 192 225 241 204 C 266 193 292 191 322 183 C 346 177 350 194 368 190 C 386 186 400 211 395 225 Z",
    swell:
      "M 395 225 C 412 207 390 169 370 171 C 349 174 344 161 315 169 C 280 178 262 181 234 192 C 186 211 161 199 118 220 C 83 237 69 233 50 255 C 65 255 86 245 124 236 C 172 224 189 223 241 206 C 265 198 291 188 322 184 C 342 182 354 191 368 190 C 389 187 401 211 395 225 Z",
    highlight:
      "M 50 252 C 101 221 159 219 235 199 C 303 181 338 166 365 181 C 384 182 401 205 395 226",
  },
};

function LiquidRibbon({ front = false }: { front?: boolean }) {
  const id = useId();
  const { resting, swell, highlight } = ribbonShapes[front ? "front" : "back"];
  const motion = {
    "--ribbon-rest": `path("${resting}")`,
    "--ribbon-swell": `path("${swell}")`,
  } as CSSProperties;

  return (
    <svg className={front ? "ribbon ribbon-front" : "ribbon ribbon-back"} viewBox="0 0 440 420">
      <defs>
        <linearGradient id={`${id}-glass`} x1=".26" x2=".65" y1="0" y2="1">
          <stop stopColor="#821329" stopOpacity=".85" />
          <stop offset=".28" stopColor="#ffc2b8" stopOpacity=".58" />
          <stop offset=".49" stopColor="#f18a81" stopOpacity=".29" />
          <stop offset=".68" stopColor="#ffd8c4" stopOpacity=".69" />
          <stop offset=".85" stopColor="#aa2e43" stopOpacity=".69" />
          <stop offset="1" stopColor="#77132b" stopOpacity=".79" />
        </linearGradient>
        <clipPath id={`${id}-clip`}>
          <use href={`#${id}-silhouette`} />
        </clipPath>
      </defs>
      <path
        id={`${id}-silhouette`}
        d={resting}
        style={motion}
        className="ribbon-body"
        fill={`url(#${id}-glass)`}
      />
      <g clipPath={`url(#${id}-clip)`}>
        <path d={highlight} className="ribbon-edge" />
        <path d={highlight} className="ribbon-current" pathLength="100" />
        <path d={highlight} className="ribbon-flow" pathLength="100" />
      </g>
    </svg>
  );
}

const solidarityLights = [
  [232, 918],
  [377, 736],
  [592, 620],
  [771, 724],
  [757, 898],
  [483, 1043],
];

function CrystalLighting() {
  const glow = useId();
  return (
    <div className="crystal-lighting">
      <div className="crystal-caustic" />
      <svg viewBox="0 0 1038 1515" preserveAspectRatio="none">
        <defs>
          <radialGradient id={glow}>
            <stop stopColor="#ffcdd9" stopOpacity=".58" />
            <stop offset="1" stopColor="#ff819f" stopOpacity="0" />
          </radialGradient>
        </defs>
        {solidarityLights.map(([x, y], index) => (
          <ellipse
            key={index}
            className="crystal-pulse"
            cx={x}
            cy={y}
            rx="112"
            ry="135"
            fill={`url(#${glow})`}
            style={{ animationDelay: `${index * 1.15 - 8}s` }}
          />
        ))}
      </svg>
    </div>
  );
}

export function HeroArtwork({ compact = false }: { compact?: boolean }) {
  const { t } = useTranslation();
  const [paused, setPaused] = useState(false);

  const spring = useRef({ x: 0, y: 0, targetX: 0, targetY: 0, vx: 0, vy: 0, frame: 0 });
  const sceneRef = useRef<HTMLDivElement>(null);

  useEffect(() => {
    const state = spring.current;
    if (paused) {
      state.x = state.y = state.vx = state.vy = state.targetX = state.targetY = 0;
      sceneRef.current?.style.removeProperty("--scene-x");
      sceneRef.current?.style.removeProperty("--scene-y");
    }
    return () => {
      cancelAnimationFrame(state.frame);
      state.frame = 0;
    };
  }, [paused]);

  function targetScene(x: number, y: number) {
    const scene = sceneRef.current;
    if (!scene || paused || matchMedia("(prefers-reduced-motion: reduce)").matches) return;
    const state = spring.current;
    state.targetX = x;
    state.targetY = y;
    if (state.frame) return;

    let previous = performance.now();
    function step(now: number) {
      const dt = Math.min((now - previous) / 1000, 0.024);
      previous = now;
      state.vx += (170 * (state.targetX - state.x) - 23 * state.vx) * dt;
      state.vy += (170 * (state.targetY - state.y) - 23 * state.vy) * dt;
      state.x += state.vx * dt;
      state.y += state.vy * dt;
      const settled =
        Math.hypot(state.targetX - state.x, state.targetY - state.y) < 0.001 &&
        Math.hypot(state.vx, state.vy) < 0.003;
      scene?.style.setProperty("--scene-x", String(settled ? state.targetX : state.x));
      scene?.style.setProperty("--scene-y", String(settled ? state.targetY : state.y));
      state.frame = settled ? 0 : requestAnimationFrame(step);
    }
    state.frame = requestAnimationFrame(step);
  }

  function moveScene(event: PointerEvent<HTMLDivElement>) {
    if (event.pointerType !== "mouse") return;
    const bounds = event.currentTarget.getBoundingClientRect();
    targetScene(
      (event.clientX - bounds.left) / bounds.width - 0.5,
      (event.clientY - bounds.top) / bounds.height - 0.5,
    );
  }

  return (
    <div className={compact ? "hero-artwork account-artwork" : "hero-artwork"} data-paused={paused}>
      {!compact && <DonationVerse curved />}
      <div
        className="drop-scene"
        aria-hidden="true"
        onPointerMove={moveScene}
        ref={sceneRef}
        onPointerLeave={() => targetScene(0, 0)}
      >
        <div className="drop-shadow" />
        {compact && (
          <div className="account-ripples">
            <span />
            <span />
            <span />
          </div>
        )}
        <div className="floating-drop">
          <LiquidRibbon />
          <div
            className="drop-material"
            style={{ "--drop-mask": `url("${droplet}")` } as CSSProperties}
          >
            <img src={droplet} alt="" fetchPriority="high" width={780} height={1138} />
            <CrystalLighting />
          </div>
          <LiquidRibbon front />
          <span className="liquid-orbit" />
          <span className="liquid-bead bead-one" />
          <span className="liquid-bead bead-two" />
          <span className="liquid-bead bead-three" />
        </div>
      </div>
      <button
        type="button"
        className="motion-toggle"
        aria-label={t("pauseArtwork")}
        aria-pressed={paused}
        onClick={() => setPaused((value) => !value)}
      >
        {paused ? <Play size={15} aria-hidden /> : <Pause size={15} aria-hidden />}
      </button>
    </div>
  );
}
