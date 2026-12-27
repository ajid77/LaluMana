# Nota keluaran

## 4.4.5

- **Semakan Cuaca Koridor Dipertingkat (`CorridorWeatherChecker`):** Menyemak cuaca Open-Meteo bukan sahaja di lokasi semasa pemandu, malah pada titik **+25 km dan +50 km di hadapan laluan aktif** dalam satu panggilan *batch* supaya amaran `FLOOD_PRONE_RAIN` diaktifkan lebih awal sebelum memasuki kawasan hujan.
- **Pengkelasan Tahap Hujan & *Retry* Pintar:** Membezakan `NONE`, `LIGHT_RAIN`, dan `HEAVY_STORM` (WMO `65/82/95..99` atau `>= 5.0 mm`), memendekkan selang semakan semasa navigasi aktif kepada 12 minit, dan membenarkan cubaan semula selepas 2 minit jika gagal/tiada internet (bukan lagi menunggu 25 minit penuh).
- **Amaran Rasmi MET Malaysia (`api.data.gov.my/weather/warning`):** Menambah semakan buletin amaran ribut petir/hujan lebat rasmi secara *non-blocking* dan selamat-gagal.

## 4.4.3

- **Paparan Satelit untuk Memetakan POI:** Menambah tema peta `Satelit` (imej satelit di bawah jalan & label OSM) pada telefon dan Android Auto, bagi memudahkan mengenal pasti bangunan R&R, pejabat kerajaan dan surau sebelum menanda lokasi.
- **Sumbang POI Tempat Solat ke OpenStreetMap (Percuma):** `OsmPrayerPoiContributor` menghantar Nota OSM berstruktur (Masjid, Surau Diri Jumaat, Surau R&R, Surau Pejabat Kerajaan, Surau Mall/Stesen Minyak, Musolla/Balaisah) lengkap dengan tag cadangan (`amenity`, `religion`, `level`, `access`, `opening_hours`, `female`, `wheelchair`, dll.), dan menyimpan POI pada peta tempatan serta-merta. Nota yang gagal dihantar boleh dihantar semula apabila ada talian.
- **Lokasi Peribadi (Peranti Sahaja):** `PrivatePlacesRepository` untuk menyimpan lokasi persendirian (kampung, kebun, tapak kerja) dengan pin ungu di peta, carian, dan sandaran JSON. Tidak dimuat naik ke Supabase, GitHub atau OpenStreetMap.
- **Carian Overpass Diperluas:** Menambah `musholla`, `musola` dan `balaisah` pada pertanyaan Masjid/Surau (carian terdekat dan penyegerakan luar talian).
- **Ujian Unit & CI:** Menambah ujian unit JVM (`GeoMath`, tag POI OSM, pengiraan waktu solat astronomi) dan langkah `testDebugUnitTest` dalam GitHub Actions. Versi binaan diselaraskan kepada `4.4.3` (`versionCode 443`).

## 4.4.2

- **Paparan Peta Navigasi Bersih (Siang & Malam):** Menambah penapis gaya peta `applyCleanNavigationStyleFilter` yang dikongsi antara telefon (`OpenMapPanel`) dan Android Auto (`CarMapRenderer`) untuk menyembunyikan lorong servis/parkir pada zum jauh (`minZoom = 16.2f`), memudarkan warna guna tanah (*landuse*) serta bangunan di tepi jalan, dan melembutkan *road casing* supaya simpang bertingkat lebih kemas.
- **Sembunyi Garisan Trafik Hijau Lancar:** Menyembunyikan lapisan jubin trafik raster penuh (`google-traffic-layer` / `CAR_TRAFFIC_LAYER`) secara lalai supaya jalan lancar tidak dilukis dengan garisan hijau neon yang menyerabutkan peta, sambil mengekalkan paparan jalur kesesakan `SLOW` dan `TRAFFIC_JAM` di atas laluan aktif.

## 4.4.1

