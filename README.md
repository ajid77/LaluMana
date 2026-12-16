# LaluMana? (v2.5.0) — Aplikasi Navigasi Muslim Malaysia

**LaluMana?** ialah aplikasi navigasi GPS sumber terbuka yang direka khas untuk pemandu dan musafir Muslim di Malaysia — menggabungkan navigasi peta 3D masa nyata, perancangan persinggahan solat mengikut zon rasmi **JAKIM** (Solat Tamam & pilihan Rukhsah Musafir Jamak/Qasar), direktori R&R sehala lebuh raya, amaran keselamatan komuniti, dan sokongan penuh **Android Auto / HeadUnit Reloaded (HUR)**.

---

## Paparan Antara Muka (Android Phone & Android Auto)

### 1. Paparan Telefon Pintar Android (Mod Carian Langsung & Mod Gelap Navigasi 3D)
![Paparan Penuh LaluMana v2.5.0 di Android Phone](docs/images/lalumana-phone-layout.png)

* **Kiri (Mod Siang — Carian Langsung & Koordinat Terdekat):** Kotak carian menyenaraikan cadangan secara langsung semasa menaip, disusun mengikut padanan kata kunci & jarak koordinat GPS terdekat (`0 – 30 km` untuk cip kategori pantas), lengkap dengan pintasan atas **Rumah**, **Pejabat**, dan senarai **Tempat Kebiasaan** tanpa had serta kad pin manual **`Simpan Lokasi`** & **`Direction To`**.
* **Kanan (Mod Gelap Malam — Navigasi 3D & Fiqh Musafir):** Peta malam berkontras tinggi (automatik mengikut waktu Maghrib–Syuruk JAKIM), kompas **Kiblat**, kad waktu solat & cadangan R&R/masjid sehala, serta lencana **`HAD LAJU`** yang hanya dipaparkan untuk jalan yang mempunyai maklumat had laju disahkan sahaja.

### 2. Paparan Skrin Kereta Android Auto & HeadUnit Reloaded (HUR)
![Paparan Penuh LaluMana v2.5.0 di Android Auto](docs/images/lalumana-android-auto-layout.png)

* **HUD Kereta Bebas Silau:** Kad belokan utama, kompas Kiblat langsung, hitung mundur waktu solat berserta lokasi persinggahan R&R/masjid sehala, butang pantas **`Lapor` / `Masjid` / `Audio`**, pemain **Doa Menaiki Kenderaan**, serta meter kelajuan digital & had laju disahkan.

---

## Ciri-Ciri Utama Versi 2.5.0

* **Prinsip Tegas Solat Tamam vs Pilihan Mod Musafir (`>= 81 km` / 2 Marhalah):**
  * Secara lalai, semua perjalanan merancang waktu **Solat Tamam** (tiada Qasar automatik).
  * Apabila perjalanan melepasi jarak 2 Marhalah (`81 km`), pengguna diberi pilihan 1-ketik untuk mengaktifkan **Mod Musafir** (*Jamak Takdim / Jamak Takhir / Qasar*), lengkap dengan kiraan **3-Zon JAKIM** (Asal, Pertengahan & Destinasi), penapis **Masjid Jumaat**, dan pengiraan falak luar talian jika tiada liputan internet.
* **Pemilih Persinggahan R&R Lebuh Raya Sehala:**
  * Mengutamakan R&R dan Hentian Sebelah pada arah pemanduan yang sama (PLUS, LPT1/LPT2, ELITE, MEX, Guthrie, KL–Karak) supaya tidak perlu membuat pusingan-U jauh.
* **Carian Hibrid Google + OSM & Cip Pintas `0 – 30 km`:**
  * Autolengkap serta-merta ketika menaip dan had radius `0 – 30 km` untuk kategori berdekatan (*Masjid Berdekatan, Makan, Stesen Minyak, R&R / Parkir, Klinik / Hospital, Bank / ATM*).
* **Had Laju Disahkan Sahaja & Amaran Perlahankan Kenderaan `500 m`:**
  * Tanda `HAD LAJU` disembunyikan sepenuhnya pada jalan tanpa data sah (tiada angka tekaan).
  * Amaran khas zon perlahan **Sekolah (`30 km/j`)**, **Hospital (`20 km/j`)**, dan **Taman Kediaman (`15–30 km/j`)**, termasuk amaran awal **`500 meter`** apabila menghampiri zon perlahan dari jalan laju (`>= 65–70 km/j`).
* **Pembelajaran Jalan Baharu Komuniti (`3–5x` Laluan) & Pin Manual:**
  * Mengesan jalan baharu yang belum wujud di peta selepas dilalui `3–5` kali secara konsisten untuk dipaparkan di peta dan dikongsi ke pangkalan data GitHub komuniti.
* **Backup & Restore Lengkap (`Format v3`):**
  * Menyimpan dan memulihkan lokasi **Rumah**, **Pejabat**, senarai **Tempat Kebiasaan** tanpa had, **Kesukaan**, pilihan **Mod Gelap**, dan data komuniti dalam satu fail JSON.

---

## Teknologi & Bahasa Pembangunan

* **Bahasa Teras:** 100% **Kotlin** (Jetpack Compose, Android for Cars App Library, Coroutines)
* **Enjin Peta & Penghalaan:** MapLibre Native SDK 3D, OSRM / Valhalla Multi-Profile Routing, Overpass & Nominatim OSM + Android Native Geocoder
* **Data & Automasi:** JSON / GeoJSON (Zon Solat JAKIM, Direktori R&R Malaysia, Amaran AWAS/Jalan Berlobang & Jalan Komuniti) + GitHub Actions CI/CD

---

## Muat Turun & Pemasangan APK

Muat turun fail **`LaluMana-debug.apk`** terkini terus daripada halaman **[GitHub Releases](https://github.com/ajid77/LaluMana/releases)** dan pasang pada peranti Android anda (Android 8.0 / API 26 ke atas).

---

## Doa & Sumbangan Komuniti

Mohon doakan kebaikan ke atas usaha kecil ini. Moga beroleh kebaikan atas penggunaan.  
Sebarang komen, laporan isu, dan cadangan penambahbaikan boleh dimajukan terus ke **[https://github.com/ajid77/LaluMana](https://github.com/ajid77/LaluMana)**.