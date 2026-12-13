# LaluMana?

[![Build LaluMana APK](https://github.com/ajid77/lalumana/actions/workflows/android.yml/badge.svg)](https://github.com/ajid77/lalumana/actions/workflows/android.yml)
[![License: GPL v3](https://img.shields.io/badge/License-GPLv3-green.svg)](LICENSE)
[![Platform](https://img.shields.io/badge/Platform-Android%20%7C%20Android%20Auto-blue.svg)](#sokongan-android-auto)

**LaluMana?** ialah aplikasi navigasi sumber terbuka untuk pemandu Muslim & komuniti di Malaysia pada **Android** dan **Android Auto**. Dibina 100% di atas ekosistem peta terbuka (**MapLibre Native + OpenStreetMap + OSRM**) tanpa memerlukan kunci API berbayar Google Maps, lengkap dengan pengesanan zon waktu solat **JAKIM** secara luar talian (GeoJSON) dan anggaran masjid/surau sepanjang perjalanan.

---

## Ciri-Ciri Utama (v1.0.0)

### 1. Navigasi 3D Ala Waze & UI Mesra Pemandu
- **Peralihan Kamera 2D ke 3D Sinematik:** Kamera peta mencondong secara automatik ke sudut pemanduan 3D (`58°` tilt) dengan **ikon Kereta Kuning** menghala mengikut arah jalan raya.
- **Banner Belokan Visual Pantas:** Banner latar *peach* di penjuru atas kiri dengan **simbol anak panah hijau** besar (menggantikan teks panjang yang mengganggu fokus), jarak ke simpang seterusnya, nama jalan/lebuh raya, dan kawalan suara.
- **Auto-Reroute & Audio Ducking:** Pengiraan semula laluan secara automatik apabila tersasar `> 70m` serta panduan suara yang merendahkan bunyi radio/muzik kereta secara automatik (`USAGE_ASSISTANCE_NAVIGATION_GUIDANCE`).
- **Penamatan Selamat:** Butang bulat `X` di penjuru bawah kanan dengan pengesahan *"Adakah anda pasti?"* bagi mengelakkan tertekan secara tidak sengaja.

### 2. Pintar Waktu Solat JAKIM & Kompas Kiblat Sepanjang Laluan
- **Pengesanan Zon JAKIM Luar Talian:** Menentukan kod zon waktu solat JAKIM secara tepat berdasarkan poligon sempadan `jakim_zone_boundaries.geojson` mengikut koordinat GPS semasa dan sepanjang laluan merentas daerah/negeri.
- **Overlay Anggaran Waktu Solat Ketika Memandu:** Sebaik navigasi bermula, paparan teks ringkas muncul di sebelah kompas Kiblat:
  - **Ikon Bulan & Bintang:** Nama dan waktu solat seterusnya.
  - **Ikon Jam:** Kiraan detik langsung (*live countdown* `H:mm:ss`) menjelang masuk waktu solat.
  - **Ikon Masjid:** Anggaran lokasi pemandu ketika masuk waktu solat berserta **nama masjid/surau terdekat** di titik perjalanan tersebut.
- **Overlay Kompas Kiblat Terapung:** Kompas masa nyata menggunakan sensor putaran peranti + deklinasi geomagnetik yang menyala hijau zamrud apabila sejajar dengan arah Kaabah.

### 3. Carian Destinasi Pantas & Pengesahan Drop-Pin OpenStreetMap
- **Autocomplete Langsung + Penapis `Masjid berdekatan`:** Menggabungkan carian Nominatim, Photon OSM, dan pangkalan data tempat solat tempatan.
- **Pratonton Drop-Pin 100% Data OpenStreetMap:** Menekan hasil carian menjatuhkan pin merah pada peta dan memaparkan maklumat penuh OSM (alamat, kategori, kemudahan halal/wuduk/OKU/parkir, waktu operasi, telefon) sebelum mengira pilihan laluan.

### 4. Sokongan Penuh Android Auto (`androidx.car.app`)
- Memaparkan permukaan peta 3D MapLibre + kereta kuning terus pada skrin *head unit* kereta melalui `VirtualDisplay`.
- Carian **6 Masjid & Surau Terdekat** (`NearbyMosquesCarScreen`) dengan anggaran sempat solat.
- Paparan **Jadual 5 Waktu Solat JAKIM** (`PrayerTimesCarScreen`) terus di skrin kereta.

---

## Muat Turun & Pemasangan APK

### Pilihan A: Muat Turun Terus dari GitHub Actions / Releases (Tanpa Perlu Build)
1. Pergi ke tab [**Actions**](https://github.com/ajid77/lalumana/actions) atau [**Releases**](https://github.com/ajid77/lalumana/releases) di repositori ini.
2. Klik binaan paling terkini pada *branch* `main` dan muat turun artifak **`LaluMana-debug-apk`**.
3. Ekstrak dan pasang `LaluMana-debug.apk` pada telefon Android anda.
4. Buka **LaluMana?** sekali di telefon terlebih dahulu dan benarkan akses **Lokasi (Precise)** serta **Notifikasi**.

### Tip Mengaktifkan LaluMana? di Android Auto (Sideload APK)
Oleh sebab APK ujian dipasang di luar Google Play Store, aktifkan tetapan pembangun Android Auto sekali sahaja:
1. Buka **Settings** telefon -> **Connected devices** -> **Connection preferences** -> **Android Auto**.
2. Skrol ke bawah dan ketik **Version** sebanyak **10 kali** sehingga mod pembangun diaktifkan.
3. Ketik menu **3 titik** (atas kanan) -> **Developer settings**.
4. Tandakan kotak **Unknown sources**.

---

## Bina Sendiri Dari Kod Sumber (Build From Source)

Projek ini tidak memerlukan sebarang kunci API rahsia atau `maps.properties`.

```powershell
git clone https://github.com/ajid77/lalumana.git
cd lalumana
.\gradlew.bat :app:assembleDebug
```

Fail APK akan dijana di: `app/build/outputs/apk/debug/app-debug.apk`.

---

## Struktur Projek

- `app/src/main/java/my/muslimmaps/MainActivity.kt` — UI utama Jetpack Compose, carian autocomplete, pengesahan pin OSM, dan overlay anggaran waktu solat.
- `app/src/main/java/my/muslimmaps/navigation/` — Enjin peta `OpenMapPanel` (MapLibre 2D/3D + kereta kuning), penghalaan `OsrmRoutingRepository`, dan servis GPS latar belakang `NavigationTrackingService`.
- `app/src/main/java/my/muslimmaps/car/` — Integrasi penuh Android Auto (`MuslimMapsCarAppService`, `CarMapRenderer`, `MuslimMapsCarScreen`, `NearbyMosquesCarScreen`, `PrayerTimesCarScreen`).
- `app/src/main/java/my/muslimmaps/prayer/` — Penyelesai poligon GeoJSON `JakimZoneResolver` & jadual waktu solat `JakimPrayerTimesRepository`.
- `app/src/main/java/my/muslimmaps/mosque/` — Carian masjid, surau, dan bilik solat R&R melalui Overpass OpenStreetMap (`NearbyPrayerPlacesRepository`).
- `app/src/main/java/my/muslimmaps/qibla/` — Kiraan sudut arah Kaabah & kompas terapung (`QiblaCompassOverlay`).

---

## Hala Tuju Komuniti (Roadmap)

Lihat [CONTRIBUTING.md](CONTRIBUTING.md) jika anda ingin menyumbang kepada mana-mana sasaran berikut:
- [ ] Modularisasi kod UI telefon kepada pakej MVVM yang terasing daripada `MainActivity.kt`.
- [ ] *1-Tap Waypoint* **"Singgah Solat"** sepanjang laluan tanpa membatalkan destinasi akhir.
- [ ] Penyegerakan awan (*Supabase / PostGIS*) untuk laporan trafik komuniti masa nyata & pengesahan kemudahan surau/masjid.
- [ ] Panduan suara Bahasa Melayu Malaysia semula jadi & panduan lorong (*lane guidance*).
- [ ] Mod Musafir automatik (> 81 km / 2 Marhalah) & sokongan peta luar talian penuh Malaysia.
- [ ] Pelayan *self-hosted* Valhalla & jubin peta Malaysia untuk kelajuan produksi.

---

## Atribusi Data & Lesen

- Data peta © [Penyumbang OpenStreetMap](https://www.openstreetmap.org/copyright) (ODbL).
- Jubin peta vektor oleh [OpenFreeMap](https://openfreemap.org/).
- Data waktu solat rasmi daripada e-Solat JAKIM & sempadan pentadbiran Malaysia (lihat `app/src/main/assets/MAP_DATA_ATTRIBUTION.txt`).
- Kod sumber aplikasi ini dilesenkan di bawah **[GNU General Public License v3.0 (GPL-3.0)](LICENSE)**.

---

## Kredit Pencipta

> **Pemanduan cara Malaysia. Aplikasi Android dicipta oleh ajid77 dan boleh didownload dari (https://github.com/ajid77/LaluMana) Diinspirasi dari code "Vela Map"**
