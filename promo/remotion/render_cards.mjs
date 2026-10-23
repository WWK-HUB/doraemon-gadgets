#!/usr/bin/env node
/**
 * 批量把道具字卡渲成 MP4（或单帧 PNG 用于快速看版）。
 *
 *   node render_cards.mjs                # 全部 MP4
 *   node render_cards.mjs --still        # 全部 PNG 单帧
 *   node render_cards.mjs --only bag     # 只渲一个
 *   node render_cards.mjs --at 45        # 指定帧（配 --still）
 *   node render_cards.mjs --stills 10,45,80   # 同一条渲多帧做分镜检查
 *
 * 刻意传 browserExecutable，避免 Remotion 去下载自带的 Chromium。
 */
import { bundle } from "@remotion/bundler";
import { renderMedia, renderStill, selectComposition } from "@remotion/renderer";
import fs from "node:fs";
import path from "node:path";
import { fileURLToPath } from "node:url";

const SELF = path.dirname(fileURLToPath(import.meta.url));
const PROJECT = path.resolve(SELF, "..");
const ENTRY = path.join(SELF, "src/index.ts");
const ITEMS = path.join(SELF, "src/items.json");
const OUT = path.join(PROJECT, "out");

const CHROME_CANDIDATES = [
  "C:\\Program Files\\Google\\Chrome\\Application\\chrome.exe",
  "C:\\Program Files (x86)\\Google\\Chrome\\Application\\chrome.exe",
  path.join(process.env.LOCALAPPDATA ?? "", "Google/Chrome/Application/chrome.exe"),
];

const argv = process.argv.slice(2);
const flag = (name, fallback = undefined) => {
  const i = argv.indexOf(`--${name}`);
  return i === -1 ? fallback : argv[i + 1] ?? true;
};
const stillMode = argv.includes("--still");
const only = flag("only");
const frames = String(flag("stills", "") || "")
  .split(",")
  .map((s) => Number(s.trim()))
  .filter((n) => Number.isFinite(n));
const singleFrame = Number(flag("at", 45));
const concurrency = Number(flag("concurrency", 4));

const browserExecutable = CHROME_CANDIDATES.find((p) => p && fs.existsSync(p));
if (!browserExecutable) {
  console.error("找不到 Chrome，请手动指定 browserExecutable");
  process.exit(1);
}

const items = JSON.parse(fs.readFileSync(ITEMS, "utf8")).filter(
  (it) => !only || it.key === only || String(it.index) === only,
);
if (items.length === 0) {
  console.error(`没有匹配的字卡：--only ${only}`);
  process.exit(1);
}

const outDir = path.join(OUT, stillMode ? "stills" : "cards");
fs.mkdirSync(outDir, { recursive: true });

const t0 = Date.now();
const pad = (n) => String(n).padStart(2, "0");
console.log(`打包 src/index.ts …`);
const serveUrl = await bundle({ entryPoint: ENTRY });
console.log(`  打包完成 ${((Date.now() - t0) / 1000).toFixed(1)}s`);

let done = 0;

for (const item of items) {
  const id = `Item-${pad(item.index)}-${item.key.replace(/_/g, "-")}`;
  const inputProps = { item };
  const composition = await selectComposition({
    serveUrl,
    id,
    browserExecutable,
    inputProps,
  });
  const base = `${pad(item.index)}-${item.key}`;
  const started = Date.now();

  if (stillMode) {
    for (const frame of frames.length ? frames : [singleFrame]) {
      const suffix = frames.length > 1 ? `-f${frame}` : "";
      const output = path.join(outDir, `${base}${suffix}.png`);
      await renderStill({
        serveUrl,
        composition,
        output,
        frame,
        browserExecutable,
        inputProps,
      });
    }
    done += 1;
    console.log(`  [${done}/${items.length}] ${base}.png  ${Date.now() - started}ms`);
  } else {
    const output = path.join(outDir, `${base}.mp4`);
    await renderMedia({
      serveUrl,
      composition,
      codec: "h264",
      outputLocation: output,
      browserExecutable,
      inputProps,
      concurrency,
      colorSpace: "bt709",
      x264Preset: "medium",
      crf: 16,
    });
    done += 1;
    const mb = (fs.statSync(output).size / 1048576).toFixed(2);
    console.log(
      `  [${done}/${items.length}] ${base}.mp4  ${mb}MB  ${((Date.now() - started) / 1000).toFixed(1)}s`,
    );
  }
}

console.log(`\n完成 ${done} 个 -> ${path.relative(PROJECT, outDir)}  (${((Date.now() - t0) / 1000).toFixed(1)}s)`);
