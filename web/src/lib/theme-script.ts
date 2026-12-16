/* Server-safe: imported by the root layout. Keys match prefs.ts (sb.theme, sb.locale). */

/**
 * Runs before first paint (in <head>) so a saved theme never flashes. Light unless the user chose dark or system.
 * Keep in step with themeStore's default and applyTheme in prefs.ts.
 */
export const THEME_SCRIPT = `var c="light";try{var t=JSON.parse(localStorage.getItem("sb.theme"));if(t==="dark")c="dark";else if(t==="system")c=""}catch(e){}if(c)document.documentElement.classList.add(c);try{var l=JSON.parse(localStorage.getItem("sb.locale"));if(l==="hi")document.documentElement.lang=l}catch(e){}`;
