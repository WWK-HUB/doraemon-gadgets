import React from "react";
import { Composition } from "remotion";
import { ItemCard, type Item } from "./ItemCard";
import itemsJson from "./items.json";

const items = itemsJson as Item[];
const COMPS = {
  width: 1920,
  height: 1080,
  fps: 30,
  durationInFrames: 90,
} as const;

export const RemotionRoot: React.FC = () => (
  <>
    {/* Generic entry: pass item props from the CLI to preview any gadget. */}
    <Composition
      id="ItemCard"
      component={ItemCard}
      {...COMPS}
      defaultProps={{ item: items[0] }}
    />
    {/* One composition per gadget so Studio shows the whole set at a glance. */}
    {items.map((item) => (
      <Composition
        key={item.key}
        // Remotion 的 composition id 只允许字母数字和 -，注册名里的 _ 要换掉
        id={`Item-${String(item.index).padStart(2, "0")}-${item.key.replace(/_/g, "-")}`}
        component={ItemCard}
        {...COMPS}
        defaultProps={{ item }}
      />
    ))}
  </>
);
