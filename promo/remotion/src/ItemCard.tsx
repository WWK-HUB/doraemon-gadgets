import React, { useEffect, useState } from "react";
import {
  AbsoluteFill,
  continueRender,
  delayRender,
  interpolate,
  spring,
  staticFile,
  useCurrentFrame,
  useVideoConfig,
} from "remotion";

export type Item = {
  key: string;
  name: string;
  en: string;
  tagline: string;
  index: number;
  total: number;
  accent: string;
  category: string;
};

const FONT_FAMILY = '"NotoSC", "Noto Sans SC", "Source Han Sans SC", sans-serif';

/** Loads the variable font once; without the delayRender guard the first
 *  frames render with a fallback face and the text visibly reflows. */
const useBundledFont = () => {
  const [handle] = useState(() => delayRender("loading Noto Sans SC"));
  useEffect(() => {
    const face = new FontFace(
      "NotoSC",
      `url(${staticFile("fonts/NotoSansSC-VF.ttf")}) format("truetype-variations")`,
      { weight: "100 900" },
    );
    face
      .load()
      .then((loaded) => {
        document.fonts.add(loaded);
        continueRender(handle);
      })
      .catch(() => continueRender(handle));
  }, [handle]);
};

const clamp = { extrapolateLeft: "clamp", extrapolateRight: "clamp" } as const;

