# c5 (PR #78): test apps built on GitHub, review decision

**Reviewers:** Codex was out of quota (until 12 Dec, 02:48) and returned nothing. Gemini was not run: `agy` has
returned empty answers in headless mode in recent tasks. A fresh reviewer subagent read the diff instead.

**Result:** no blocking issues. The `apks` job is skipped on push and pull_request, the `build` job is unchanged, inputs
reach the shell through `env`, and the Gradle default is the same as before.

| # | Note | Decision |
|---|---|---|
| 1 | `adb reverse` needs adb, so testers without it can't use the default address | **Fixed** in the input description: use the laptop's LAN address |
| 2 | A trailing slash in a URL is baked in as typed, and `AuthApi.me()` doesn't trim it | **Fixed** in the input descriptions: no trailing slash |
| 3 | A hand run on main shares the concurrency group with pushes and can hold one for about 15 minutes | **Accepted**: run it from a branch, or when nobody is merging |

**Not tested:** neither APK has been installed on a device yet.
