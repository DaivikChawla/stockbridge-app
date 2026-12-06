# Codex review (parent, before merge): p20b at c05cf3c

**Hold PR #65.** At `c05cf3c`, both P0s remain open, and the parser change introduces one P1.

1. **P0 · Mic consent is required on Start and every Resume, but startup can still cross sessions.** Sarvam looks up the current token and endpoint after the service validates the ticket. It can therefore start with a different session’s credentials. Bind the consent request and engine to the same session credentials and revalidate immediately before capture. [CounterService.kt:87](/Volumes/PARV/dev/stockbridge/stockbridge-app/android/feature/counter/src/main/kotlin/com/teamterra/stockbridge/feature/counter/CounterService.kt:87) · [SarvamSpeechEngine.kt:95](/Volumes/PARV/dev/stockbridge/stockbridge-app/android/feature/counter/src/main/kotlin/com/teamterra/stockbridge/feature/counter/speech/SarvamSpeechEngine.kt:95)
2. **P0 · Alerts fail closed offline, but the live yes can still cross sessions.** The ticket identifies the user, shop and server, so a fresh login by the same owner can match it. The listener checks only coroutine cancellation before reading the extras. Bind the GET to a login-specific session ID and invalidate pending reads on session change. [CounterRepository.kt:255](/Volumes/PARV/dev/stockbridge/stockbridge-app/android/feature/counter/src/main/kotlin/com/teamterra/stockbridge/feature/counter/data/CounterRepository.kt:255) · [PaymentAlertListener.kt:64](/Volumes/PARV/dev/stockbridge/stockbridge-app/android/app-shop/src/main/kotlin/com/teamterra/stockbridge/shop/alerts/PaymentAlertListener.kt:64)
3. **New P1 · The parser accepts the first of two conflicting amounts.** `Payment received ₹240, credited ₹300` previously returned `null` and now prompts the owner to confirm ₹240. Keep the balance-fragment exclusion and reject conflicting credit amounts across the remaining fragments. [UpiParser.kt:131](/Volumes/PARV/dev/stockbridge/stockbridge-app/android/feature/counter/src/main/kotlin/com/teamterra/stockbridge/feature/counter/upi/UpiParser.kt:131)

Static review with a targeted parser check. Gradle and device tests were outside this review, and the read-only workspace prevented a progress-log entry.


