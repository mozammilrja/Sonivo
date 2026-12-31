# Database

Room, `sonivo.db`, schema 4 (exported to `data/schemas`).

- Catalog: `category`, `artist`, `series`, `series_category`, `track`, `transcript_line`. A sync replaces the home page in one transaction; unused titles are removed at the next start.
- User: `liked`, `saved_series`, `followed_artist`, `history`, `recent_search`, `playlist`, `playlist_track`, `download`, `queue_item`, `queue_state`, `podcast_feed`. A sync never deletes these, nor tracks they refer to.
- Migration 1 → 2 adds `transcript_line`; 2 → 3 adds sources, licences and podcast feeds; 3 → 4 adds the tables for YouTube videos, apart from all audio tables; all tested with data. Rows from YouTube carry the time they were fetched and are deleted after 26 days; saved videos keep only their number. There is no destructive fallback: every schema change needs a migration and a test.

Settings are in DataStore (`settings`). Audio files are in `files/downloads` and are left out of backups.
