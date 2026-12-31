import {
  createContext,
  useContext,
  useLayoutEffect,
  useRef,
  useState,
  type ReactNode,
} from "react";
import { createPortal } from "react-dom";
import { HeroArtwork } from "./hero-artwork";

const SceneHost = createContext<HTMLDivElement | null>(null);

export function AccountSceneProvider({
  children,
  active,
}: {
  children: ReactNode;
  active: boolean;
}) {
  const [host] = useState(() =>
    typeof document === "undefined" ? null : document.createElement("div"),
  );
  return (
    <SceneHost.Provider value={host}>
      {children}
      {active && host && createPortal(<HeroArtwork compact />, host)}
    </SceneHost.Provider>
  );
}

export function AccountSceneSlot() {
  const host = useContext(SceneHost);
  const slot = useRef<HTMLDivElement>(null);

  useLayoutEffect(() => {
    const element = slot.current;
    if (!host || !element) return;
    element.appendChild(host);
    return () => {
      if (host.parentNode === element) host.remove();
    };
  }, [host]);

  return host ? <div ref={slot} className="account-scene-slot" /> : <HeroArtwork compact />;
}
