# Fork notes

**Revera** (`caruno-git/Revera`) is a modified GPL-3.0 fork of [Myspoti](https://github.com/kota-zo/myspoti) / [kota-zo/Orpheon](https://github.com/kota-zo/Orpheon), named as the origin per the project's GPL-3.0 notice (`LICENSE`, `AGENTS.md`).

Modifications in this fork:

- Rebranded package and app labels to **Revera** (`app.revera.dev` across all debug and release builds, updates via `caruno-git/Revera`; APK signing cert `CN=Android Debug, O=Android, C=US`, alias `androiddebugkey`, `SHA-256: 2168918614771421e3247050597896923591cf147edd0ee23bdbd96768a24dac`).
- Visible downloads saved in `Download/Revera` (with backwards-compatible reading of `Download/Orpheon` and `Music/Orpheon`).
- Lyrics and cover embedded in the downloaded file (USLT+SYLT / APIC for MP3, ©lyr / covr for M4A, Vorbis LYRICS + PICTURE + `.lrc` sidecar for FLAC), before the public scan or the private encryption.
- A lyrics badge in the track rows (checked over Wi-Fi only, cached).
- Server-verified profile badges and launcher icons (`ECDSA P-256`).
- Rust ARM64 CDN audio transport (`orpheon-audio-transport`) and Compose backdrop rendering optimizations.
- Login flow and diagnostic log improvements.
- YouTube Music as an Android music account: Home, library, account mutations, web playback, native queue, background playback, lyrics position, downloads through extensions and online radio after downloaded songs. Radio after a playlist is a separate opt-in; recommendation shelves are excluded from the playlist itself.
- YTM document-start content filter adapted from uBlock Origin/uAssets, with source revisions and license notices in THIRD_PARTY_NOTICES.md.
- Immersive regular cover sizing (maximum 45% of the former expansion range) with a separate full-screen switch, and Russian display/thermal-setting translations.
- Full-screen cover bleeds behind the credits and controls with a long eased fade into a stronger blurred reflection, animated geometry when full screen is toggled, and a separate "Animate album cover" switch (independent of Spotify Canvas).

- Apple Music motion artwork: the player shows the album's real animated cover (tall variant in full screen) via Apple's unofficial web-player catalog endpoint (`editorialVideo`), cached per album with a still-cover fallback when an album has none; the old cover zoom was removed.

- Apple motion artwork matching: albums are resolved through the web player's catalog search (the iTunes search misses many albums) with several ranked editions tried until one carries `editorialVideo`; failed lookups are no longer cached as "no motion artwork", and turning Spotify Canvas off now also stops it in the Immersive player, so it cannot hide the animated cover. The lookup is warmed from the mini player, so the artwork is ready when the player opens instead of arriving seconds later.

- Motion artwork reliability: one shared lookup per album (a cancelled caller cannot kill it), one retry with a fresh web token after an auth rejection, H.264 variants preferred with a square/tall fallback on stream errors, and the last lookup outcome shown under Settings > Display > Animate album cover. The mini-player morph was removed again at the user's request: tapping the capsule opens the player as the classic overlay sliding up, pull down dismisses it. Spotify Canvas wins the video decoder over motion artwork (the album header's clip is not composed while the player is open, and the player's motion cover waits while a Canvas is coming), a Canvas stream error retries once, and the two Canvas switches in Settings are one setting kept in sync, so turning Canvas on in one place cannot leave it off in the other.

- Fixed debug signing: debug APKs are signed with one committed public debug key (`base/keystore/debug.keystore.b64`, decoded by the build to `base/keystore/debug.keystore`; alias `androiddebugkey`, cert `CN=Android Debug, O=Android, C=US`, `SHA-256: E6:BB:60:CB:32:C4:E3:A7:25:C7:8A:94:6A:DE:E6:AE:65:F2:4E:12:87:11:52:16:A4:A8:D2:89:19:71:08:89`), so each new debug APK installs as an update over the previous one instead of requiring an uninstall. It is a public debug key with the standard `android` passwords — anyone can sign with it, so it must never be used for releases.

- Apple Music-style album and playlist pages (Immersive look): the cover fills the top of the screen edge to edge and fades into a background colour taken from the cover, which the whole page (track list included) sits on; title, artist and meta line are centred on the fade, with a glass shuffle button, a large Play pill and a glass save ("+") button under them, the album description below (expandable), and download / smart shuffle / move / share as glass circles. A very light cover is shown as a centred card on a light wash of its colour with dark text instead of being cropped full-bleed. An album's Apple motion artwork plays in the header when "Animate album cover" is on (tall variant full-bleed, top-anchored and clipped to the header; square variant on the light card) and pauses once the header scrolls away. Liked Songs and the Classic look keep their previous page. The page colour is picked from the cover's palette swatches by area: light neutrals are summed together (a mostly near-white cover takes the light card variant), chromatic swatches are clustered into hue families and the largest family wins, and a small saturated accent (lettering, a logo) never colours the whole page — saturation alone painted Bad's page the red of its lettering and Off the Wall olive instead of brick red. Darkening for white text happens in HSL so the hue stays the cover's, and muted tints are not saturation-boosted.

Upstream license (GPL-3.0) and credits are kept unchanged.
