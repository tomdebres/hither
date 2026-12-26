<div align="center">

<img src="docs/brand/hither_icon.svg" alt="" width="96">

# Hither

### Your Seerr, on the TV

Browse, search and request films and series on your own [Seerr](https://github.com/seerr-team/seerr) server, from the sofa.

**[Download for Android TV](https://github.com/tomdebres/hither/releases/latest)** &nbsp;·&nbsp; [How to install](docs/guide/installing.md) &nbsp;·&nbsp; [Guide](docs/guide/signing-in.md) &nbsp;·&nbsp; [Which servers work](#which-servers-work) &nbsp;·&nbsp; [Report a problem](https://github.com/tomdebres/hither/issues)

<img src="docs/pictures/walk.webp" alt="On Android TV: moving through Trending, opening Spider-Man: Across the Spider-Verse and requesting it" width="860">

**The whole tour, in 44 seconds**

https://github.com/user-attachments/assets/747b2d19-b125-4b32-8fd3-5c5fc69f7789

<br><br>

</div>

<table>
<tr>
<td width="50%" valign="middle"><h3>Find something to watch</h3>Trending, popular and coming soon, with your recent requests on top. See at a glance what you already have.</td>
<td width="50%"><img src="docs/pictures/apple-tv-discover.webp" alt="Discover on Apple TV: a row of trending posters, some ticked as already in the library" width="430"></td>
</tr>
<tr>
<td width="50%"><img src="docs/pictures/android-title.webp" alt="The Wild Robot on Android TV: its poster, facts, review scores and a Request in 4K button" width="430"></td>
<td width="50%" valign="middle"><h3>Ask for it from the sofa</h3>A film straight away, a series by season, and in 4K where your server allows it.</td>
</tr>
<tr>
<td width="50%" valign="middle"><h3>Know when it's ready</h3>Every request and where it has got to. Ready titles show up on the TV's own home screen.</td>
<td width="50%"><img src="docs/pictures/android-requests.webp" alt="My Requests on Android TV, each marked Requested or Available" width="430"></td>
</tr>
<tr>
<td width="50%"><img src="docs/pictures/android-sign-in.webp" alt="Sign-in on Android TV, with a server found on the home network" width="430"></td>
<td width="50%" valign="middle"><h3>No address to type</h3>Hither looks for your server at home. Then use your Plex, Jellyfin, Emby or Seerr account.</td>
</tr>
</table>

## On both TVs

Each app has its own look: the Apple TV app is built from Apple's own controls, the Android app from Compose for TV's.
The two share one engine, `core` (Kotlin Multiplatform): the Seerr client, the models and the request rules.

<div align="center">

<img src="docs/pictures/both-tvs.webp" alt="Hither on an Apple TV and an Android TV" width="800">

</div>

## Installing

**Android TV and Google TV** (Android 9 or later). Hither isn't in the Play Store yet, so it takes a few more steps, once:

1. In the TV's Settings, open System, then About, and press OK on **Android TV OS build** seven times.
2. Install **Downloader by AFTVnews** from the Play Store on the TV.
3. In Downloader, type the code **`6285894`** and choose **Load**.
4. Allow Downloader to install apps when the TV asks, then choose **Install**.

**[Every step in full](docs/guide/installing.md)**, with installing from a computer, updating, and what to do if the TV refuses.

**Apple TV** (tvOS 26 or later). Hither isn't in the App Store yet; the test version is open to anyone, through Apple's TestFlight:

1. Install **TestFlight** from the App Store, on the Apple TV and on an iPhone or iPad with the same Apple Account.
2. On the iPhone or iPad, open **[Hither's test link](https://testflight.apple.com/join/tNEQmaS1)** and accept.
3. On the Apple TV, open TestFlight and install **Hither TV**.

**[More about the test version](docs/guide/installing.md#apple-tv)**: how long it lasts, and updating.

## Guide

- [Installing](docs/guide/installing.md): getting Hither onto the TV, and updating it
- [Signing in](docs/guide/signing-in.md): finding your server, and the ways in
- [Requesting](docs/guide/requesting.md): films, series, and what the labels mean
- [Approving](docs/guide/approving.md): from the TV, behind a PIN
- [Common problems](docs/guide/problems.md): and how to report one

## Everything it does

- **Discover:** recent requests, trending, popular films and series, and what's coming; each popular list in full,
  with sort and filters.
- **Search**, and a page for each film, series and person: the overview, cast and crew, seasons, and related titles.
- **Requests:** a film straight away; a series by season, in 4K where the server allows. Your requests and their
  status, with a long press to cancel one still pending.
- **Issues:** report a problem with a title, and follow the ones reported.
- **Approving**, for a household's admin: a separate admin sign-in behind a PIN, with the queue of requests waiting.
- **On the home screen:** Android TV's "Ready to watch" channel and Watch Next; the Apple TV's Top Shelf.
- **Sign-in:** Hither looks for the server on your home network, or you type its address. Then a Seerr account, a Jellyfin or
  Emby account, Jellyfin's Quick Connect, or Plex by code.

**Hither is independent:** not made by, affiliated with or endorsed by the Seerr project. It has no server of its own.

## Which servers work

- **Seerr 3.0 and later.** Jellyfin's Quick Connect came with Seerr 3.4; on an older server, sign in with a username and
  password.
- **Jellyseerr 2.7.3**, the last release before it became Seerr: everything but Quick Connect.
- **Older Jellyseerr releases, and Overseerr,** have not been tested.

Tested with Jellyfin on Jellyseerr 2.7.3 and on Seerr 3.0.0, 3.3.0 and 3.5.2.

## Privacy and credits

- [`docs/privacy.md`](docs/privacy.md) (Android) and [`docs/privacy-tvos.md`](docs/privacy-tvos.md) (Apple TV) say what
  the app keeps on the device and what it sends: to your Seerr server, to your own home network while it looks for that
  server, to plex.tv if you sign in with Plex, and to TMDB's image server for pictures. Pictures come from your server,
  or from TMDB's image server when your server doesn't keep its own copies (Seerr's Image Caching off).
- Film and series data comes from [TMDB](https://www.themoviedb.org) through Seerr. This product uses the TMDB API but
  is not endorsed or certified by TMDB ([`docs/attribution.md`](docs/attribution.md)).
- [`THIRD-PARTY.md`](THIRD-PARTY.md) lists the code, fonts and marks Hither uses and their licences.

## Building

**Android TV** (Android 9 or later): JDK 21 and the Android SDK.

```sh
./gradlew :app:assembleDebug        # app/build/outputs/apk/debug/
```

**Apple TV** (tvOS 26 or later): a Mac with Xcode 27.2 and [XcodeGen](https://github.com/yonaskolb/XcodeGen).
`scripts/xcode.sh` says where the scripts look for Xcode; with it somewhere else, set `DEVELOPER_DIR`.

```sh
./gradlew :core:assembleHitherCoreReleaseXCFramework   # the shared engine, for tvOS
scripts/tvos-app build                                  # the app, for the simulator
```

**Tests:** `./verify --fast` runs the unit tests and the repository's own checks (about a minute); `./verify` adds the
builds, lint and, on a Mac, the tvOS app's tests. The Android device tests run on an Android TV emulator with
`./gradlew connectedDebugAndroidTest`. The tests run against `scripts/fake-seerr`, a scripted stand-in for a Seerr
server, never a real one, but for `RealServerTest`: it makes every call the apps make on a throwaway server you name, and
is skipped when you name none.

## Development

Hither is developed in a private repository; this one receives a copy with each release. Issues are welcome here:
in the app, Settings › Report a Problem with Hither shows a QR code that opens the form with your version filled in.
Pull requests are welcome too: they are carried over into the private repository by hand, and land here with the
next release. Comments in the code that cite a numbered decision ("DECISIONS 365") refer to the maintainers' design
log, which is not published.

## Licence

[MIT](LICENSE).

<sub>Film and series pictures and details come from [TMDB](https://www.themoviedb.org); the artwork belongs to its owners.</sub>
