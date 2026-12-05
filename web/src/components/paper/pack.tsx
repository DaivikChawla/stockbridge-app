import Image from "next/image";

import { packImage } from "@/lib/packs";
import { cn } from "@/lib/utils";

/** The pack picture beside an item's name. Decorative (the name is always next to it), so alt is empty. */
export function Pack({ itemId, size = "md", className }: { itemId: string; size?: "md" | "lg"; className?: string }) {
  const src = packImage(itemId);
  if (!src) return null;
  return (
    <Image
      src={src}
      alt=""
      width={160}
      height={160}
      className={cn("shrink-0 object-contain", size === "lg" ? "size-16" : "size-12", className)}
    />
  );
}
