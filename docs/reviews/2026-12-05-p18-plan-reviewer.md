# Fallback reviewer (fresh general-purpose subagent): p18-plan (2026-12-05 15:50)

Gemini through `agy -p` returned no answer twice: headless mode auto-denied the tool permission it needed. Per the prompt-runner rules a fresh subagent reviewed the plan instead. Its findings, summarised:

1. High: the demo should run as a release-like build, but the demo controls are debug-only and release has no signing. Add a `demo` build type (release-like, debug-signed, minified) that includes the menu.
2. High: spell out the section 5.4 reconcile (buffer, snapshot, apply; upsert by entity id and version); handle `demo.reset`; key cursor and outbox rows by scope (phone 2 serves two shops).
3. High: WorkManager alone flushes slowly after airplane mode. Flush in-process on connectivity and when the stream goes live; make other 4xx final; remove the default WorkManager initializer so HiltWorkerFactory is used.
4. Medium: prove the KGP 2.4.21 override with a real KSP build (Hilt, Room, HiltWorker) before writing modules; keep KSP declared once; record in an ADR.
5. Medium: `MissingTranslation` as an error makes Hindi mandatory, against ADR-020; `HardcodedText` does not check Compose. Make it a warning and add a cheap check for literals in `Text(`.
6. Medium: add a network monitor (Offline banner), stop and resume the stream with process lifecycle, align MockWebServer with Ktor's OkHttp, drop `isReturnDefaultValues`.
7. Low: Java 17 vs 21 inconsistency; drop `room-ktx`; duplicate material3 deps.
8. Cut: build only the components the first screens need; one multipreview annotation; keep the baseline profile scaffold only if cheap.
