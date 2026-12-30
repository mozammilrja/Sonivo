# Streaming architecture, version 1.1.0

    listener's choice → ProviderManager → AudioProvider.resolveStream() → UrlPolicy → Media3 → media session → notification, lock screen

| Part | Where | Task |
|---|---|---|
| `AudioProvider` | `core:model` | Contract of one source: home, browse, search, tracks, stream address |
| `ProviderRegistry` | `core:model`, filled in `app` | The sources of this build |
| `ProviderManager` | `core:model` | Asks sources at the same time, 20 s limit each (75 s for the first load); keeps ids apart (`archive:…`); knows their real state |
| `AudioCatalogueRepository`, `AudioSearchRepository`, `AudioStreamRepository`, `AudioMetadataRepository` | `core:model`, one implementation in `data` | What screens and player use |
| `PlaybackRepository` | same | Queue, position, history |
| `UrlPolicy`, `SecureHttp`, `ProviderHttp` | `core:network` | Safe addresses, safe redirects, request pacing |
| Archive, podcasts, radio, Jamendo | `provider:online` | Adapters |

- **Adding a source:** implement `AudioProvider` and add one line in `app/.../OnlineProviders.kt` and one in `app/approved-sources.properties`. Player and screens stay as they are.
- **Failures:** a broken source keeps its last titles, is named on Home, in the search and under Audio Sources, and never stops the others.
- **"Connected"** is only shown after a source has delivered titles.
- **Addresses:** asked for when a track opens, reused for ten minutes, renewed after an error. Up to six retries; unsafe addresses and web pages instead of audio are never retried.
- **No audio on disk:** streams are buffered in memory only. Downloads are offered only if a source permits them; none of the online sources is marked that way.
- **Live radio:** no seeking; joins the live programme again after a pause.
- **Database 3:** source, licence and attribution per title, podcast feeds. Existing data is kept (tested migration).
- **Build types:** debug starts with the labelled sample catalog and can switch on real sources; staging contains all configured real sources; a release only the approved ones (`app/approved-sources.properties`).
