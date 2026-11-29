/* Server-safe: imported by the root layout. Keys match prefs.ts (sb.theme, sb.locale). */

/** Runs before first paint (in <head>) so a saved theme never flashes. Keep in step with applyTheme in prefs.ts. */
export const THEME_SCRIPT = `try{var t=JSON.parse(localStorage.getItem("sb.theme"));if(t==="light"||t==="dark")document.documentElement.classList.add(t);var l=JSON.parse(localStorage.getItem("sb.locale"));if(l==="hi"||l==="pa")document.documentElement.lang=l}catch(e){}`;
