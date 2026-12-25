# GlassCast

![GlassCast: every show, in its own color](docs/images/banner.jpg)

GlassCast is a podcast app for Android phones and Google TV. I started it after
moving over from an iPhone, because I couldn't find an Android podcast app I
actually liked using.

You can download the latest APK from the
[releases page](https://github.com/theglassmaker/GlassCast-for-Android/releases/latest).
The app checks that page for updates itself, so you only need to install it once.
If you use Obtainium, you can add it there instead.

[<img src="docs/images/obtainium.png" alt="Get it on Obtainium" height="48">](https://apps.obtainium.imranr.dev/redirect?r=obtainium://app/%7B%22id%22%3A%22com.glasscast.app%22%2C%22url%22%3A%22https%3A%2F%2Fgithub.com%2Ftheglassmaker%2FGlassCast-for-Android%22%2C%22author%22%3A%22theglassmaker%22%2C%22name%22%3A%22GlassCast%22%7D)

There's more about it, in English and Korean, at
[theglassmaker.github.io/glasscast](https://theglassmaker.github.io/glasscast/).

<p align="center">
  <img src="docs/images/player.webp" width="24%" alt="The player, in the colors of the episode's cover">
  <img src="docs/images/latest.webp" width="24%" alt="Latest, with new episodes from every show you follow">
  <img src="docs/images/show.webp" width="24%" alt="A show's page, tinted by its cover">
  <img src="docs/images/speed.webp" width="24%" alt="Speed and sound, with Skip silence and Boost voices">
</p>

## What it does

The player takes its colors from the cover of whatever you're listening to, and
so do the mini player and the tab bar.

There are three looks to choose from in Settings. Besides the original one,
there's Sea Glass, where the pages are paper, the titles are set in a serif,
and the buttons are pieces of frosted glass in the colors of your shows.

![Sea Glass, the second look](docs/images/sea-glass-screens.jpg)

And there's Material Glass. The pages are flat and full of color, and a show's
page takes two of its cover's colors. Only what floats is glass: the tab bar,
the mini player and the menus, which bend and blur whatever is behind them.
You can have it frosted, or liquid, which is clearer. When you scroll, the mini
player shrinks into a bubble beside the tab bar. Swipe up on either one to open
the player.

![Material Glass, the third look](docs/images/material-glass-screens.jpg)

You can put a picture behind the whole app too, in Settings under Appearance.
There are twelve, from lemons and wildflowers to sea glass and dewdrops, and
any of them goes with any look. There's also one that follows the weather where
you are, realistic or drawn, with rain, snow and lightning that move. Or pick
one sky and keep it. The weather only needs a rough area, about 10 km across,
and you can type a city instead of sharing your location.

![Backgrounds behind the app](docs/images/backgrounds.jpg)

You can also pick your own app icon in Settings. There are nineteen, in three
sets that match the looks.

Any show can have a cover of your own, in Settings under Appearance. If you'd
like one that's drawn, GlassCast sends the show's cover to whichever AI app you
use, with a prompt that asks for a flat illustration of it, and you choose the
picture that comes back. Or pick any square picture from your phone that's at
least 600 pixels a side. The whole app takes its colors from it.

Your library opens with Continue Listening, the episodes you're part way
through with the time you have left. You can group shows into folders, the way
you would apps on a home screen, and give a folder a cover from your photos.
Each cover shows how many new episodes you haven't played. Pinch the grid to make the covers bigger or smaller.

The clock button opens your history: your week, month or year as tubes that
fill up in the colors of what you listened to, and every episode under it, day
by day, with a search. Pick a day to see just that one. It also counts how much
time speed and Skip silence saved you. When a new episode looks like one
you've already heard, a rerun or a "best of", it's tagged so you can skip it.

Skip ads finds the ads in your downloaded episodes by hearing them again: an ad
that turns up in more than one episode or show gets skipped, with an Undo in
case it got one wrong. It all happens on your phone, with no AI and no account.
On a foldable, the player puts the cover beside the controls when it's open.

Transcripts follow along line by line as you listen. When a show doesn't publish
one, GlassCast can make it with your own Groq or Deepgram key, and every
transcript made that way is shared to GlassCast cloud so other listeners get it
without making their own. GlassCast only talks to the cloud when you open or
make a transcript. Shows without chapters get them made from the transcript,
and a rail down the side of the transcript lets you drag from one chapter to
the next. The theme a show plays at the start and end of its episodes can skip
itself in downloaded episodes, the same way ads do.

Swipe an episode left to download it, or right to mark it played. On a show's
page that takes the ones before it along, and Undo brings them back. In the
player, slide along the bar at the bottom to get to Up Next, the transcript,
bookmarks, speed or the timer. You can read an episode's notes, change the
speed, skip silences, boost quiet voices, and set a sleep timer. Shaking the
phone restarts the timer. You can bookmark a moment in an episode and write a
note on it.

If you'd rather have less on the screen, Simple Player leaves three big buttons
under the cover, and Simple Menu puts an episode's choices in round buttons
around your finger.

Discover suggests shows based on the ones you already follow, with charts from
the country you're in or any country you pick. That's worked out on your phone.
You don't need an account, and nothing about what you listen to is sent to me.
The [privacy policy](https://theglassmaker.github.io/glasscast/privacy/) has the
details.

It can also tell you when new episodes come out, download episodes for offline
listening (or download a show's new episodes by itself on Wi-Fi), cast to a
Chromecast or Google TV, sync with a gPodder or Nextcloud server, and import or
export OPML if you're bringing your shows from another app. You can sign in
with Google so your shows, progress, bookmarks and history follow you to
every phone (they're kept in one file in your own Google Drive, and the covers
you changed in a folder next to it, not on a server of mine, and GlassCast
can't open anything else there), or save them to a
backup file instead. There's a home screen widget, and
long-pressing the icon gets you straight to Resume, Latest, Search or Downloads.

The same APK installs on Google TV, where it has its own interface made for the
remote, in all three looks. The backgrounds are there as well, and the
weather, which moves there too. You can sign in with Google by
scanning a QR code with your phone, and the TV picks up where your phone left
off.

![GlassCast on a TV, in its three looks](docs/images/tv-screens.jpg)

It's free, and there are no ads. If you'd like to support it, you can
[buy me a coffee](https://buymeacoffee.com/theglassmaker).

## Android Auto

GlassCast works in Android Auto. In the car there are four tabs: Home, with
Continue Listening and Up Next; Library, with your shows and your history;
Latest; and Downloads. Episodes show how far in you are, and you can add one
to Up Next or mark it played from the list. What you play in the car is still
there when you open the app afterwards.

Since it's installed from GitHub and not the Play Store, Android Auto hides it
until you allow unknown sources. Open Android
Auto's settings, tap the version number about ten times to unlock developer
settings, then open the menu in the top corner, choose Developer settings, and
turn on Unknown sources.

## Xiaomi and HyperOS

HyperOS stops apps from running in the background unless you tell it not to.
For new-episode notifications, open GlassCast's App info, turn on Autostart,
and set Battery saver to No restrictions.

## OPPO and ColorOS

ColorOS closes background apps even more eagerly. Open GlassCast's App info,
go to Battery usage, and turn on Allow background activity and Allow auto
launch.

## If it crashes

The next time you open GlassCast, Settings has a Crash report row under About.
Tapping Send lets you share the report however you like, by email or in a
[GitHub issue](https://github.com/theglassmaker/GlassCast-for-Android/issues/new?template=crash-report.yml).
It stays on your device unless you send it, and it's deleted once you do.

## Building it

Open the folder in Android Studio and run it. It needs Android 8.0 or newer.
My notes on how it's put together, and why some things are done the way they
are, are in [docs/DEVELOPMENT.md](docs/DEVELOPMENT.md).

## License

GlassCast is free software under the GNU General Public License v3.0. You can
use it, change it and share it, as long as what you share stays under the same
license with its source available. The full text is in [LICENSE](LICENSE).

## Credits

The typeface is [Google Sans Flex](https://github.com/googlefonts/googlesans-flex)
by Google, used under the SIL Open Font License (see GOOGLE-SANS-FLEX-OFL.txt).
The Original look has it bold and crisp, and the Material Glass look has it
lighter, with the ends of its letters rounded.
Google Sans is a trademark of Google; GlassCast isn't affiliated with Google.

The Sea Glass look sets its text in [Figtree](https://github.com/erikdkennedy/figtree)
by Erik Kennedy, also under the SIL Open Font License (see FIGTREE-OFL.txt).

The Material Glass look started from [Rikin Marfatia](https://x.com/heyrikin)'s
[Material Glass](https://github.com/Rahkeen/MaterialGlass), his blend of
Material 3 Expressive and glass. GlassCast has its own code for it.

Most of the Material Glass look's symbols
are [Material Symbols](https://github.com/google/material-design-icons) by
Google, used under the Apache License 2.0 (see MATERIAL-SYMBOLS-LICENSE.txt).
The way its glass bends what's behind it is adapted from
[Liquid-Glass-Android](https://github.com/QWEA0/Liquid-Glass-Android), used
under the MIT License (see LIQUID-GLASS-ANDROID-LICENSE.txt).

The weather is from [Open-Meteo](https://open-meteo.com), whose data is offered
under [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/). Its list of
cities is based on [GeoNames](https://www.geonames.org).

The Sea Glass look sets its titles in
[Newsreader](https://github.com/productiontype/Newsreader) by Production Type,
also under the SIL Open Font License (see NEWSREADER-OFL.txt), and Korean ones in
[Noto Serif KR](https://github.com/notofonts/noto-cjk) by Google and Adobe, under
the same license (see NOTO-SERIF-KR-OFL.txt). Its glass is adapted
from the [Sea Glass](https://github.com/mttmcknn/sea-glass) library for
Compose, used under the Apache License 2.0 (see SEA-GLASS-LICENSE.txt).
