import { useId } from "react";
import { useTranslation } from "react-i18next";

const verse = "وَمَنْ أَحْيَاهَا فَكَأَنَّمَا أَحْيَا النَّاسَ جَمِيعًا";

const translation =
  "« Et quiconque lui fait don de la vie, c’est comme s’il faisait don de la vie à tous les hommes. »";

export function DonationVerse({ curved = false }: { curved?: boolean }) {
  const { t, i18n } = useTranslation();
  const arc = useId();
  const caption = useId();
  const showTranslation = i18n.language !== "ar";

  return (
    <figure className={curved ? "donation-verse donation-verse-curved" : "donation-verse"}>
      <blockquote cite="https://quran.com/5/32">
        <p className={curved ? "sr-only" : undefined} lang="ar" dir="rtl">
          {verse}
        </p>
        {curved && (
          <svg viewBox="0 0 500 160" aria-hidden="true">
            <defs>
              <path id={arc} d="M 32 145 Q 250 -50 468 145" />
              <path id={caption} d="M 43 169 Q 250 -13 457 169" />
            </defs>
            <text lang="ar" direction="rtl" textAnchor="middle">
              <textPath href={`#${arc}`} startOffset="50%">
                {verse}
              </textPath>
            </text>
            <text className="verse-quote-mark" x="28" y="143" transform="rotate(-34 28 143)">
              «
            </text>
            <text className="verse-quote-mark" x="455" y="139" transform="rotate(33 455 139)">
              »
            </text>
            <text
              className="verse-arc-caption"
              lang={showTranslation ? "fr" : "ar"}
              direction={showTranslation ? "ltr" : "rtl"}
              textAnchor="middle"
            >
              <textPath href={`#${caption}`} startOffset="50%">
                {showTranslation
                  ? `${translation} — ${t("verseSource", { lng: "fr" })}`
                  : t("verseSource")}
              </textPath>
            </text>
          </svg>
        )}
      </blockquote>
      <figcaption className={curved ? "sr-only" : undefined}>
        {showTranslation && <span lang="fr">{translation} </span>}
        <cite>{t("verseSource")}</cite>
      </figcaption>
    </figure>
  );
}
