# Database

Room, `sonivo.db`, schema 2 (exported to `data/schemas`).

- Catalog: `category`, `artist`, `series`, `series_category`, `track`, `transcript_line`. Replaced in one transaction by a sync.
- User: `liked`, `saved_series`, `followed_artist`, `history`, `recent_search`, `playlist`, `playlist_track`, `download`, `queue_item`, `queue_state`. A sync never deletes these, nor tracks they refer to.
- Migration 1 → 2 adds `transcript_line`; tested with data. There is no destructive fallback: every schema change needs a migration and a test.

Settings are in DataStore (`settings`). Audio files are in `files/downloads` and are left out of backups.