export const ItemCard: React.FC<{ item: Item }> = ({ item }) => {
  useBundledFont();
  const frame = useCurrentFrame();
  const { fps } = useVideoConfig();

  const fade = interpolate(frame, [0, 14], [0, 1], clamp);
  const chipIn = interpolate(frame, [4, 22], [0, 1], clamp);
  const iconIn = spring({ frame: frame - 6, fps, config: { damping: 14, mass: 0.7, stiffness: 110 } });
  const float = Math.sin(frame / 20) * 9;
  const nameIn = interpolate(frame, [12, 30], [0, 1], clamp);
  const tagIn = interpolate(frame, [24, 42], [0, 1], clamp);
  const barIn = interpolate(frame, [30, 50], [0, 1], clamp);
  const counterIn = interpolate(frame, [34, 54], [0, 1], clamp);
  const glowPulse = 0.55 + Math.sin(frame / 16) * 0.12;
  const indexStr = String(item.index).padStart(2, "0");

  return (
    <AbsoluteFill style={{ backgroundColor: "#070A16", fontFamily: FONT_FAMILY }}>
      {/* --- background ------------------------------------------------- */}
      <AbsoluteFill
        style={{
          background:
            "radial-gradient(circle at 28% 18%, #1B2450 0%, transparent 58%)," +
            "radial-gradient(circle at 78% 92%, #2A1330 0%, transparent 62%)," +
            "linear-gradient(160deg, #0A0F22 0%, #070A16 55%, #0C0A18 100%)",
          opacity: fade,
        }}
      />
      {/* faint moving grid */}
      <AbsoluteFill
        style={{
          opacity: 0.055 * fade,
          backgroundImage:
            "linear-gradient(to right, #9FB3D9 1px, transparent 1px)," +
            "linear-gradient(to bottom, #9FB3D9 1px, transparent 1px)",
          backgroundSize: "96px 96px",
          backgroundPosition: `${(frame * 0.35) % 96}px ${(frame * 0.2) % 96}px`,
          maskImage: "radial-gradient(circle at 50% 46%, black 12%, transparent 74%)",
          WebkitMaskImage: "radial-gradient(circle at 50% 46%, black 12%, transparent 74%)",
        }}
      />
      {/* giant ghost index — off to the left so it reads as a design element
          instead of an oval artifact behind the icon */}
      <div
        style={{
          position: "absolute",
          left: 96,
          top: "50%",
          transform: `translateY(-50%) translateX(${(1 - nameIn) * -70}px)`,
          fontSize: 560,
          fontWeight: 900,
          lineHeight: 0.86,
          color: "transparent",
          WebkitTextStroke: "2px rgba(159,179,217,0.13)",
          letterSpacing: "-0.05em",
          opacity: nameIn,
          userSelect: "none",
        }}
      >
        {indexStr}
      </div>

      {/* spotlight behind the icon */}
      <div
        style={{
          position: "absolute",
          left: "50%",
          top: 392,
          width: 760,
          height: 480,
          transform: "translate(-50%, -50%)",
          background: `radial-gradient(ellipse at center, ${item.accent}55 0%, ${item.accent}14 38%, transparent 70%)`,
          opacity: iconIn * glowPulse,
          filter: "blur(6px)",
        }}
      />

      {/* --- top chip --------------------------------------------------- */}
      <div
        style={{
          position: "absolute",
          top: 66,
          left: 0,
          right: 0,
          display: "flex",
          justifyContent: "center",
          gap: 18,
          opacity: chipIn,
          transform: `translateY(${(1 - chipIn) * -18}px)`,
        }}
      >
        {["哆啦A梦道具合集", "MINECRAFT 1.20.1 FORGE"].map((label, i) => (
          <div
            key={label}
            style={{
              padding: "10px 26px",
              borderRadius: 999,
              border: `1px solid ${i === 0 ? item.accent + "88" : "rgba(159,179,217,0.28)"}`,
              backgroundColor: i === 0 ? `${item.accent}1F` : "rgba(159,179,217,0.07)",
              color: i === 0 ? item.accent : "#9FB3D9",
              fontSize: 24,
              fontWeight: 700,
              letterSpacing: "0.14em",
            }}
          >
            {label}
          </div>
        ))}
      </div>

      {/* --- icon ------------------------------------------------------- */}
      <div
        style={{
          position: "absolute",
          left: "50%",
          top: 392,
          transform: `translate(-50%, -50%) translateY(${float}px) scale(${iconIn})`,
          opacity: Math.min(1, iconIn * 1.6),
          display: "flex",
          alignItems: "center",
          justifyContent: "center",
        }}
      >
        {/* grounding ring so the pixel art does not float unanchored */}
        <div
          style={{
            position: "absolute",
            width: 460,
            height: 460,
            borderRadius: "50%",
            border: `1px solid ${item.accent}2E`,
            boxShadow: `inset 0 0 90px ${item.accent}14`,
          }}
        />
        <img
          src={staticFile(`items/${item.key}.png`)}
          width={340}
          height={340}
          style={{
            imageRendering: "pixelated",
            filter: "drop-shadow(0 26px 44px rgba(0,0,0,0.62))",
          }}
        />
      </div>

      {/* --- text block ------------------------------------------------- */}
      <div
        style={{
          position: "absolute",
          left: 0,
          right: 0,
          top: 616,
          display: "flex",
          flexDirection: "column",
          alignItems: "center",
        }}
      >
        <div
          style={{
            fontSize: 118,
            fontWeight: 900,
            color: "#F4F7FF",
            letterSpacing: "-0.01em",
            lineHeight: 1.14,
            textShadow: "0 14px 46px rgba(0,0,0,0.66)",
            clipPath: `inset(0 ${(1 - nameIn) * 100}% 0 0)`,
            whiteSpace: "nowrap",
          }}
        >
          {item.name}
        </div>

        <div
          style={{
            marginTop: 18,
            height: 5,
            width: 168 * barIn,
            borderRadius: 3,
            background: `linear-gradient(90deg, ${item.accent}, ${item.accent}22)`,
          }}
        />

        <div
          style={{
            marginTop: 34,
            fontSize: 42,
            fontWeight: 500,
            color: "#A9BADA",
            letterSpacing: "0.03em",
            opacity: tagIn,
            transform: `translateY(${(1 - tagIn) * 22}px)`,
            whiteSpace: "nowrap",
          }}
        >
          {item.tagline}
        </div>

        <div
          style={{
            marginTop: 22,
            fontSize: 22,
            fontWeight: 600,
            letterSpacing: "0.34em",
            textTransform: "uppercase",
            color: `${item.accent}99`,
            opacity: tagIn,
            transform: `translateY(${(1 - tagIn) * 16}px)`,
          }}
        >
          {item.en}
        </div>
      </div>

      {/* --- bottom counter + progress ---------------------------------- */}
      <div
        style={{
          position: "absolute",
          left: 0,
          right: 0,
          bottom: 74,
          display: "flex",
          justifyContent: "center",
          alignItems: "center",
          gap: 22,
          opacity: counterIn,
        }}
      >
        <div style={{ width: 520, height: 6, borderRadius: 3, backgroundColor: "rgba(159,179,217,0.18)" }}>
          <div
            style={{
              width: `${(item.index / item.total) * 100}%`,
              height: "100%",
              borderRadius: 3,
              background: `linear-gradient(90deg, ${item.accent}77, ${item.accent})`,
              boxShadow: `0 0 16px ${item.accent}77`,
            }}
          />
        </div>
        <div
          style={{
            fontSize: 26,
            fontWeight: 700,
            color: "#8CA0C6",
            letterSpacing: "0.16em",
            fontVariantNumeric: "tabular-nums",
          }}
        >
          {indexStr} / {String(item.total).padStart(2, "0")}
        </div>
      </div>

      {/* vignette */}
      <AbsoluteFill
        style={{
          background: "radial-gradient(ellipse at center, transparent 42%, rgba(0,0,0,0.62) 100%)",
          opacity: fade,
          pointerEvents: "none",
        }}
      />
    </AbsoluteFill>
  );
};
