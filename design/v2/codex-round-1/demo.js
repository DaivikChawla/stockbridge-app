// Each scene has a shareable URL. Browser Back retraces the demonstration.
(() => {
  const body = document.body;
  const scenes = [...document.querySelectorAll("[data-scene]")];
  const viewport = document.querySelector(".viewport");
  const stage = document.querySelector(".stage");
  function fit() {
    const width = Number(body.dataset.width);
    const height = Number(body.dataset.height);
    const scale = Math.min(window.innerWidth / width, 1);
    viewport.style.width = width * scale + "px";
    viewport.style.height = height * scale + "px";
    stage.style.transform = "scale(" + scale + ")";
  }
  function show() {
    const hash = location.hash.slice(1);
    const next = scenes.find((scene) => scene.dataset.scene === hash) || scenes[0];
    for (const scene of scenes) {
      scene.hidden = scene !== next;
      scene.classList.toggle("active", scene === next);
    }
    if (hash) {
      next.tabIndex = -1;
      next.focus({ preventScroll: true });
    }
    document.title = next.getAttribute("aria-label") + " | Stockbridge";
  }
  addEventListener("hashchange", show);
  addEventListener("resize", fit);
  show();
  fit();
})();
