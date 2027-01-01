# Soak: 30 runs of the demo device suite (PR #24)

**Verdict: SOAK PASSED.** 30 of 30 runs passed (13/13 tests each), and no AURA process crashed in any run. The two earlier "Process crashed" results did not come back. Their cause is still unknown; this soak does not explain them.

- Commit the soak ran on: `303829d` (branch `play-store-prep`). No code, test or configuration changed during the soak.
- Emulator: `Minimum_API_33`, Android 13 (API 33), arm64, started by me on port 5554 and stopped by me at the end. A second emulator (`emulator-5580`) was already running; I did not use or touch it.
- Command per run: `:app:connectedDemoDebugAndroidTest` pinned to emulator-5554 through the evidence script.
- Per run checked in the saved full logcat: `FATAL EXCEPTION`, `Fatal signal`, `am_crash`, "Process com.aura… has died", the crash buffer (`logcat -b crash`), and "process crashed" in the Gradle tail. All were zero / empty for every run.
- Evidence (maintainer machine, not in the repo): `<scratchpad>/full-logcat-soakN-1.txt`, `crash-buf-soakN-1.txt`, `gradle-tail-soakN-1.txt`, `soakN.log`, and `soak-load.log` (scratchpad = `/private/tmp/claude-501/s/919531060612/scratchpad`).

| Run | Result | AURA crash | Host load at start (1 / 5 / 15 min) |
|---|---|---|---|
| 1 | pass, 13/13 | none | 13.00 / 23.75 / 18.92 |
| 2 | pass, 13/13 | none | 8.93 / 21.40 / 18.29 |
| 3 | pass, 13/13 | none | 6.87 / 19.48 / 17.71 |
| 4 | pass, 13/13 | none | 7.19 / 18.14 / 17.29 |
| 5 | pass, 13/13 | none | 7.18 / 16.89 / 16.86 |
| 6 | pass, 13/13 | none | 7.84 / 16.05 / 16.56 |
| 7 | pass, 13/13 | none | 11.33 / 15.95 / 16.50 |
| 8 | pass, 13/13 | none | 9.59 / 14.87 / 16.08 |
| 9 | pass, 13/13 | none | 9.32 / 14.24 / 15.80 |
| 10 | pass, 13/13 | none | 10.89 / 14.04 / 15.66 |
| 11 | pass, 13/13 | none | 7.59 / 12.88 / 15.17 |
| 12 | pass, 13/13 | none | 7.20 / 12.23 / 14.85 |
| 13 | pass, 13/13 | none | 9.19 / 12.16 / 14.71 |
| 14 | pass, 13/13 | none | 9.12 / 11.83 / 14.50 |
| 15 | pass, 13/13 | none | 8.77 / 11.47 / 14.26 |
| 16 | pass, 13/13 | none | 7.07 / 10.70 / 13.86 |
| 17 | pass, 13/13 | none | 7.07 / 10.33 / 13.60 |
| 18 | pass, 13/13 | none | 6.16 / 9.80 / 13.30 |
| 19 | pass, 13/13 | none | 6.65 / 9.49 / 13.04 |
| 20 | pass, 13/13 | none | 7.10 / 9.21 / 12.79 |
| 21 | pass, 13/13 | none | 6.38 / 8.81 / 12.52 |
| 22 | pass, 13/13 | none | 4.63 / 8.08 / 12.10 |
| 23 | pass, 13/13 | none | 9.57 / 8.76 / 12.17 |
| 24 | pass, 13/13 | none | 15.93 / 10.81 / 12.75 |
| 25 | pass, 13/13 | none | 22.67 / 13.83 / 13.79 |
| 26 | pass, 13/13 | none | 16.48 / 13.23 / 13.57 |
| 27 | pass, 13/13 | none | 14.47 / 13.00 / 13.47 |
| 28 | pass, 13/13 | none | 10.64 / 12.24 / 13.18 |
| 29 | pass, 13/13 | none | 8.33 / 11.48 / 12.86 |
| 30 | pass, 13/13 | none | 7.65 / 10.96 / 12.62 |

Across the 30 runs the 1-minute load average ranged from 4.6 to 22.7, so the soak covered both quiet and busy host conditions.

## Failures

None. No run failed or crashed, so there is nothing to analyse.

## What this does and does not show

- With the earlier 17 clean runs, that is 47 clean runs in a row since the two crashes, with evidence capture on for the last 34.
- It does not explain the two earlier crashes. The likely-but-unproven cause stays an emulator or instrumentation process death while a changed build installed under heavy load. If it returns, the saved evidence will show it.
- Unstick rounds used: 0 of 3.
