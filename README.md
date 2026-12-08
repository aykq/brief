<div align="center">
  <img src="art/icon.png" alt="Brief" width="120">

  # Brief

  **A clock widget with weather, your next event and your next alarm**

  [![Latest Release](https://img.shields.io/github/v/release/aykq/brief?label=download&color=blue)](https://github.com/aykq/brief/releases/latest)
  [![License: MIT](https://img.shields.io/badge/license-MIT-green)](LICENSE)
  [![Platform](https://img.shields.io/badge/Android-8.0%2B-3DDC84?logo=android&logoColor=white)](https://github.com/aykq/brief/releases)

  [Türkçe](README-TR.md)
</div>

---

Brief is an Android home screen widget that puts the time, date, weather, next calendar event and next alarm in one centered block.

## Features

- **Clock and date**: follows your 12/24-hour setting.
- **Weather**: icon and temperature from [Breezy Weather](https://github.com/breezy-weather/breezy-weather) (its first location), or from [Open-Meteo](https://open-meteo.com/) for a city you pick. Data older than 3 hours is dimmed.
- **Next event**: looks 14 days ahead. A timed event that is running or starts within an hour comes first, then today's all-day events, then whatever is next. `+2` means two more all-day events that day.
- **Next alarm**: shows when your next alarm will ring.
- **Taps**: the clock opens your alarms, the date opens your calendar, the event opens its details, and the weather opens the app you choose.
- **Temperature unit**: automatic, Celsius or Fahrenheit.

## Installation

Download `brief-*.apk` from **[GitHub Releases](https://github.com/aykq/brief/releases/latest)** and open it on your phone.

**Requirements:** Android 8.0 or later.

## Getting Started

1. Open Brief and allow calendar access if you want the event line.
2. For weather, either allow access to Breezy Weather or set a city.
3. Add the Brief widget to your home screen (5x2 works best).
4. Optional, for instant weather updates: in Breezy Weather's settings, under External modules, send the location update notifier data to Brief.

## Privacy

Your calendar and alarm information stays on your phone. Brief only goes online for Open-Meteo: the city name you search for, and that city's coordinates to fetch the weather. No ads, no analytics, no account.

## Known Limitations

- The app is in English only.
- With Breezy Weather, only the first location is shown.
- All your calendars are included; there is no calendar picker.
- Android only tells apps about the single next alarm. If that one was not set by a clock, alarm or sleep app (a calendar reminder, for example), the alarm line is hidden.
- Tested on a Samsung phone only.

## Building

You need JDK 17 and the Android SDK.

```
./gradlew assembleDebug
```

Release builds are signed when `BRIEF_RELEASE_KEYSTORE` and `BRIEF_RELEASE_KEYSTORE_PASSWORD` are set.

## License

[MIT](LICENSE), except the weather icons: they come from Breezy Weather, resized, and are licensed under LGPL-3.0 with additional terms, see [licenses/Breezy-Weather-icons.txt](licenses/Breezy-Weather-icons.txt). Weather data by [Open-Meteo.com](https://open-meteo.com/), [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/).
