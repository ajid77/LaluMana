# Panduan Menyumbang kepada LaluMana? (Contributing Guide)

Terima kasih kerana berminat untuk sama-sama membangunkan **LaluMana?** — aplikasi navigasi komuniti & teman perjalanan Muslim sumber terbuka untuk Malaysia (Android & Android Auto).

## Bidang Sumbangan Utama yang Dialu-alukan

1. **Modularisasi Seni Bina Kod (MVVM / Jetpack Compose)**
   - Pecahkan `MainActivity.kt` sedikit demi sedikit mengikut aliran (`ui/search/`, `ui/routes/`, `ui/navigation/`, `ui/reports/`, `viewmodel/`). Elakkan perubahan besar yang mengubah tingkah laku dalam satu PR.
2. **Enjin Penghalaan & Carian Malaysia**
   - Integrasi Valhalla / OSRM tempatan, panduan lorong (*lane guidance*), had laju jalan, dan sokongan peta luar talian (PMTiles/MBTiles).
3. **Ciri Khas Pemandu Muslim**
   - Butang *1-Tap Waypoint* ("Singgah Solat" sepanjang laluan tanpa membatalkan destinasi akhir).
   - Mod Musafir automatik (> 2 Marhalah / ~81 km) untuk indikator Jamak & Qasar.
   - Suara panduan navigasi Bahasa Melayu semula jadi.
4. **Backend Komuniti Masa Nyata**
   - Penyegerakan laporan trafik (kesesakan, banjir kilat, kemalangan, penutupan jalan) dan maklumat kemudahan surau/masjid menggunakan Supabase (PostGIS) atau Firebase.
5. **Pengujian Android Auto (`androidx.car.app`)**
   - Menguji keserasian resolusi pelbagai *head unit* kereta di Malaysia (Proton, Perodua, Honda, Toyota, aftermarket Android player).

---

## Cara Membina Projek Di Komputer Anda

### Keperluan Sistem
- **JDK 17** atau **JDK 21**
- **Android SDK** (Compile SDK `37`, Target SDK `36`, Build Tools `36.0.0`)
- Tiada kunci API Google Maps atau akaun pengebilan diperlukan!

### Langkah Binaan
1. *Fork* dan *clone* repositori ini:
   ```bash
   git clone https://github.com/<username-anda>/lalumana.git
   cd lalumana
   ```
2. Pastikan lokasi Android SDK ditetapkan dalam `local.properties` (jangan komit fail ini):
   ```properties
   sdk.dir=/laluan/ke/Android/Sdk
   ```
3. Bina APK Debug:
   - **Windows (PowerShell):**
     ```powershell
     .\gradlew.bat :app:assembleDebug
     ```
   - **macOS / Linux:**
     ```bash
     ./gradlew :app:assembleDebug
     ```
4. Fail APK akan terhasil di `app/build/outputs/apk/debug/app-debug.apk`.

---

## Piawaian Kod & Pull Request (PR)

- **Pengekodan Fail Sumber Kotlin (`.kt`):** Kekalkan aksara ASCII bersih atau gunakan ikon vektor (`ImageVector` / `Canvas`) bagi mengelakkan isu *mojibake* rentas sistem operasi Windows/Linux/macOS.
- **Jangan Komit Fail Rahsia / Binaan:** Jangan sekali-kali memasukkan `local.properties`, `*.keystore`, `*.jks`, folder `.gradle/`, atau `build/` ke dalam PR.
- **Jangan sertakan kelayakan peribadi:** Jangan hantar kunci Google Places, token, atau fail konfigurasi peribadi dalam kod, tangkapan skrin, logcat, atau fail sandaran contoh.
- **Patuhi Had Pelayan Komuniti:** Jangan letakkan panggilan pukal (*bulk/looping requests*) ke pelayan awam OSM Nominatim, Overpass, atau OSRM demo. Gunakan *cache* dan *debounce* yang disediakan.
- **Keselamatan Pemandu Android Auto:** Sebarang perubahan pada modul `car/` mestilah mematuhi kekangan templat `androidx.car.app` (cth: `NavigationTemplate` hanya membenarkan maksimum 4 tindakan dan maksimum 1 tajuk teks pada `ActionStrip`).

### Aliran Kerja PR
1. Cipta *branch* baharu: `git checkout -b feat/nama-ciri-anda`
2. Bina APK debug secara tempatan dengan `./gradlew :app:assembleDebug` dan uji perubahan pada peranti atau emulator yang sesuai.
3. Hantar *Pull Request* ke *branch* `main` berserta penerangan ringkas, langkah semakan, dan tangkapan skrin (jika melibatkan perubahan UI).
