import { useId, useState } from "react";
import { Pause, Play } from "lucide-react";
import { useTranslation } from "react-i18next";

import droplet from "@/assets/idammen-orbit-drop.webp";
import { DonationVerse } from "./donation-verse";

function LiquidRibbon({ front = false }: { front?: boolean }) {
  const gradient = useId();
  const curve = front
    ? "M 54 261 C 28 295 83 315 153 318 C 271 325 391 264 394 223"
    : "M 394 223 C 397 182 312 188 243 198 C 157 211 79 231 54 261";
  return (
    <svg className={front ? "ribbon ribbon-front" : "ribbon ribbon-back"} viewBox="0 0 440 420">
      <defs>
        <linearGradient id={gradient} x1="0" x2="1" y1="0.8" y2="0.2">
          <stop stopColor="#930722" stopOpacity=".78" />
          <stop offset=".25" stopColor="#ffb7b8" stopOpacity=".72" />
          <stop offset=".43" stopColor="#a5102b" stopOpacity=".85" />
          <stop offset=".7" stopColor="#ffbab6" stopOpacity=".75" />
          <stop offset="1" stopColor="#8f1023" stopOpacity=".82" />
        </linearGradient>
      </defs>
      <path d={curve} className="ribbon-body" stroke={`url(#${gradient})`} />
      <path d={curve} className="ribbon-edge" />
      <path d={curve} className="ribbon-flow" pathLength="100" />
    </svg>
  );
}

export function HeroArtwork() {
  const { t } = useTranslation();
  const [paused, setPaused] = useState(false);

  return (
    <div className="hero-artwork" data-paused={paused}>
      <DonationVerse curved />
      <div className="drop-scene" aria-hidden="true">
        <div className="drop-shadow" />
        <div className="floating-drop">
          <LiquidRibbon />
          <img src={droplet} alt="" fetchPriority="high" width={507} height={740} />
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
