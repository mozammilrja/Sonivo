# Artwork and licence audit

The Stitch export contains no licence information. Its pictures look AI-generated, which is an assumption: the owner has to confirm where they come from. Generated pictures can often be used commercially, but usually cannot be protected against copying, and a recognisable person is a separate matter.

## Pending permission, development only: not in the release
Folder `provider/mock/src/main/res/drawable-nodpi/`. `scripts/verify-release.sh` fails if one gets into a release.

| File | Shows | Use in debug builds |
|---|---|---|
| `art_osho.webp` | Portrait resembling Osho | Speaker page. **Needs image and personality rights; replace it if in doubt** |
| `art_ripple.webp`, `art_light_ray.webp`, `art_flute.webp`, `art_lotus.webp`, `art_mountains.webp`, `art_forest.webp`, `art_lake.webp`, `art_leaf.webp`, `art_zen_garden.webp`, `art_silk.webp` | Still lifes and landscapes | Covers and category tiles |

Store pictures in `fastlane/` contain none of them either. The release shows symbols on category tiles and a neutral cover until the audio source supplies artwork.

## In the release
| Asset | Source | Licence | Status |
|---|---|---|---|
| `logo_wave.webp`, `ic_launcher_foreground.webp` | Cut out of the Stitch export (DS06) | Owner's brand | **Pending: owner confirms, and checks the name and logo for trademarks** |
| `ic_launcher_monochrome.xml`, `ic_stat_sonivo.xml`, `widget_background.xml` | Drawn for this project | Owner | Approved |
| `ic_*.xml` (about 75) | Material Symbols, Google | Apache 2.0 | Approved |
| `newsreader_*.ttf` | Newsreader, Google Fonts | SIL OFL 1.1 | Approved |
| `hanken_*.ttf` | Hanken Grotesk, Google Fonts | SIL OFL 1.1 | Approved |
| `noto_serif_devanagari_600.ttf` | Noto, Google Fonts | SIL OFL 1.1 | Approved |
| `noto_sans_devanagari_*.ttf` | Noto, Google Fonts | SIL OFL 1.1 | Approved |

## Development only
`sample_a.m4a`, `sample_b.m4a`, `sample_c.m4a`: tones synthesised with ffmpeg for this project.

Attribution for fonts, icons and libraries is under About → Open-source licenses.
