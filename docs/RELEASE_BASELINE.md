# Release baseline

State found on 31 December 2026 before the final release work, commit `87cb331`.

| Item | Value |
|---|---|
| Branch | `universal-streaming`, 6 commits ahead of GitHub, nothing uncommitted |
| Commits | `8467771`, `de1f63c`, `8b6289b`, `3cb8ba0`, `98fe936`, `87cb331` |
| Package, version | `com.sonivo.audio`, 1.3.0 (4) |
| minSdk, targetSdk, compileSdk | 26, 37, 37.2 |
| Tools | Gradle 9.9.4, Android plugin 9.5.3, Kotlin 2.4.21, JDK 21 |
| Release build | Minified, resources shrunk, not debuggable, podcasts as the only source |
| Signing | Configured from the environment or an untracked file; **no key exists** |

## Files
| File | SHA-256 |
|---|---|
| `sonivo-1.3.0-release-unsigned.apk` | `657eedd1ab5aff1e5dace1d7afea1a42529cfe39292f883385726e19c75b2bc8` |
| `sonivo-1.3.0-release-unsigned.aab` | `91004c08155c89ec3694c93707783cff81d71cd670a8300a521f824b8d297e6f` |
| `sonivo-1.3.0-debug.apk` | `9371918d240f4b33d96e1b4ea721fdbfbc077d8391fa999400f5154af0a60650` |

These are kept in `dist/baseline-87cb331/`.

## Finding
The packages contained the code of `87cb331`, but were built just before that commit, so the APK itself names `98fe936`. `package-candidate.sh` now refuses such a package. They are replaced, because the phone test found defects ([test report](TEST_REPORT_1.3.0.md)).
