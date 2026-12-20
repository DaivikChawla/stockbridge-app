/**
 * Pack pictures for catalogue items (design v2 `assets/packs/`, approved for the app by Daivik on 4 Dec; see
 * design/v2/assets/packs/SOURCES.md). Items without a picture show none, never a placeholder.
 */
// Names without an extension are the design v2 PNGs; the rest are the Shop app's own pack photos (p70), so every live
// catalogue item has the same picture on the phone and the dashboard.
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
  aashirvaad_atta_5kg: "aashirvaad-atta-5kg.webp",
  amul_butter_100: "amul-butter-100g.webp",
  amul_taaza_500: "amul-taaza-500ml.webp",
  colgate_100: "colgate-100g.webp",
  dairymilk_10: "dairy-milk-10.webp",
  everest_garam_masala_100: "everest-garam-masala-100g.webp",
  fortune_soya_1l: "fortune-soya-1l.webp",
  haldiram_bhujia_200: "haldiram-bhujia-200g.webp",
  harpic_500: "harpic-500ml.webp",
  india_gate_basmati_1kg: "india-gate-basmati-1kg.webp",
  kissan_jam_200: "kissan-jam-200g.webp",
  kurkure_10: "kurkure-10.webp",
  lays_10: "lays-10.webp",
  maggi_14: "maggi-70g.webp",
  maggi_56: "maggi-4pack.webp",
  md_dahi_400: "mother-dairy-dahi-400g.webp",
  mdh_chana_masala_100: "mdh-chana-masala-100g.webp",
  parachute_100: "parachute-100ml.webp",
  parle_g_50: "parle-g-family.webp",
  tata_sampann_toor_1kg: "tata-sampann-toor-1kg.webp",
  vim_bar_10: "vim-bar-10.webp",
};

export function packImage(itemId: string): string | null {
  const f = PACKS[itemId];
  if (!f) return null;
  return f.endsWith(".webp") ? `/packs/${f}` : `/packs/${f}.png`;
}
