// The demo can run in one tab from disk. Same-origin open tabs also receive the reply live.
(() => {
  if (!("BroadcastChannel" in window)) return;
  let channel;
  try {
    channel = new BroadcastChannel("stockbridge-clickfit-cr18");
  } catch {
    return;
  }
  const isShop = !!document.querySelector('[data-scene="offer"]');
  const isRoute = !!document.querySelector('[data-scene="drop-12"]');
  document.addEventListener("click", (event) => {
    const action = event.target.closest("a");
    if (!action) return;
    const reply = /^(?:#take-|#fit-)(12|18)$/.exec(action.getAttribute("href"));
    if (reply) channel.postMessage({ lot: "CR-18", packs: Number(reply[1]) });
    if (isShop && action.hash === "#declined") channel.postMessage({ lot: "CR-18", packs: 0 });
  });
  channel.onmessage = ({ data }) => {
    if (isShop || data?.lot !== "CR-18" || ![0, 12, 18].includes(data.packs)) return;
    const scene = data.packs === 0 ? "withdrawn" : (isRoute ? "drop-" : "fit-") + data.packs;
    if (document.querySelector('[data-scene="' + scene + '"]')) location.hash = scene;
  };
  addEventListener("pagehide", () => channel.close(), { once: true });
})();
