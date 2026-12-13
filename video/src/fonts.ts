// Anek Latin (variable: weight 100 to 800, width 75 to 125) and Kalam bold, from the Android design system.
import { loadFont } from "@remotion/fonts";
import { staticFile } from "remotion";

export const fontsReady = Promise.all([
  loadFont({ family: "Anek", url: staticFile("fonts/anek_latin.ttf"), weight: "100 800", stretch: "75% 125%" }),
  loadFont({ family: "Kalam", url: staticFile("fonts/kalam_bold.ttf"), weight: "700" }),
]);
