# BLE OpenEPaperLink - Android app

[![Build APK](https://github.com/atc1441/BLE_OpenEpaperLink_APP/actions/workflows/release.yml/badge.svg)](https://github.com/atc1441/BLE_OpenEpaperLink_APP/actions/workflows/release.yml)

**[⬇ Download the latest APK](https://github.com/atc1441/BLE_OpenEpaperLink_APP/releases/latest)** - every push to `main` publishes a new signed release.

Android 8.0 (API 26) or newer. See [BUILDING.md](BUILDING.md) to build it yourself.

---

An Android app for electronic shelf labels running the ATC_BLE_OEPL firmware.
The phone draws the card, reduces it to the two to four colours the panel
actually has, packs it and pushes it over Bluetooth LE. No server, no companion
app, nothing else running in the middle.

The firmware itself, and a browser tool that explains it and can put an image on
a tag without any app at all, live here:
**[ATC_BLE_OEPL_Image_Upload](https://atc1441.github.io/ATC_BLE_OEPL_Image_Upload.html)**.
The binary this app offers to flash over the air is the one published at
[ATC_BLE_OEPL.bin](https://atc1441.github.io/ATC_BLE_OEPL.bin).

A display out of Bluetooth range can be served instead through an
[OpenEPaperLink](https://github.com/jjwbruijn/OpenEPaperLink) access point on the
same network - another floor, a shop, anywhere the access point can hear the tag
and the phone can reach the access point.

<p align="center">
  <img src="docs/screenshots/displays.png" width="31%" alt="The list of displays">
  <img src="docs/screenshots/overview.png" width="31%" alt="What one display is doing">
  <img src="docs/screenshots/design-editor.png" width="31%" alt="The design editor">
</p>

## What it does

- **Finds displays by what they broadcast.** Model, firmware and cell voltage are
  in the list before you add anything, so you know what you are adding.
- **Every display has its own settings** - content, look, interval, quiet hours.
  Two panels on the same wall can show different things on different schedules.
- **A new display starts out with a design off the shelf**, drawn at random
  rather than the same weather card every time, so the first thing a panel shows
  is one of the things it can do. The dice are loaded in one direction only: a
  design that has an arrangement for that panel's shape comes first, and of
  those the ones that can draw everything they show right now - no point handing
  a brand new display a design whose subject is a calendar the app may not read
  yet.
- **Choosing a design says what it is still waiting for.** A design is picked
  from a shelf of pictures drawn with made up data, so the one that looked best
  in the list is often the one that arrives on the panel with a hole where the
  weather was. If it draws the forecast and no place is set, or appointments and
  the calendar was never allowed, or a picture that was never chosen, a notice
  says so and the one tap that puts it right is on it. Nothing is shown when
  nothing is missing, and it is never a gate: the design is on the panel either
  way.
- **A display that has gone quiet is marked for it**, amber first and then red.
  A panel on a wall fails silently: the battery runs out, somebody takes it
  down, Android stops letting the app wake up for it, and the card carries on
  showing last Tuesday in perfect weather. The list now says so - the dot, the
  card's own edge and the line under the name, which stops reporting when it was
  last heard and says how long it has not been. The thresholds are that
  display's own rhythm rather than a fixed number of hours: three rounds of its
  interval for amber, eight for red, with the quiet window added on top, so a
  panel set to once a day is not in trouble for being a day old and one set to
  every quarter of an hour is in trouble long before that. The mark clears
  itself the moment anything is heard again, and the background screen counts up
  whatever is still quiet. So does the notification the app keeps in the shade:
  folded up it leads with how many are offline and how many have merely gone
  quiet, and pulled open it names them with how long each has been silent. The
  shade is the one place the app is on screen without being opened, and a panel
  that has stopped answering is exactly the thing nobody goes looking for.
- **Around forty card layouts**, every one previewed live with that display's own
  data: weather now, forecast, rain, clock, date, appointments, a week view, a
  month sheet, a news feed, a QR code, countdowns, dashboards, a poster, a
  picture, free text, what is playing, what just arrived on the phone.
- **A test pattern** for the panel rather than for what it says: the outermost
  ring of pixels, a marked corner that tells you at a glance whether the buffer
  went on the right way round, lines of one to four pixels, the panel's own three
  colours side by side, a chequerboard of single pixels for ghosting, a cross on
  the exact middle and the buffer size in figures. No words on it, so it reads
  the same in any language.
- **A display's own Design screen is ordered the way it is used.** What is on
  the panel right now comes first, outlined and with a pencil beside it; then
  your own designs, each one marked as editable and drawn with that display's
  data at its panel size; the app's own cards last. The pencil opens that design
  in the editor with this display as the panel it is drawn against, and the way
  back puts the changed picture on the panel. A switch at the top hides
  everything that cannot be edited. The display's own page carries the same
  shortcut: when a design of yours is on the panel, one button opens it - and so
  does the picture of the card itself, which is what you are looking at when you
  decide it should say something else. Tapping it on a panel showing one of the
  app's own cards goes to the shelf of designs instead. The same way in sits in
  the three dot menu of every card in the list.
- **Your own designs.** A design is a small file, not code: boxes in percent of
  the panel, text set as large as its box allows, variables like
  `{{weather.temp}}`. Fifteen kinds of element: text, areas, lines, circles,
  symbols, the weather symbol, a picture, a QR code, lists, rain columns, a bar
  that fills to a percentage, a chart of the hours, days or weeks ahead, a clock
  face with hands, the moon as it stands tonight and the allergy calendar.
  Around a hundred and thirty variables -
  the clock down to the hour, the forecast by day and by hour, the wind's
  quarter, the length of the day, the moon in words, what this display is and
  how it has been doing, what the phone is playing. Drag an element to move it, drag its corner to resize.
  A text can wrap over several lines, and a placeholder can name alternatives -
  `{{text|display.name}}` is the text you typed in, and failing that the
  display's own name, so a design is never blank just because one display has
  not been filled in yet.
- **Every design is laid out twice**, once for panels wider than they are tall
  and once for panels the other way round, and each display is handed the one
  that fits its own. Percentages carry a layout from a price tag to a wall panel
  but not around the corner: what sits beside something on a wide panel belongs
  under it on a tall one. The editor has a Wide/Tall switch, previews the side
  you are working on at that shape, and offers to start the second side from the
  first.
- **The designer works before the first tag arrives.** With nothing paired yet
  there was no panel to draw against, so the list of designs had no pictures on
  it and the editor opened on a blank white rectangle. It now falls back to a
  stand-in panel, a 2.9 inch three colour tag, and everything draws: previews,
  outlines, the quantiser, the lot. The moment a real display is paired, that
  one is used instead.
- **Figures are dialled, not typed.** Tap an element and a sheet comes up from
  the bottom with the panel still in view above it: a slider for each figure
  between a minus and a plus that run while held, the reading above it, and the
  card redrawn as the slider moves. Every step gives a small knock under the
  finger, and so does a box landing on a guide while you drag it, so the hand
  can steer while the eye stays on the panel. The reading is a button too, for
  the times you know the number. Nothing is lost on the way out - the sheet
  keeps what was dialled however it is closed - and one button at the bottom
  puts the element back the way it was. Three buttons do the arithmetic that is
  not worth dialling: centre across, centre down, fill the panel.
- **The editor snaps** while you drag: a box lines up with the panel's edges and
  middle, and with the edges and middles of everything already on it, and the
  line it landed on is drawn while your finger is down. Any element can be
  duplicated in one tap, which is how a row of three days gets built. The panel itself
  never scrolls: it stays above the list of elements for as long as the screen
  is open. Move a box and its row is picked out below and brought into view
  while the picture stays where it is; change a figure in that row and the
  panel above shows it at once, so both halves of the work are in sight
  together.
- **Thirty three of them come with the app**, written in that same format rather than
  in code: weather, a three day forecast, rain as bars, a clock, today with the
  agenda beside it, appointments, notifications, readings, what the tag says
  about itself, a door sign, a shelf label with a code, a poster, a photo with a
  strip - and five built around the newer kinds: a clock face with the day and
  the moon beside it, the temperature of the hours ahead as a line over the rain
  as columns, three bars that fill to the tag's cell, the phone's and the
  humidity, the moon tonight with sunset and sunrise, and the week as a shape.
  Four more came later: what the phone is playing, one appointment as large as
  the panel allows for a door, the clock, the sky, what is next and what came in
  one to a corner, and the next four hours in columns over the day's temperature
  as a line. Six more draw on the Content screen below: the headlines of a feed,
  the watch list as a column of prices, one price as large as the panel allows
  with its last month under it, the newest poll as a list and as columns, the
  allergy calendar on its own, and all of it at once - a headline, two prices and
  the pollen count on one panel. Five more mix the new with the old, which is
  what a panel on a wall actually wants: a morning greeting over the sky, the
  first headline and what is next; a front page with two headlines and two
  prices; everything you check at the door, from how warm it is to what is in the
  air; a wall board with the clock, the sky, a headline and the prices one to a
  quarter; and the poll as columns beside what is being written about it. Each of
  them is arranged both ways round. Each one says under its name
  which part of it is worth changing first,
  so the way to the design you want is to open the nearest one and move things
  about. Changing one keeps the change; deleting one keeps it deleted; the menu
  on that screen puts them all back as they came.
- **Symbols are picked by looking at them.** The symbol chooser draws all
  thirty-nine of them with the same code that draws them on the panel, in the
  two colours the panel has, so what is picked is what appears - rather than a
  column of words like "plug" and "bolt" tried one at a time. The variables are
  grouped and each says what it reads right now, which is the difference between
  choosing one and guessing.
- **A brief for an AI.** One button produces everything something else would need
  to design for exactly this panel - resolution, colours, the rules e-paper
  imposes, the annotated schema and every variable with what it says right now.
  Paste the answer back and it draws.
- **Paste back whatever you were given.** What comes out of a chat window is
  rarely a bare file: it arrives inside a code fence, with a sentence either
  side of it, with the quotation marks turned typographic, with a comment
  explaining a line or one comma too many. All of that goes in. The design is
  read out of the text, and a line above it says at every keystroke what was
  found - the name and how many elements, or which line is the problem and why.
  Several designs in one answer are offered as a list to pick from or saved all
  at once.
- **Firmware updates over the air**, one display or several.
- **The app updates itself.** Installed from a file it has nobody to tell it
  that it has aged, so it asks the release page every few hours and once when it
  is opened. A newer build is worth one notification, and a tap on that
  notification lands on the offer to fetch the file and hand it to Android's
  installer - not on a release page in a browser, where picking the right file
  out of the assets would be your job again. What changed is still one button
  away for whoever wants to read it first.
- **The whole setup in one file.** Every display, every per display setting and
  every design written out where you choose, and read back on another phone or
  after a reinstall. The app does this itself rather than leaving it to Android's
  backup, for the reason under "Staying alive in the background".
- **Content: news, prices, polls and pollen**, set once for the app and drawn by
  every design on every panel. That is what makes a design worth passing around -
  it asks for "the first headline" rather than for one particular newspaper.
  - **News** from any RSS or Atom feed, with twenty to pick from: tagesschau,
    Spiegel, ZEIT, FAZ, Süddeutsche, n-tv, Deutschlandfunk, heise, Golem, the
    Postillon, BBC World and Technology, the Guardian, the New York Times, Al
    Jazeera, Euronews, Hacker News, Ars Technica, The Verge, NASA. A display may
    still be given a feed of its own in its own settings - a different paper in
    the kitchen from the one in the hall.
  - **Prices** for up to ten shares, indices, currencies, metals or coins at a
    time, each with what it stands at, what it did today and a month of daily
    closes a design can draw as a line. Six ready-made lists, or write your own:
    `BTC-EUR | Bitcoin, ^GDAXI | DAX, AAPL | Apple, GC=F | Gold`.
  - **Polls**: the newest Sonntagsfrage for the Bundestag, any of the sixteen
    state parliaments or the European Parliament, from
    [dawum.de](https://dawum.de), which collects every published German poll and
    gives them away under the Open Database License. The design that draws them
    credits the publisher on the panel, which is where that credit belongs.
  - **Pollen, by what you actually react to.** Tick alder, birch, grass,
    mugwort, ragweed or olive and the allergy calendar shows those and no
    others: a row each, the next four days across, every cell a bar as tall as
    that day's worst hour. It is an element like any other, so it drops into any
    design - beside a clock, under the weather, in a corner. Figures come from
    the European forecast through Open-Meteo, for wherever that display takes
    its weather, and a place the forecast does not cover reads as a gap rather
    than as clean air. The air quality index and the dust counts come with it.
  - Each of the four has a button that fetches it once and says what came back,
    because a feed that has moved and a symbol with a letter missing both look
    exactly like a working setting until a panel on a wall comes out half empty.
- **Home Assistant**: pick entities out of your instance, grouped by area, and
  put them on a panel.
- **Held sideways it is laid out sideways.** A screen turned on its side is twice
  as wide and half as tall, which is not the shape anything here was drawn for:
  the list of displays stands in two columns, the editor puts the panel beside
  its elements instead of above them, the four numbers of a box share two lines
  rather than four, and every preview of a panel is given the panel's own shape
  and a ceiling of half the height, so a picture of a tag no longer fills the
  screen on its own. Pages that are mostly words are held to a column and
  centred, because a line of text pulled across the full width is read by
  travelling.
- **English and German**, everywhere.

## Staying alive in the background

This is where apps like this usually fail. A display is asleep almost all the
time and is updated from an alarm - and an alarm only goes off if Android lets
the app run. There is a whole screen about it, and it tells you exactly which
setting is in the way.

<p align="center">
  <img src="docs/screenshots/background.png" width="31%" alt="Background and permissions">
</p>

1. **Exact alarms** (`setExactAndAllowWhileIdle`, `USE_EXACT_ALARM`). An inexact
   alarm gets a window of ten minutes to an hour, which is a panel showing the
   weather from earlier.
2. **A foreground service** of type `connectedDevice` with its notification at
   `IMPORTANCE_MIN`. It does almost nothing; it tells Android the app has a
   reason to exist. It is also the shortest report the app gives: how many
   panels are current, how many have gone quiet and which, when the next update
   is due, how long ago the last picture got through, and whether a cell is
   nearly empty.
3. **Battery optimisation**, read out and fixed with one tap - including
   Samsung's own "sleeping apps" list, which Android does not know about and no
   app can read.
4. **Background listening.** A batched scan registered with the Bluetooth
   controller. The phone learns a display is in range without ever running a scan
   itself, and an overdue picture goes out at that moment.
5. **A watchdog** every thirty minutes that puts the service and the alarms back
   if a vendor tool has cleared them.
6. **A wake lock** for the length of a transfer. A tag hangs up by itself; a
   phone that falls asleep halfway through loses the picture.
7. **No Android backup.** Android's backup does not read an app's files from the
   outside: it binds the app itself as the agent that hands them over, and then
   kills the process it bound - whether or not the app is in use. Here that took
   the open screens, the foreground service and a transfer in progress with it,
   and looked exactly like a crash. The app opts out, and carries its own backup
   instead: every display, every setting and every design in one file, written
   and read back from the settings screen. The designs never travelled in the
   Android one anyway.
8. **Its own crash reports.** If the app does stop unexpectedly, the trace is
   kept in a file it owns - with the version, the phone and the thread it
   happened on - and the background screen says so, with one button to read it
   and one to send it on. A crash on an alarm at four in the morning is a crash
   nobody sees, and Android's own copy of it needs a cable to read and is gone
   in a few days.
9. **A report that says how the app was stopped.** A crash handler only sees the
   app throwing. The more common ways an Android app disappears - the system
   killing it, a hang, a native crash in the Bluetooth stack, the low memory
   killer - leave no exception anywhere, which is exactly what "it crashes
   sometimes" looks like. The app asks Android for the record of its own past
   processes and puts it in one report, together with what it was doing at the
   time: it keeps its own log on its own disk, because an app may not read the
   system log, not even its own lines. The report is saved as a file or sent on
   as an attachment, so a phone with no cable attached can still say what
   happened. Settings -> Crashes & diagnostics.

## The cards

Every layout is drawn by the app at the panel's exact geometry and quantised to
its palette, and every preview is shown unsmoothed, one panel pixel to a block.
What you see is what the panel gets, down to the ragged edge of a letter that is
too small for it - a preview that looks better than the display can manage is no
help in deciding anything.

<p align="center">
  <img src="docs/screenshots/cards.png" width="92%" alt="Card layouts at 296x128">
</p>

The test suite draws all of them at every panel geometry the catalogue knows -
over eight thousand cards - and fails on ink outside the card, on text drawn on
top of text, and on an appointment listed twice.

## Access point

<p align="center">
  <img src="docs/screenshots/access-point.png" width="31%" alt="Displays from an access point">
  <img src="docs/screenshots/home-assistant.png" width="31%" alt="Picking Home Assistant entities">
</p>

Put the access point's address in the app settings and its tags appear under
*From the access point*. A display added that way carries `ap:` in front of its
address and is reached over WiFi for good: the phone never opens a Bluetooth link
to it.

Two habits of the access point decide how this works, and both are worth knowing
if you are reading the code: it takes **JPEG only**, and in a multipart body every
ordinary field has to come **before** the file, because that is where it reads
them. What it is handed is the panel size as the access point itself publishes it
- 296 by 128, not 128 by 296 - because the access point applies the buffer
rotation on its own side. Hand it the buffer instead and the picture arrives
sideways and cropped.

An upload the access point accepted means **handed over, not displayed**: it
converts in the background and the tag gets it at its next check-in. The app says
so rather than claiming more.

## How a picture gets to a panel

Worth writing down, because the protocol is small and the details are where the
time goes.

The tag advertises; the phone connects and the tag answers over GATT. One
operation may be outstanding at a time, so everything goes through a single
serialised queue. The card is drawn at the panel's buffer geometry, quantised to
its palette, packed into one bit plane per colour and deflated. The phone
announces the payload - its CRC32, its length, its type - and the tag asks for it
in four kilobyte blocks, which go over in 235 byte chunks. The tag acknowledges
each block and the next one starts.

A firmware image is the same path with a different data type, which is why an
update is a transfer like any other, only longer.

## Credits

The protocol, the firmware and the card layouts are by
[atc1441](https://github.com/atc1441). The access point this app can talk to is
[OpenEPaperLink](https://github.com/jjwbruijn/OpenEPaperLink) by Jelmer Bruijn and
contributors.

Two fonts are bundled unmodified and are licensed under the SIL Open Font
License 1.1 - [Signika](https://github.com/googlefonts/Signika) and
[Weather Icons](https://github.com/erikflowers/weather-icons). Their licence text
travels with them in `app/src/main/assets/oepl/FONTS_LICENSE.txt` and is shown in
full on the app's About screen.
