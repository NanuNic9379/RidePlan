# Privacy

## In short

RidePlan **collects no data**. It has no accounts, ads, usage statistics or automatic
crash reporting. Rides, stops and settings stay on the phone.

**Local crash file.** If the app crashes, it keeps the last stack trace in one private file on the
phone (app version, Android version, phone model; links, ride payloads, coordinates and long
encoded data are removed). It is never sent automatically: next time you open the app you can share
it through Android's share sheet (for example by mail) or dismiss it, which deletes it. You can also
share it later from Info, or turn the file off there (turning it off deletes it).

The app uses the internet only for the things below, and in those cases the server contacted sees,
as with any web page, the phone's IP address and the time of the request.

| When | Who is contacted | What it receives |
|---|---|---|
| You show the map | OpenFreeMap (`tiles.openfreemap.org`) | The map area to draw; a current location is read only after you request map centering/planning |
| You import a Google Maps link | Google (`maps.app.goo.gl`, `google.com`) | The link you pasted or shared |
| You navigate: the map ahead of you is fetched for use without signal | OpenFreeMap (`tiles.openfreemap.org`) | The map tiles along the ride |
| Place search (while planning, or for a saved place or private zone) downloads the world place index | GitHub (`raw.githubusercontent.com`, the `places-data` branch: `world.json` and `places-world.tsv.gz`) | Nothing typed: two plain GETs of public files, the search itself runs on the phone |
| Online place search (on by default; Settings > "Online place search" turns it off): while planning or adding a saved place, the phone finds nothing, the text has a number (an address) or you tap Search; while adding a private zone, only when you tap Search; another app opens an address | Your phone's place search service (on most Android phones, Google) | The text you searched (or the address). The phone's own place lists are searched first. While planning or adding a saved place the text is sent only after a pause in typing and from 3 characters, or when you tap Search. For a private zone nothing you type is sent until you tap the search button or the keyboard's search key |
| You download the road data of an area (roads, fuel stations, road notes) | GitHub (Releases of this repository; the list of areas from `raw.githubusercontent.com`, the `routing-index-data` branch, `areas.json`) | The file name of the area; the list of areas is the same public file for everyone |
| Fuel prices and toll rates update (on by default, at most once a day, only on Wi-Fi when "road data only on Wi-Fi" is on; Settings > "Update fuel prices and toll rates" turns it off) | GitHub (`raw.githubusercontent.com`, the `prices-data` branch of this repository, `prices.json`; for the cheapest fuel stops also `stations/it/index.json`, `stations/fr/index.json`, `stations/es/index.json` and `stations/pt/index.json` and the price tiles `stations/<country>/<lat>_<lon>.json`; Italy, France, Spain and Portugal) | Nothing: a plain download of the same public files for everyone, with no identifier, location or ride. The app chooses on the phone which 1-degree tiles a route crosses; the server only sees the name of a tile, like any file request |
| You open "Add a bike" (Settings > Rides and bike > "Update bike models" turns it off): the list of bike models with the limits of their manuals, at most once a week, only on Wi-Fi when "road data only on Wi-Fi" is on | GitHub (`raw.githubusercontent.com`, the `main` branch of this repository, `bike-models.json`) | Nothing: the same public file for everyone, with no identifier. The make, the model and the bike you add stay on the phone |
| You navigate a ride (Settings > Maps and data > "Download elevation data" turns it off): in the background, without a prompt, the 1 degree terrain tiles the ride crosses are fetched once and kept on the phone, to show elevation gain and highest point, at most once an hour per tile and only on Wi-Fi when "road data only on Wi-Fi" is on | Amazon S3 (`s3.amazonaws.com`, the public Terrain Tiles dataset) | The name of a tile such as `N46E010` (a square of about 110 km) and the app version in the User-Agent: no route, no position, no identifier. The host sees your IP address like any web server |
| You open a ride that has a day: the forecast loads by itself on the ride sheet, with a Retry button if it fails (Settings > "Weather along the ride" turns it off) | Open-Meteo (`api.open-meteo.com`) | The ride's stops rounded to a grid (start and finish to 0.1 degrees, about 11 km; stops in between to 0.05 degrees, about 5 km; a stop inside a private zone is not sent, so the start area is not revealed), the days the ride covers and the list of weather values asked: no ride name, no route, no identifier. Open-Meteo keeps web server logs, which may include these coordinates, for up to 90 days Since the weather along the route, up to 24 more points evenly along the road between the stops are asked in the same request, rounded to the same 0.05-degree grid and left out inside a private zone; the hourly forecast of each is kept on the phone with the ride, without coordinates. The cold warnings (#231) are worked out from this same forecast, and the cold hint in navigation reads the forecast kept on the phone, so they send nothing more; sunset is computed on the phone |
| You tap Download for an offline voice model in the voice settings (voice commands are off by default) | Vosk models server (`alphacephei.com`, `/vosk/models/`) | The file name of the model of your language: a plain download of a public file, with no identifier, location or audio. The app checks its size and SHA-256 |
| You add a circuit in Track mode (off by default) | Overpass API (`overpass-api.de`, OpenStreetMap data) | Once per circuit, the place where you set its start/finish line rounded to 0.001 degrees (about 100 m), to check that OpenStreetMap has a race track there: no name, no ride, no identifier. Sessions and lap times stay on the phone and are never sent |
| You open the sheet of a viewpoint or photo spot (the sheet's "Load details and photo online" switch turns it off) | Overpass API (`overpass-api.de`, or its mirror `maps.mail.ru` when the main server is busy, then the OpenStreetMap API `api.openstreetmap.org` as a last resort); for the photo, Wikidata (`www.wikidata.org`) and Wikimedia Commons (`commons.wikimedia.org`, `upload.wikimedia.org`) | The position of the spot (not yours), rounded to about a metre, then the name of the Wikidata item or Commons file it links to. Nothing is fetched until you open the sheet |
| Update check (GitHub version only; foreground checks are automatic when enabled, background checks are optional and run about every 12 hours) | GitHub: on the Stable channel `github.com` (the `rideplan-update.json` file of the latest Release); on the Beta channel also `api.github.com` (the app's tags and Releases) | No data beyond the request; GitHub sees the phone's IP address, the request time and the client name "RidePlan-Android" |
| You tap Update, in the app or on its notification (GitHub version only) | GitHub (`github.com` Release downloads and the file host GitHub redirects to) | The name of the APK file |
| You tap Publish on Nostr (off by default) | The Nostr relays in your list (by default `relay.damus.io`, `nos.lol`, `relay.primal.net`, `offchain.pub`) | The ride as shared (private zones and first and last km removed), its name, your summary, your Nostr public key: **public** |
| You follow a ride on Nostr and open or check it | Your relays and the relays named in its address | The address of the ride (author key and ride id) |
| A photo spot of yours has a link to a picture and you open or check it ("Show photos from links" is on by default, in the Photo spots settings) | The website in your link (for an Instagram post: `instagram.com` and the picture host it points to) | A plain request for that picture. Pictures of spots that came from someone else are never loaded by themselves |
| You publish your Nostr profile (only when you tap to publish it) | The Nostr relays in your list | The nickname and the other fields you filled in, the links you switched on and your Nostr public key: **public** |
| You rate or comment on a shared ride, or hide a comment on your own ride | The Nostr relays in your list | The stars and tags or the text, the ride it is about and your Nostr public key: **public** |
| Nostr is on and you open rides of other people ("Show authors", ratings and comments are on by default once Nostr is on) | Your relays | Requests for the author's public profile, and for the ratings and comments of that ride |
| You publish your relay list (only when you tap to) | The Nostr relays in your list | The list of your relays and your Nostr public key: **public** |
| You delete something you published | The Nostr relays it reached | A deletion request (NIP-09) signed with your key |
| You publish a photo spot on Nostr | The Nostr relays in your list | Its exact coordinates, only the name, description and photo link you selected, and your Nostr public key: **public** |
| You import a photo spot from Nostr | Your relays and the relays named in its address | The spot address (author key and spot id). The picture link of an imported spot is never loaded by itself; only "Open the original link" opens it |
| You send a report from the ⋮ menu of something shared | The Nostr relays in your list | A NIP-56 report (kind 1984) naming the item, its author, the reason and your Nostr public key: **public** |
| Hiding what people you follow reported (on by default; Settings, Groups and sharing, Publish on Nostr, Moderation) | The Nostr relays in your list | Your own contact list and the reports of the people in it are read; nothing of yours is sent. Muting, and hiding one item, happen only on the phone and are never published |
| You open or navigate a ride that has a ride group and relays configured | The Nostr relays in your list | A subscription to the group's rotating topic tag, to receive your friends' positions: no position of yours |
| You turn on "Share my position with the group" during navigation (off by default) | The Nostr relays in your list | Your position about every 15-60 s, **end-to-end encrypted** with the group key: relays see only an unreadable message, its time and size, a throwaway key and the topic tag |

### RidePlan web pages in a browser

A ride link, a group invite and a follow link open a page of this project on GitHub Pages
(`nanunic9379.github.io/RidePlan/r/`, `/group/`, `/follow/`). GitHub sees the visitor's IP address, as
for any web page. The ride, the invite and the keys are after the `#` in the address, which the browser
does not send to any server. The follow page also draws a map, so the viewer's browser asks
OpenFreeMap for map tiles and connects to the Nostr relays in the link. The ride page has a button that
opens the stops in Google Maps: nothing goes to Google unless you tap it.

Some rows in the app open a website in your browser (the project's pages, official registers for your
bike, help about battery settings). Nothing is sent until you tap, and that site then sees your browser
as usual.

The route is computed **on the phone**: stops are not sent to any server. The same holds during
navigation: your position is used only on the phone, unless you turn on position sharing with
your ride group (see **Sharing your position with the group** below).

## Permissions

- `INTERNET`, for the uses in the table above.
- `ACCESS_FINE_LOCATION` / `ACCESS_COARSE_LOCATION`, for a one-shot current position when you ask to
  center the map or plan from where you are, and for continuous updates during navigation or when you
  explicitly enable **Automatic ride detection** or **Crash detection outside navigation**. Both use a
  foreground service with a visible notification. These two settings stay on, also after a reboot,
  until you turn them off; while the phone lies still they ask for a position about once a minute,
  and both pause while navigation records. Positions are used on the phone and leave it only when you
  export an outing yourself, a crash alert texts it to your contacts, or you share it with your ride
  group during navigation (encrypted, see below).
- `ACCESS_BACKGROUND_LOCATION` ("Allow all the time"), optional and never asked at install: only from
  the notice next to those two switches. It only lets the detection start again by itself after a
  reboot or an app update (Android 14+ requires it for that); without it a notification asks you to
  tap once. It reads no position beyond what the visible detection service already reads.
- `RECEIVE_BOOT_COMPLETED`: brings that detection back after a reboot, only when you left it on.
- `FOREGROUND_SERVICE` and `FOREGROUND_SERVICE_LOCATION`: for navigation and the opt-in ride and crash
  detection.
- `ACCESS_NETWORK_STATE`: to know whether the phone is on Wi-Fi, for the Wi-Fi-only downloads.
- `BLUETOOTH_SCAN` (declared as never used for location) and `BLUETOOTH_ADVERTISE` (`BLUETOOTH` and
  `BLUETOOTH_ADMIN` up to Android 11): only for **Riders nearby over Bluetooth**, off by default.
- GitHub version only: `REQUEST_INSTALL_PACKAGES` and `FOREGROUND_SERVICE_DATA_SYNC`, to download and
  install an update. Android always asks you before installing.
- **Notification access**, optional: only if you turn on the now-playing bubble. RidePlan uses it to read
  and control the music player during navigation; the title of a track is never saved.
- On Android 13+, `POST_NOTIFICATIONS`: used for optional background update alerts and visible
  notifications for navigation and automatic ride detection. Automatic detection asks for it before
  starting. Background update checks are scheduled only after you enable them and grant notifications.
  They use the network only, never location.
- `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`: lets you ask Android to exempt RidePlan from battery
  restrictions that can stop turn-by-turn navigation with the screen off. RidePlan explains this
  the first time you navigate; opening the Android prompt is optional, and navigation works if you skip it.
- Only if you turn on the **crash alert** (off by default): `CALL_PHONE`, `SEND_SMS` and
  `READ_PHONE_STATE`, asked when you switch it on. After a crash and a countdown you can stop,
  RidePlan texts your emergency contacts your position (a Google Maps link and the plain coordinates) and calls them one at a
  time, from this phone, with no server in between; `READ_PHONE_STATE` only tells it when a call has
  ended, to move on to the next contact. `USE_FULL_SCREEN_INTENT`, `VIBRATE` and `WAKE_LOCK` let the
  alarm sound and show over the lock screen and keep crash detection running with the screen off
  during navigation. Contacts you pick are stored only on the phone.
- `TURN_SCREEN_ON`: with the **battery saver** on during navigation, the screen sleeps on long
  stretches and this lets RidePlan light it again about 1 km before the next turn. Nothing else.

- Only if you turn on **voice commands** (off by default): `RECORD_AUDIO`, asked the first time you tap
  the microphone button on the navigation screen. The microphone is open only after that tap, or after a
  press of your headset or intercom media button while navigating (you can turn that off or choose a
  single or double press; the button is held only during navigation), or once right after the app asks
  "End navigation?" by voice, for one short command ("repeat", "next stop", "how far", "nearest fuel",
  "skip the stop", "mute", "end navigation", and on a ride with a group "share my position" or "stop
  sharing", which do exactly what the switch on the screen does), and closes at once. With a Bluetooth
  intercom or headset connected, its microphone is used for that one command (the phone asks Android
  to route the voice link to the headset, then gives it back) and the music pauses meanwhile. Speech is recognized **on the phone**: by
  Android's on-device recognizer (Android 12 or later with the offline speech pack of your language),
  or by an offline voice model that you download yourself from the voice settings (see the table), for
  phones without their own recognizer. RidePlan never uses an online recognizer. Nothing is recorded or
  stored, and no audio is sent to us or to anyone chosen by the app.

No permission is needed for the motion sensors (gyroscope and accelerometer). RidePlan reads them
only during navigation or explicitly enabled automatic recording, and only if **Curves and lean** or
the **crash alert** is on (both off by default).

Voice instructions are spoken by the phone's text-to-speech engine. The app does not read your contacts
(the crash alert sees only the one you pick in the system picker) or photos. You open files (GPX, KML) yourself from the system picker and the app sees only those.

## Your recorded outings

While you navigate, or while **Automatic ride detection** is enabled, RidePlan records GPS positions
on the phone. For automatic detection, a ride is confirmed after sustained movement and is finalized
after ten minutes without movement or when you stop the service from its notification. The feature
is available in **You** and can be launched from an optional pinned home-screen shortcut. It pauses
while navigation is active. When a ride is finalized, RidePlan saves on the phone:

- the road you really rode: positions with the time from the start of the outing, speed and
  altitude, simplified to at most 2500 points, plus the clock time of the start;
- figures of the outing: distance, riding time, top speed, climb, stops;
- only if **Curves and lean** is on: the estimated lean along the road, the time spent at each lean,
  and for each curve its position (the point of greatest lean), lean, speeds and GPS decelerations,
  with a few seconds of lean and speed around it;
- how well the outing was recorded, so you can tell how far the figures can be trusted: the typical GPS
  accuracy, how many positions were left out and how long the signal was missing, and, with
  **Curves and lean**, how much of the outing the sensors covered and whether the phone stayed steady
  on its mount. A few dozen bytes, about the recording and never about your riding.

With every outing (also one marked as done without navigating) the app keeps the bike you rode,
linked to the bike in your garage so a renamed bike keeps its outings, your short note, and the
**road surface** if you pick one (Dry, Damp, Wet or Mixed; **Not specified** unless you choose, and
never guessed). You can change the surface later on the outing page. The surface is printed in the
ride report PDF when you set one.

If you end navigation without **Mark as done**, nothing of that navigation outing is saved. Automatic
detection saves a confirmed ride when it ends as described above. Crash detection by itself reads the
same sensors but stores no outing.

### The temporary recording file

If **Curves and lean** or **Keep raw data of the last ride** is on, RidePlan also writes every GPS
position and every motion-sensor reading (gyroscope and accelerometer, about 20 per second) to a
temporary file in the app's private storage, so a long ride does not depend on memory alone. During
automatic detection this file is written only while a possible ride is being checked or recorded.
Like everything in the app's
storage, it is excluded from Android backups and device transfers, and it is not part of the backup file
you make. It is deleted when navigation ends: at **Mark as done**, or when you leave navigation without
it. The temporary file is deleted after analysis. If the app is killed during a ride, the file left
behind is deleted the next time RidePlan starts.

**Keep raw data of the last ride** (Settings, Rides and bike, Advanced, under **Curves and lean**; off by default) keeps that file
after **Mark as done**, for checking the lean estimate or attaching to a bug report. There is only one
kept file, replaced by the next ride you mark as done. It stays in the app's private storage, outside
every backup, and leaves the phone only if you tap **Share raw data of the last ride** and choose where
to send it. **Delete raw data**, turning the setting off, or **Delete all data** removes it. The raw
readings are never used for anything else and never sent by the app on its own.

**Ride report (PDF).** With curves and lean on, at the end of a ride the app can make a PDF with the
summary, the track and the numbered curves (Settings, Rides and bike, **Ride report**: Ask, Always or Never). The PDF is made on the phone. It is a temporary private file until you save it with the system
file picker or share it with the app you choose; the temporary copy is deleted the next time RidePlan
starts. With **Always** you pick a folder once and the reports are saved there; they are
your files, and RidePlan never sends them anywhere. In that folder it can also save the ride's GPX
(your private zones are cut out; the first and last km stay) and a ZIP with the PDF and the GPX, each
with its own switch. These are plain files in your folder: RidePlan does not upload them, but an app
that syncs the folder (Syncthing, FolderSync, a cloud app) can.
Curves and lean are kept in the app, for comparing rides, only if you tick **Also keep the summary in
the app** (off by default); otherwise only the road ridden and its distance and times stay.

This data is stored only in the profile file on the phone, and in the backup file if you make one.
It is never sent anywhere: it is not part of a shared ride, a QR code, a link or Nostr. It leaves the
phone only if you export it yourself: **Export GPX** (the road without times, with your private zones
and the first and last km removed), **Export curves (CSV)** (figures per curve, with no positions) or
**Points CSV (no positions)** (one line per recorded point: seconds from the start, speed, lean and
distance so far, with no latitude, longitude or clock time).

To delete it: on the outing page, **Delete road** removes the recorded road and its lean data;
undoing **Mark as done** or deleting the ride removes its outings too; **Delete all data** in Settings
removes everything, the kept raw data included. Turning off **Curves and lean** stops the recording of
lean and of the temporary file from the next outing.

## Home screen widgets

The RidePlan widget exists only if you add it from the launcher. It shows a small summary that the
app saves on the phone only after you turn on **Home screen widgets** in Settings: kilometre totals,
the day and distance of your last ride, the day and length of the next planned ride, and the
estimated odometer and next service of your default bike, its name as you typed it in the Garage, its
safe range, the litres and estimated cost of the next ride and the km since you last tapped Refueled. It never contains a position, a place name,
a route or a map; a planned ride's name is left out when it could point to a place or to a private
zone. The widget never uses location, GPS or the network. **Hide data on home screen widgets** shows
dots and a lock instead of the values and the bike name. The summary is excluded from backups, and turning the setting off deletes it.

The **Places** widget and the "Go to" tiles of a Custom widget show your saved places (their names and
pins, never coordinates) while a widget is placed, as long as **Go to on the map and Rides page** is on.
The names are kept in the same private widget file, outside backups, and removed when no widget is placed
or the switch is off. Each widget has **Hide place names**, which shows a pin and a number instead. A tile
starts a trip from your position when you tap it; the tap carries only the place id, and a 4-second Cancel
strip lets you undo it. **Launcher shortcuts** (Settings, off by default) puts the first four place names
in the launcher's shortcut menu, and some launchers index shortcut names in their search, which is why it
is off until you turn it on. Shortcut and widget intents hold the place id only, never the name or position.

**Fuel left.** The Fuel preset and the "Fuel left" and "Range left" slots show litres and km worked out on the phone
from your last fill-up and the km since (the odometer counted from your rides), at your bike's consumption. The
fill-up (odometer, time, litres) is saved on the bike, in the profile and its backup, never sent anywhere; the widget
file holds only the resulting numbers and the time of the fill-up. The optional **Filled up** and **Undo** buttons
change your bike's profile on the phone and open nothing. In reserve the **Station** button opens the app, which reads
your position once, when the button is tapped, and looks for the cheapest nearby station in the station lists and
prices already on the phone; the widget and its intent hold no position and nothing is kept. The trip then goes
through the 4-second Cancel strip. The reserve notice (off by default) contains no figures and no place. With
**Hide data on home screen widgets** on, the figures and the fill bar are blanked; the word "Reserve" and the buttons stay.

## Sharing

When you share a ride (GPX file, or QR and link) you decide who to send it to. Start and finish
are often your home or garage, so before anything leaves the phone the app can blur them:

- **Private zones.** In the profile you can mark places such as home or the garage as private
  zones (500 m, 750 m or 1 km). They are applied, on by default, to: the GPX file, the QR and
  link, publishing on Nostr, your live position, the day-by-day GPX files, the GPX files of "Export
  all rides" (a share, not the backup: the backup file is separate and keeps everything), the GPX
  and the PDF of the ride report (track, planned road, curve markers and curve coordinates; a curve
  that touches a zone is left out and the start or finish marker is not drawn when it was cut), the
  road reports file (reports inside a zone are left out and their times are rounded to the day)
  and the weather request (a stop inside a private zone is not asked about). Track points inside a zone are dropped, a start or finish
  inside a zone is moved to the first point of the ride outside every zone and loses its name, and
  other stops inside a zone are removed. A ride calculated on the phone is then shared as the cut
  track, so whoever opens it does not recalculate the road from your door.
- **The circle does not point at your door.** When you create a zone, its center is moved by a
  random distance (up to half the radius) in a random direction, and only that moved center is
  stored. Your exact place is not saved anywhere, and fitting a circle on many shared rides finds
  the moved center, not your house.
- **First and last km.** You can also remove the first and last km of the ride, counted from the
  edge of the private zones.
- **Preview.** The share dialog shows what goes out: length, number of stops, how far start and
  finish moved and how many stops were hidden. If the whole ride is inside your zones, nothing
  can be shared.
- **No times.** The GPX file contains no timestamps, so it does not tell when you left home.

Private zones are stored only in the profile file on the phone (and in the backup file, if you
make one); they are never shared.

**Who made the ride, who sent it (Created by, Received from).** A ride you create or send carries your
profile nickname and, only if Nostr is switched on and has a key, your Nostr public key, in the QR and
link and in the GPX file (a `rideplan:origin` entry). They are unsigned: anyone can write any name there, so
RidePlan shows them as not verified. They are never published on Nostr and nothing else about you goes with
a ride. Settings, Privacy and backup, "Share my nickname with rides I create or send" (on by default) turns
this off: the ride then goes out as unknown, on rides you forward too. The share sheet says what goes before
anything leaves. The ride you receive keeps the names it came with, in the ride's file on your phone.

**Ride together (ride groups).** When you turn on "Ride together" while sharing a ride as QR and
link, the app makes a random group key (32 bytes) and adds it to the link. Like the rest of the
ride, the key travels only inside the link, after the `#` sign: the browser does not send it to
any server, and it is never published on Nostr or put in a GPX file. Whoever opens the link is
asked whether to join, with a name of their choice (your profile name to start with). The key and
that name are kept only on the phone, in the same file as the Nostr settings, and are not in the
backup. Leaving the group, or deleting the ride, deletes the key. Joining a group sends nothing
by itself.

**Renewing the group link (off by default).** If you organise a group, Settings, Groups and sharing, Advanced
has "Renew the group link". With it on, the group's card on the ride page has a "Group link" section
with a "Make new link" button. After you confirm, the app makes a new random group key on the phone and
forgets the old one, and shows the new QR and link at once. The old link, its QR and every follow link
made from it stop reaching the group. Riders must be given the new link by you: it is never sent over
the network. Before the old key is dropped, the app publishes, best effort, one small message on the
old link through your relays (and the proxy if you set one, like all live sharing): it is encrypted
like a position and says only that the link was renewed. A rider who still has the old link and is
listening then sees "ask the organiser for the new one"; one who is not listening at that moment never
hears it, and after a while sees "Nobody has been seen for a while". Relays do not store it. Nothing
renews by itself: the optional "Ask me after each ride" (off by default) only asks you, after a ride
you organised, whether to make a new link.

### Sharing your position with the group

During navigation of a ride that has a ride group, the navigation screen offers **Share my
position with the group**. It is **off** every time navigation starts: you turn it on for that
ride, and only then does your position leave the phone.

The one exception is **"Go there"** on a group member's card on the map. With the switch
**"Go there" shares with the group** on (Settings, Groups and sharing, on by default), tapping it starts
navigation towards that member and starts sharing your position with **that member's group only**,
as described below, so they see you are on the way. The card says so before you tap. With the switch off, "Go there" is a plain route and shares nothing.

- **What is sent.** About every 15-60 s (more often when riding fast or turning, once a minute when
  slow or stopped): your position rounded to about 11 m, a speed band of 10 km/h, the direction in
  16 sectors, whether you are standing still, the name you chose for the group, a counter and the
  time. No history, no ride name, no route.
- **Encrypted end to end.** The message is encrypted on the phone with NIP-44 v2, using a key derived
  from the group key. Only phones holding the group key (from the ride's link) can read it.
- **Where it goes.** To the Nostr relays in your list, as *ephemeral* events that relays forward to
  the group and do not store. RidePlan runs no server.
- **What relays can see.** Your IP address, when each message is sent and its size, a topic tag
  that changes every 10 minutes, and a signing key made for this sharing session and then thrown
  away (never your Nostr identity). That key stays the same for the whole session, so a relay can
  tell that the messages of one share come from the same sender, for as long as the share lasts
  (together with your IP address, unless you use the proxy below). They cannot read the position,
  the name or the speed. Nothing is sent when the app cannot read your private zones.
- **Riders nearby over Bluetooth (off by default, Android).** In the group menu during navigation you
  can turn on "Riders nearby over Bluetooth", so bikes within Bluetooth range still see each other
  without mobile data. While sharing is on, the phone broadcasts the same position, encrypted with
  the same group key, as a Bluetooth advertisement; it listens for the group's advertisements. Over
  the air there is only the ciphertext and an id that changes every 10 minutes (the same topic as on
  the relays); the phone uses a random Bluetooth address that changes with it. No device name, no
  connection, nothing logged. Android 12+ asks for "nearby devices" when you turn it on, and the app
  never uses Bluetooth to find your location.
- **Your picture (off by default).** In your profile you can choose a picture from the gallery (the
  system photo picker: the app gets that one photo only, no storage permission). The app crops it to
  a square, shrinks it to 96x96 pixels and encodes it again, so nothing of the original file is kept
  (no EXIF, no location, no camera details); the thumbnail is stored in your profile, and so in your
  backup. Only with **Show my picture to my group** on, and only while you share your position, it is
  sent to the group as a separate message encrypted with the group key like the positions: once when
  sharing starts, when it changes, when a new rider shows up (at most once a minute) and every 10
  minutes for riders who only watch, never with every position and never over Bluetooth. Relays see one more unreadable message of a few
  kilobytes. Turning the switch off or removing the picture sends a removal. The pictures of the
  others are kept only in memory and forgotten when you close the ride. Like the positions, someone
  holding a follow link could decrypt it. Without a picture, friends see your initials.
- **"I'm coming to you".** When you navigate to a group member with "Go to this rider" and **Let the rider know I'm coming** is on (the default), that rider gets a notification with your name and, if known, the time and distance left. It is a separate small message, encrypted for that rider only (NIP-44, from the throwaway key you sign positions with to theirs): the other members hold the group key but cannot read it, so they never learn who is riding to whom, and its outer part names nobody. It carries your throwaway key, the target's key, the time and distance left and a counter, only over the relays (never Bluetooth), about every 15 s while you ride to them, and once more when you arrive or cancel, or turn the switch off. It is not sent inside a private zone. Relays see one more small unreadable message from the same throwaway key. Phones on older versions ignore it, and a follow link cannot make one.
- **Private zones.** No position is sent while you are inside one of your private zones: the screen
  says so, and sending resumes when you leave the zone.
- **It stops by itself** at the finish and when navigation ends (Exit, Stop in the notification, the app
  swiped away), unless "Keep sharing after navigation" is on (the default): then sharing with the
  group goes on only as a timed group sharing, for the time you chose (1 hour if you did not choose;
  never more than the maximum), with its notification, the chip on top and **Stop sharing** visible,
  and ends by itself at the time shown. Without it, sharing lasts 8 hours at most. **Stop sharing**
  is always on the navigation screen and in the navigation notification while sharing is on.
- **Screen off.** Sharing runs inside the navigation's foreground service, with its visible
  notification, so it goes on with the screen off. It needs no extra permission: there is no
  background location outside navigation.
- **Receiving.** While a ride with a group is open or being navigated, the app listens to the group's
  topic on your relays to show your friends on the map. This sends none of your positions; relays see
  your IP address and the topic tag. Friends' positions are kept only in memory and forgotten when
  you close the ride.
- **Follow links for people at home (off by default).** In the group menu during navigation you can
  turn on "Follow links for people at home" and share a link to a web page (`nanunic9379.github.io/RidePlan/follow/`)
  where someone at home sees the group's positions. The link carries a read key derived from the
  group key (never the group key itself), the relays, the ride name and the route with your private
  zones cut out, all after the `#`, which browsers do not send to any server. The page only listens
  and decrypts in the browser; it has no trackers. Anyone holding the link can follow the group's
  positions while riders share them, until you make a new group link. A follow link is read-only: it
  holds the keys to find and read positions, never the one members use to sign them, so a holder
  can watch but cannot send positions to the group or announce a renewal. (Phones on an older
  version do not sign their positions; for one release members still accept unsigned positions, so
  until that is switched off a holder could still forge one. Send it only to people you trust.)

**Nostr (off by default).** In Settings, Groups and sharing, Publish on Nostr you can turn on public sharing. What you
publish is **public**, copied to several servers (relays) run by others, and cannot be really
deleted; the app says so before publishing. Your Nostr key stays in a separate signer app (such as
Amber): RidePlan never sees it and only stores your public key. Relays see your IP address, the time
and what you publish or ask for. RidePlan runs no relay. Your Nostr settings (relays, followed rides)
are stored in a separate file on the phone, not in the backup, and "Delete all data" removes them.
Photo spots are published separately from rides. Their exact coordinates are always public; you
choose whether to include the spot name, description and HTTPS photo link. RidePlan never uploads
or hosts the linked photos. Sharing an `naddr` lets another rider import the spot into their own map.

**Checking followed rides, and a proxy for relays.** When you check your followed rides, RidePlan
opens one connection to each relay and sends one request that names all of them (not one request per
ride), so a relay learns your rides together and not when you opened each one. The optional daily
check (Settings, Groups and sharing, Publish on Nostr; off by default) does the same once a day, only on Wi-Fi, at a random
time and never while you navigate; it asks for the notification permission, changes nothing on its own,
and posts a notification when a followed ride has a new version. It uses WorkManager, which may add
the `RECEIVE_BOOT_COMPLETED` permission to the app so it can keep its schedule after a reboot. Under
Advanced you can send relay traffic through a SOCKS proxy such as Orbot (Tor): enter its address and
port (Orbot listens on `127.0.0.1`, port `9050`). The relay name is resolved by the proxy, so relays no
longer see your IP address and your phone's DNS does not see the relay. It covers relay traffic only:
maps, road data, weather and updates still go directly. Sharing your position with the group goes
through the same proxy, read each time a connection opens. If the proxy is on but not running or not
valid, relays are not reached: RidePlan never falls back to a direct connection. The proxy can still
see which relays you talk to, and Tor does not hide what you publish, which is public.

## GDPR

**Controller.** The controller is the RidePlan maintainer, reachable at the public project contact
email [rideplan.app.assistance@gmail.com](mailto:rideplan.app.assistance@gmail.com). RidePlan holds
no other personal data about you: it has no accounts and no server of its own.

**Legal basis.** Consent and your own action: the app contacts a service only when you ask for it
(or leave on a default listed in the table, which you can turn off in Settings), and optional features such as Nostr
publishing, position sharing and voice commands are off until you switch them on.

**Your rights.** You have the right of access, erasure, portability and objection. Your data is on
your phone, so you exercise them there: you see it in the app, **Delete all data** in Settings
erases the local data (rides, outings, profile, Nostr settings, kept raw data), the backup and GPX
exports give you a portable copy, and each online feature can be switched off. For anything the
app cannot do, write to the contact email above.

**Deleting what you published.** **Delete all data** covers the data on the phone. What you
published on Nostr is copied to relays run by others: RidePlan can send a deletion request
(NIP-09), but relays are free to ignore it, so deletion there is best-effort only and cannot be
guaranteed.

External services receive the data shown in the table and process it under their own privacy
policies (OpenFreeMap, Google, GitHub, Open-Meteo, Amazon S3, Overpass, Wikimedia, Vosk, the Nostr
relays, and the websites your photo links point to). RidePlan does not
operate a server or collect the request metadata listed above. For questions open an issue or write
to the contact email above.
