// The playhead snaps to selling days so both futures always show the same date.
(() => {
  const stage = document.querySelector(".stage");
  const controls = document.querySelectorAll(".playforecast");
  let timer = 0;
  function stop() {
    clearInterval(timer);
    timer = 0;
    controls.forEach((button) => {
      button.textContent = "▷  Play forecast";
      button.setAttribute("aria-label", "Play two-day forecast");
    });
  }
  controls.forEach((button) =>
    button.addEventListener("click", () => {
      if (timer) return stop();
      location.hash = "day-0";
      controls.forEach((control) => {
        control.textContent = "Ⅱ  Pause";
        control.setAttribute("aria-label", "Pause forecast");
      });
      let day = 0;
      timer = setInterval(() => {
        location.hash = "day-" + ++day;
        if (day === 2) stop();
      }, 1000);
    }),
  );
  let bounds;
  function scrub(x) {
    const day = Math.max(0, Math.min(2, Math.floor((3 * (x - bounds.left)) / bounds.width)));
    if (location.hash !== "#day-" + day) location.hash = "day-" + day;
  }
  stage.addEventListener("pointerdown", (event) => {
    const reel = event.target.closest(".timeline");
    if (!reel || event.button !== 0) return;
    stop();
    bounds = reel.getBoundingClientRect();
    stage.setPointerCapture(event.pointerId);
    scrub(event.clientX);
  });
  stage.addEventListener("pointermove", (event) => {
    if (bounds) scrub(event.clientX);
  });
  stage.addEventListener("lostpointercapture", () => {
    bounds = undefined;
  });
  stage.addEventListener("keydown", (event) => {
    const reel = event.target.closest(".reel");
    if (!reel || !["ArrowLeft", "ArrowRight"].includes(event.key)) return;
    event.preventDefault();
    stop();
    const next = Math.max(
      0,
      Math.min(2, Number(reel.hash.slice(-1)) + (event.key === "ArrowRight" ? 1 : -1)),
    );
    location.hash = "day-" + next;
    requestAnimationFrame(() =>
      document.querySelector('[data-scene="day-' + next + '"] .selected').focus(),
    );
  });
})();
