# SuperStack

A calm **Substack reader for the Supernote Manta**. Open it and you get the newest posts from the publications you follow, laid out like a front page; tap one and read it a page at a time, in black and white, with no feed, no likes and nothing moving.

It is an ordinary Android app you open and close, not a Supernote plugin. Everything is fetched by the tablet itself over its own Wi-Fi, straight from Substack. It never signs in to anything.

*Not made by or affiliated with Substack or Ratta / Supernote.*

**Status: early, but in use.** It runs on a Supernote Manta: importing a profile's publications, reading, and tapping with pen or finger have been tried there. Its screens are also drawn and checked on a computer (see below). **Nomad (experimental, this branch):** the screens fit themselves to the Nomad's smaller display, drawn a little smaller with fewer rows to a page. That has been checked only on a computer at the Nomad's 1404 × 1872, not on a Nomad.

## What it does

- **Your publications, from your profile.** Type your Substack name once and SuperStack reads the list of publications shown on your public profile. Subscriptions you've hidden from your profile aren't visible to it; add those one at a time by address (`newsletter.substack.com`).
- **Inbox.** The newest posts across everything you follow, eight to a screen, with a dot beside the ones you haven't opened. A checkbox in Setup leaves out posts that take under a minute to read.
- **Filter.** **Filter** in the inbox's bar opens a page of three choices that work together: which posts (all, unread, started), how long a read (under 5 minutes, 5 to 15, over 15), and who from (a publication, or one writer of a publication that has several). The line under the title says what is being shown, and the filter applies to the reading list too. It is forgotten when the app is closed. Swipe or tap **Older** and **Newer** to turn the page.
- **Reader.** Whole pages, never scrolling. Tap the right third of the screen (or swipe) for the next page, the left third to go back, the middle for the menu: back to the inbox, smaller or larger text, close. Swiping back on a post's first page returns to the inbox. A checkbox in Setup keeps that menu bar at the foot of every page. Pictures are shown in shades of grey. It remembers the page you stopped on.
- **Footnotes and links.** Tap a footnote mark and the note rises from the foot of the page; tap anywhere to put it away, or **Go to the notes** to read it at the end (tap its number there to come back). Tap a link and SuperStack asks before opening it in the tablet's browser. If the link is to a post already kept on the tablet, you can read it here instead.
- **Explore.** Substack's own categories (Culture, Technology, Business and the rest), and under each the publications Substack ranks highest in it, 25 at a time, marked *free* or *some posts are paid*. Tap one to read what it's about and **Follow** it; its posts are fetched straight away and join your inbox. **Stop following** works the same way. A publication followed here stays when you re-import your profile.
- **Passages.** Hold a finger on a sentence and it's picked out on grey. Tap another word to stretch the passage to it (swipe to carry on over the page), then choose where it goes. **Save to file** adds it, with the post's title and address, to `Document › SuperStack › Passages.txt` on the tablet, which syncs like any other document. If an app on the tablet accepts selected text, it gets a button of its own (one that calls itself a digest comes first), and **Share…** appears if the tablet has anything to share text with. SuperStack can't write into Supernote's Digest directly: there is no public way for a sideloaded app to do that.
- **Reading fonts.** Setup offers four typefaces for articles: Newsreader (a book serif), Atkinson Hyperlegible (drawn so similar letters are easy to tell apart), OpenDyslexic (weighted letter shapes that some readers with dyslexia find easier to follow) and Playfair Display (a high-contrast, fashion-magazine serif). A checkbox sets every word of the app in the chosen one, with fewer, roomier rows where the typeface needs them.
- **Pen or finger.** Taps and swipes work with either. The pen is given more leeway: its tip may slip further, and a palm landing beside it doesn't swallow the tap.
- **Reading list.** Hold a finger on a post in the inbox, or choose **Save for later** in the reader's menu, and the post gets a bookmark and goes on your reading list. Posts on the list are kept on the tablet however many newer ones arrive, until you take them off the same way. **Saved** in the bar along the bottom shows just those, most recently added first. Every post you've started shows how far through it you are.
- **Offline.** The ten newest posts of each publication are kept on the tablet, so once they're fetched you can read with Wi-Fi off. A post's pictures are fetched the first time you open it.

**Free posts only.** A paid post arrives as the preview Substack gives everyone.

## Install

**On Windows:** put `install.bat` (from this repository) in the same folder as the `.apk` and double-click it. It fetches Google's `adb` tool if the computer doesn't have it, waits for the tablet, and installs the app. You still do step 1 below on the tablet.

By hand, on any computer, sideload it with adb over USB:

1. On the Supernote: **Settings → Security & Privacy → Sideloading**, switch it on, and plug the tablet into the computer.
2. Run `adb install SuperStack.apk` (to update later: `adb install -r SuperStack.apk`).
3. Open SuperStack from the tablet's apps and type your Substack name.

## Build

Needs a JDK (17+) and the Android SDK with build-tools 35.0.0 and platform android-35. No Gradle.

```
ANDROID_HOME=/path/to/android-sdk android/build.sh
```

That writes `android/build/SuperStack.apk`, signed with a throwaway key made in `android/build/`. Keep that key (or set `SUPERSTACK_KEYSTORE` and `SUPERSTACK_KS_PASS` to your own): the tablet only accepts an update signed with the same key as the copy it already has.

## See the screens without a tablet

`android/preview/preview.sh` runs the real screens on a computer (with [Robolectric](https://robolectric.org)) at the Manta's 1920 × 2560 and saves a picture of each in `android/preview/out/`. It needs Gradle as well as the SDK, and fetches a sample feed to draw.

## How it's put together

| File | What it does |
|---|---|
| `Main.java` | The one screen: switches between inbox, article and setup, and fetches in the background |
| `Substack.java` | Reads the publications on a public profile, the categories and each category's ranking (`substack.com/api/v1/…`, unofficial) |
| `Rss.java` | Reads a publication's feed (`https://<publication>/feed`) |
| `Clean.java` | Turns Substack's web HTML into plain reading HTML |
| `Article.java` | Builds the styled text of an article, pictures included |
| `ReaderView.java` | Cuts that text into pages and draws them |
| `InboxView.java`, `ExploreView.java`, `SetupView.java`, `Bar.java`, `Ink.java` | The other screens and drawing helpers |
| `Store.java`, `Prefs.java` | What's kept on the tablet |

Everything SuperStack keeps is in the app's own private storage, and uninstalling it removes all of it, except the passages file, which is yours and stays in Document › SuperStack.

## Not yet

Choosing which publications appear, fetching pictures ahead of time, and exporting a post for pen annotation.

## Credits

The fonts are [Figtree](https://github.com/erikdkennedy/figtree), [Newsreader](https://github.com/productiontype/Newsreader), [Atkinson Hyperlegible](https://github.com/googlefonts/atkinson-hyperlegible), [OpenDyslexic](https://github.com/antijingoist/opendyslexic) and [Playfair Display](https://github.com/clauseggers/Playfair-Display), all under the SIL Open Font License (copies in `android/assets/fonts`). The build script and font loading are adapted from [SuperBoard](https://github.com/weedwhitesandwine/SuperBoard) (MIT, see `THIRD-PARTY.md`).
