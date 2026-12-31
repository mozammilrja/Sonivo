# Baseline before 1.3.0

31 December 2026, commit `8467771` (1.2.0), branch `universal-streaming`.

| Area | State found |
|---|---|
| Modules | 16: `app`, `core:{model,ui,network}`, `data`, `provider:{mock,oshoworld,online,youtube}`, `service:{playback,widget}`, `feature:{browse,player,library,settings,video}` |
| Screens | 40 from the first design, 18 states, 5 for videos, 2 widgets |
| Working | Playback with session, queue, crossfade, equalizer, sleep timer, downloads, library, playlists, search in Hindi and English, five audio adapters, YouTube search and player |
| Tests | 171 unit tests, 43 device tests |
| Missing | YouTube key, signing key, permission for four sources |
| Known defects | None open; limits in KNOWN_ISSUES |
| Design | Green on black, Inter, round chips and boxes: close to other music apps |
| Limits of the structure | Home was one long list with filters. Artists come from series, so there is no biography. Audio languages are only Hindi and English |

**Decision:** keep all modules. New are only `Editorial.kt` with the shapes, and pages inside existing modules. The module list suggested in the brief has the same boundaries under other names.
