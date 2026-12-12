# LaluMana

LaluMana is an Android map companion for Muslims in Malaysia. The current beta starts on a live OpenStreetMap-based map and keeps Malaysian prayer features alongside community traffic reports.

## Beta 0.3.0-beta05

- MapLibre Native renders the map using the public OpenFreeMap Liberty style. No Google Maps key, billing account, or `maps.properties` is required.
- On launch, the app requests a fresh high-accuracy GPS fix, centers on it, and continuously follows device location. It supports map gestures.
- Search uses OpenStreetMap's Nominatim service when the user submits a search. It is not autocomplete; use it for interactive lookups, not bulk queries.
- The destination search sits in the lower map panel. Submitting a place searches it, uses the latest GPS fix as the origin, requests up to three OSM driving alternatives, and draws them. Tapping an alternative immediately starts GPS progress and spoken maneuver guidance; the lower panel collapses into a full-screen navigation view with a next-turn banner and an end button. An ongoing notification keeps guidance running in the background.
- Android Auto receives the active route line and next maneuver in the NavigationTemplate surface.
- Routing currently uses the public OSRM demo server. It is best effort, limited to no more than one request per second, and does not promise uptime or current traffic-aware routes. Replace it with a self-hosted or managed OSRM/Valhalla endpoint before broader deployment.
- Long-press the map to choose a report location. Traffic jam, crash, flood, road hazard, and road closure reports appear as pins and expire automatically (30 minutes for jams, 4 hours for other types).
- Traffic reports in this beta are stored only on the reporting phone. They are not shared between users yet; shared community traffic needs a LaluMana backend and moderation/rate-limiting design.
- Nearby mosque/surau data is queried from OpenStreetMap. Qibla remains available. Prayer times use the GPS-detected JAKIM zone; the screen shows only a compact next-prayer/time label.

## Build

Install Android SDK platforms/build tools required by this project, then run:

```powershell
.\gradlew.bat :app:assembleDebug
```

APK output: `app/build/outputs/apk/debug/app-debug.apk`.

## Map and data attribution / limits

MapLibre Native is the open-source Android renderer. The default public OpenFreeMap tile service currently requires no API key, but does not provide an SLA; production deployments should select a tile provider or host that meets their availability and usage requirements. Map rendering includes provider attribution. Nominatim and Overpass are community services; this app makes user-driven, cached/limited requests and should use a suitable hosted service if usage grows.

- Map data © [OpenStreetMap contributors](https://www.openstreetmap.org/copyright).
- Map tiles by [OpenFreeMap](https://openfreemap.org/).
- Prayer times are sourced from the official JAKIM timetable and cached by the app.

## Project structure

- `app/src/main/java/my/muslimmaps/MainActivity.kt` — map-first phone UI, GPS, prayer features and local traffic report storage.
- `app/src/main/java/my/muslimmaps/navigation/OpenMapPanel.kt` — MapLibre renderer and route/report overlays.
- `app/src/main/java/my/muslimmaps/navigation/OsrmRoutingRepository.kt` — OpenStreetMap driving-route request and maneuver parsing.
- `app/src/main/java/my/muslimmaps/navigation/NavigationTrackingService.kt` — foreground GPS progress and voice guidance.
- `app/src/main/java/my/muslimmaps/mosque/` — nearby mosque/surau lookup.
- `app/src/main/java/my/muslimmaps/prayer/` — JAKIM zone and prayer timetable sources.
- `app/src/main/java/my/muslimmaps/car/` — Android Auto map surface and turn card integration.
