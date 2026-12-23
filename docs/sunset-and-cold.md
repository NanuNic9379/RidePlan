# Sunset and cold warnings (#231)

What the rider sees: before leaving, one card on the ride sheet says whether the ride gets to its
end after dark, and whether it crosses cold or ice. It offers a fix, shows light and temperature
along the route, and repeats the cold as a hint on the Ride Display when the cold point is close.

## Done

- **Sunset** (`ride/SolarTimes.kt`, `ride/SunsetWatch.kt`): computed on the phone for the ride's
  own date, any day of the year, no network. A ride with no date counts as today.
- **Cold** (`ride/RideWeather.kt`): the Open-Meteo forecast of each stop at the time the group
  gets there, kept with the ride so it can be read offline. Cold is at or below the preset
  (3, 5 or 8 °C), ice risk at 1 °C or lower, always.
- **Height correction**: the forecast is for a grid point, not for the road. When the height of
  the stop is known, the temperature moves by about 6.5 °C per 1000 m between the grid point's
  height (Open-Meteo returns it with the forecast) and the stop's: `RideWeather.correct`. The card
  says "About". Without the height of the stop the forecast is used as it is. Nothing yet gives a
  stop its height (the elevation data of #84 is not built), so today every figure is the raw
  forecast; the correction starts working the day a source fills `StopWeather.pointElevationM`.
- **The card** (`personal/RideWarningsUi.kt`): "Before you leave", with the late arrival, the cold
  or ice stop, **Fix it** and **Along the route**. Leave and arrival times sit above it.
- **Fix it**: "Leave N minutes earlier" (N is a multiple of 15, at most 3 hours) moves the planned
  times of the day and shows the new start and arrival first; the sheet then offers **Undo**, which
  moves them back by the same amount (`ProfileData.shiftStopTimes`). "Pack for the cold" is a
  checklist (thermal layer, winter gloves, clear visor). The shorter variant is not offered yet: it
  needs the variants of [multi-day-trips.md](multi-day-trips.md) first.
- **Along the route** (`ride/DaySegments.kt`): a daylight strip, the temperature line with the cold
  and ice thresholds drawn on it, and a row per segment with plain chips (daylight, dark from,
  temperatures, cold, ice risk).
- **Multi-day trips** (`ride/DayPlan.kt`, `ride/DayVerdicts.kt`): one verdict per day, each with its
  own date (the ride date plus the day), its own start time and the sunset at the end of that day.
  The plain `Timetable` runs on without sleeping (day 2 would arrive at 33:00), so each day restarts
  its clock at the planned time of the stop it starts from, else at the previous day's time. The card
  names the day to change and "Ways to fix day N" opens the same fix sheet for that day only.
- **In the ride** (`nav/ColdAlert.kt`): a banner on the Ride Display and one voice prompt per ride
  when the cold point of the saved forecast is within 25 km ahead (`ColdAhead.pick`). It follows the
  voice mute button, like the sunset hint, and it takes its turn in the warning list of
  `nav/NavWarnings.kt` (below the sunset hint, with the "+1" when two are waiting).
- **Settings** (Planning): *Sunset warnings* (with "Count as dark": at sunset, 15 or 30 minutes
  before), *Cold warnings* (with "Warn me at or below": 3, 5 or 8 °C), *Hints on the Ride Display*
  and *Say each hint once*. Defaults are what the warnings did before the presets: on, at sunset,
  5 °C. The cold check also needs *Weather along the ride*.

## Edge cases

| Case | What the rider sees |
|---|---|
| Offline, forecast kept | The cold row from the kept forecast, "No signal. Updated 3 h ago." and Retry |
| Offline, never loaded | Sunset as usual; "Cold not checked: open this ride once with a signal" |
| Ride day 16 days or more ahead | Sunset as usual; "Cold not checked yet" with the first day it can be checked |
| No stop has a time | "Add a start time to check sunset" with a button; the cold check assumes 09:00 |
| Switches off | Nothing about sunset or cold on the sheet or the Ride Display |
| Weather along the ride off | "Cold not checked: turn on Weather along the ride" |

## Privacy

Sunset is arithmetic on the phone. The cold check uses the same forecast request as the weather
card (rounded stop points, nothing else; see [PRIVACY.md](PRIVACY.md)); the in-ride hint reads the
forecast kept on the phone and sends nothing.

## Left

- The shorter variant as a suggested action, with the rejoin point (needs variants).
- A height for every stop (elevation, #84), so the correction applies.
- Re-fetching the forecast for the shifted times shows the new temperature in the preview.