- **Android Auto & HeadUnit Reloaded:** Membaiki isu papan kekunci tertutup sendiri dan carian automatik tercetus selepas 2–3 aksara dalam `SearchDestinationCarScreen`; carian penuh kini hanya dijalankan apabila pengguna menekan Cari / Enter.
- **Penapisan Amaran Sehaluan & Koridor Laluan:** Mengetatkan penapisan amaran komuniti dan keselamatan (`NavigationTrackingService`, `MalaysiaSafetyAlertRepository`) menggunakan 3 lapisan — beza sudut arah `<= 45°`, jarak melintang (*cross-track*) `<= 20 m` dari poligaris laluan aktif (`35 m` untuk kategori bencana/banjir), dan kedudukan di hadapan kenderaan sahaja.
- **Simpanan Arah Laporan Tempatan & Android Auto:** Membaiki `CommunityHazardRepository.saveReports` supaya mengekalkan `bearingDegrees`, `yesVotes`, dan `noVotes` dalam storan tempatan, mengekalkan amaran pengguna baharu sebagai sehala (`bidirectional = false` kecuali zon banjir hujan), serta mengikat lokasi dan arah pemanduan ketika skrin laporan dibuka pada Android Auto (`ReportHazardCarScreen`).

## 4.4.0

- Integrasi **Google Routes API v2 (BYOK)** (`GoogleRoutesV2Client`) menggunakan mod `TRAFFIC_AWARE_OPTIMAL` melalui kunci API dalam menu Tetapan, lengkap dengan butang uji sambungan dan *fallback* automatik ke OSRM serta Valhalla.
- Paparan jalur kesesakan trafik masa nyata (`SLOW` dan `TRAFFIC_JAM`) di atas laluan aktif pada telefon (`OpenMapPanel`) dan Android Auto (`CarMapRenderer`), serta pelarasan `maxZoom = 18f` untuk lapisan jubin trafik.
- Semakan semula trafik berkala (setiap 90 saat apabila Routes API v2 aktif) dan cadangan lencongan pantas semasa memandu (`NavigationTrackingService`) menggunakan satu panggilan API tunggal serta kiraan kemajuan `traveledFrac` berasaskan jarak meter terkumpul.
- Penyelarasan kompilasi Kotlin K2 (`OsrmRoutingRepository`, `GoogleRoutesV2Client`, `SystematicMenuDrawer`, `CarInProcessNavigator`) serta penaikan versi binaan ke `4.4.0` (`versionCode = 440`).

## 4.3.1

- Cadangan destinasi mengikut waktu rutin: Pejabat pada hari bekerja (6:00–9:00 pagi dan 1:30–2:30 petang) dan Rumah pada 4:00–6:00 petang.
- Amaran komuniti hanya diumumkan atau mencetuskan lencongan apabila arah laporan sepadan dengan aliran laluan; laporan lama tanpa arah kekal disokong.
- Menambah jenis amaran **Kerja Pembaikan Jalan**.
- Lokasi dan arah laporan diambil ketika butang segi tiga amaran ditekan, sebelum pemilihan kategori.
- Paparan versi aplikasi menggunakan nombor versi binaan semasa.
- Untuk pemasangan Supabase sedia ada, jalankan semula `supabase/community_reports.sql` bagi menambah sokongan arah laporan dan `ROAD_WORKS`.

## 4.2.0

- Road Learner menyegerakkan segmen jalan yang dipermudahkan melalui Supabase dengan ID klien stabil.
- Status akses komuniti merangkumi `PRIVATE`, `ACCESS_REQUIRED`, dan `NO_ACCESS`; konflik menggunakan status paling ketat.
- Raw trip trace kekal setempat. Penyegerakan jalan berjalan bersama kitaran penyegerakan laporan komuniti.

## 4.0.0

- Profil Kurang Simpang boleh menggunakan kiraan lampu isyarat yang dipetakan dalam OpenStreetMap apabila data tersedia bagi semua laluan calon.
- Laporan komuniti disegerakkan melalui Supabase; laporan boleh disahkan dan luput mengikut tempoh kategori.
- Versi ini mengekalkan ciri navigasi, Android Auto, waktu solat, tema peta automatik dan ringkasan perjalanan yang diterangkan dalam aplikasi.

Untuk keluaran terdahulu, rujuk sejarah commit dan tag pada [GitHub](https://github.com/ajid77/LaluMana/releases).
