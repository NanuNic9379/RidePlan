# Field test on a real phone (#63)

A short checklist for the owner, to ride the beta on a real phone before calling it ready for
the Alps. Write the results as a comment on #63 and open one issue per blocker found.

## Before you go

- [ ] Note phone model, Android version, RAM. If possible repeat on a low-end phone (3-4 GB RAM)
      and on a recent one.
- [ ] Install the build from the Release; on the second run, update from the previous Release
      with the in-app updater.
- [ ] Keep `adb logcat` running at home for the first ride (crashes, ANRs).

## 1. Italy and Alps road data

- [ ] On Wi-Fi, plan a ride in Italy and one in the Alps; download the road data the sheet offers.
- [ ] Note download time and the space used (You > Downloaded map data).
- [ ] With "Download only on Wi-Fi" on and mobile data, the app asks before downloading.

## 2. Italy - Switzerland ride across areas

- [ ] Plan Milan - Lugano - Stelvio - Innsbruck. The route is calculated across the areas, with
      no stop marked as "outside the road data".
- [ ] The line on the map is continuous at the borders (no detour around a hidden junction).

## 3. Unpaved choice

- [ ] Plan a ride with an unpaved stretch: the sheet says so, the avoid / allow choice works.
- [ ] Curves "Max": when it would keep you on dirt, the sheet says the level was lowered.

## 4. Pass closures and speed cameras

- [ ] Stelvio / Gavia ride: the seasonal closure shows in the sheet and on the map.
- [ ] Fixed speed cameras show (Italy only) and the alert fires while navigating; turning them
      off in Settings hides them.

## 5. Without signal (#521)

- [ ] Route options has no "Without signal" row, and pressing Go never asks about downloads.
- [ ] Start navigating a long ride on Wi-Fi: the map along the road is saved stretch by stretch
      (Settings > Downloaded map data lists road data only, never maps).
- [ ] Airplane mode in the middle of the ride: the map shows along the stretches already fetched;
      leave the route on purpose where no road data was fetched: the planned line stays, no crash,
      no dialog. Where the data was fetched, a new route is found.
- [ ] Mobile data with "Fetch ahead on mobile data" off: nothing is fetched until Wi-Fi.
- [ ] End the navigation: after a couple of minutes the temporary maps and road data are gone
      (storage use in the phone settings goes back down). Kill the app during a navigation:
      the next start removes them.

## 6. Navigation with the screen off

- [ ] Navigate at least 1 hour. Turn the screen off and on, switch to another app and back:
      voice and position keep going.
- [ ] Note battery % per hour, phone heat, any crash or freeze (logcat).
- [ ] Battery saver (#172): set it to Always and ride an hour with turns far apart. The screen goes
      off between turns and comes on about 1 km before each one, over the lock screen; every turn is
      still announced. Compare the battery % per hour shown at the finish with a ride with it off.

## 7. Sharing

- [ ] Share a ride by QR and import it on a second phone: same route, private zones cut.
- [ ] Share as GPX to another app (e.g. a navigator) and open it there.
- [ ] Publish on Nostr with Amber and follow the ride from the second phone; edit the ride and
      check the update arrives.

## Report

For each section: OK / problem, with phone, Android version and a short note. Attach logcat
for crashes. Done when the report is on #63 and every blocker has its own issue.

## Release candidate ride (#792)

Before v1.0, the same checklist is ridden with the release candidate for two weeks (RC1 target
2027-02-08, v1.0 target 2027-03-15, see [RELEASES.md](RELEASES.md)). Also check the device items
of #73, #74, #75, #76, #77 and #111, and the Bluetooth intercom with a headset. Done when no P1 bug is
open at the end of the two weeks.
