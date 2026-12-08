# Unsplice

<img src="artwork/logo.png" alt="Unsplice logo" width="140">

Unsplice is a podcast player for Android. It downloads episodes to your phone.
It scans the audio on your phone and finds ad breaks. The player jumps over
clear ad breaks on its own. For breaks with less certainty, the player shows a
"Skip ad" button instead.

## Screenshots

| Your library | Ad breaks in the player |
| --- | --- |
| <img src="artwork/screenshots/01-library.png" alt="Home screen with continue listening and a subscribed show" width="270"> | <img src="artwork/screenshots/03-player-ads.png" alt="Player showing the list of detected ad breaks for an episode" width="270"> |

| Detected ads on a show page | Search for shows |
| --- | --- |
| <img src="artwork/screenshots/02-show-ads.png" alt="Show page with detected ad breaks listed under an episode" width="270"> | <img src="artwork/screenshots/04-discover.png" alt="Discover screen with podcast search results" width="270"> |

| The Up Next queue |
| --- |
| <img src="artwork/screenshots/05-up-next.png" alt="Up Next queue with episodes waiting to play" width="270"> |

## Why you need it

Podcast apps play the audio file that the show sends them. The ads are inside
that file. Most players do not know where an ad starts or ends.

Many hosts now insert ads into each download. The same episode can carry
different ads on different phones. Each break sits at a different position.

You must press the forward button again and again to pass an ad. You often
land in the middle of the show, or still inside the ad. This is hard when you
walk, drive, or listen with your phone in your pocket.

Unsplice does this work for you. It finds the breaks after the download
starts. Then it skips the breaks while you listen.

## How it works

Unsplice downloads an episode first. A stream can carry different ads from
the downloaded file. The app scans the file that you will hear in the queue.

The app looks for several clues. Each clue adds certainty.

1. **Labels in the file.** Some shows mark ad breaks in a chapter list. The
   file or the podcast feed can carry a chapter with a name such as "Ad
   break" or "Sponsor". A clear label is strong evidence.
2. **A sound map from the host.** Omny Studio and ART19 publish a graph of
   sound levels for the show without ads. The graph shows how loud the sound
   is at each moment. Unsplice slides this graph along your audio. It stops
   where the sound matches again. The gap between the two matches is the ad.
3. **Repeated sounds.** Hosts insert the same ad into many episodes. Unsplice
   makes a short code for each piece of sound. This code is a fingerprint. If
   the same fingerprint appears again in another episode, the repeat is
   likely an ad.
4. **Words in the transcript.** Many feeds include the episode text with
   timestamps. Sponsor wording near a break is a clue. Examples are "brought
   to you by" and similar phrases.
5. **Joins in the file.** An inserted ad often changes the file encoding at
   the join. The encoding is the quality setting of the audio. A sudden
   change at the start and end of a segment points to a stitched-in ad. A
   loud stretch between quiet pauses can also be an ad.

Strong evidence skips a break on its own. Weaker evidence shows only the
"Skip ad" button. Two weak clues can combine into strong evidence. For
example, sponsor words plus file joins at both ends can make an auto skip.

## You stay in control

- Tap **Undo skip** to go back if the player skips part of the show.
- Tap **Keep audio** on a break to hear it. The player will not skip that
  break again.
- Mark a missed ad in a transcript. Unsplice learns that sound and skips
  the same ad in later episodes. You can clear learned ads in settings.
- Turn auto-skip off for one show. The toggle sits on the show page.
- Set a skip time for the intro and the outro of each show.
- Use the player extras: playback speed, a sleep timer, trimmed silence,
  and voice boost.

## Limits

Ad finding is experimental. Unsplice can miss an ad. It can also mistake a
repeated part of the show for an ad. The undo and keep controls fix most
mistakes.

Ads that the host reads into the show are hard to find. Each such ad is
unique to one episode. Labels and transcripts help in this case. Network ads
that repeat across episodes are easier to find.

## Everything else a podcast player does

Search for a show by name, or paste a podcast feed address. Import your
subscriptions from an OPML file. These features cover daily listening:

- Download episodes for offline listening, or stream an episode at once.
- Build an Up Next queue and reorder it with the arrow buttons.
- Resume each episode where you stopped. Positions save between sessions.
- Filter episodes across all shows: new releases, in progress, downloaded,
  and starred.
- Auto-download new episodes of a show, if you turn that setting on.

## Install

Download the signed APK from the
[latest GitHub release](https://github.com/karangattu/unsplice/releases/latest).
Open the file on your phone and allow the install if Android asks. Newer
releases update the app in place and keep your shows and positions.

The app needs Android 8 or newer. It checks for a new release about every
six hours. A Download banner appears on the Home screen when an update is
ready.

## Build from source

You need Android SDK 36, NDK 27.1.12297006, CMake 3.22.1, and JDK 17. Set
`ANDROID_HOME` to your SDK folder. Then run:

```sh
./gradlew :app:testDebugUnitTest :app:assembleDebug
```

See [docs/development.md](docs/development.md) for build and release details.