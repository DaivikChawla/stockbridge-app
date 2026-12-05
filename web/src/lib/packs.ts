/**
 * Pack pictures for catalogue items (design v2 `assets/packs/`, approved for the app by Daivik on 4 Dec; see
 * design/v2/assets/packs/SOURCES.md). Items without a picture show none, never a placeholder.
 */
const PACKS: Record<string, string> = {
  horlicks_500: "horlicks-500g",
  bournvita_500: "bournvita-500g",
  dettol_75: "dettol-soap-75g",
  bread_400: "britannia-bread-400g",
  goodday_10: "good-day-cashew-20",
  goodday_20: "good-day-cashew-20",
  parle_g_10: "parle-g-small",
  surf_10: "surf-excel-pouch",
  surf_20: "surf-excel-pouch",
  tata_salt_1kg: "tata-salt-1kg",
};

export function packImage(itemId: string): string | null {
  const f = PACKS[itemId];
  return f ? `/packs/${f}.png` : null;
}
