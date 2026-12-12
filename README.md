# LaluMana?

LaluMana? is an Android & Android Auto map companion for Muslims in Malaysia. It renders a live OpenStreetMap-based map with MapLibre, detects JAKIM prayer zones offline via GeoJSON boundaries, estimates where along your drive the upcoming prayer time will enter (with 2–3 nearby mosques/suraus), and provides spoken turn-by-turn navigation with automatic off-route recalculation.

## Beta 0.3.5-beta09

- **100% Native OpenStreetMap Place Info on Same Screen**:
  - Removed all Google Maps links/buttons. Selecting a Pin pulls rich OpenStreetMap metadata directly onto the same confirmation card (category, address, operator/brand, building levels, halal/wudu/OKU/Wi-Fi/parking facilities, opening hours, phone, website, and OSM object ID).
- **En-Route Prayer Time Driver Intercept & 2–3 Suggested Mosques Overlay**:
  - As soon as a destination Pin is chosen, LaluMana? calculates your route in the background, estimates **where you will be when the next JAKIM prayer time enters** (resolving the exact JAKIM zone at that intercept coordinate), and displays **2–3 nearby mosques/suraus** around that estimated location.
  - Rendered as **pure colored text only** right next to the **Qibla compass icon** on the top-left map overlay.
- **Full Android Auto Experience (`androidx.car.app`)**: 3D heading-up navigation map, 6 nearest mosques/suraus screen, JAKIM 5-prayer timetable screen, audio-ducked voice guidance, and automatic off-route recalculation.

## Build

```powershell
.\gradlew.bat :app:assembleDebug
```

APK output: `app/build/outputs/apk/debug/app-debug.apk`.
