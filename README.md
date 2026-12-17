# LaluMana?

Aplikasi navigasi & pemanduan jalanan untuk pengguna di Malaysia (dengan sokongan telefon pintar dan **Android Auto**), menggabungkan panduan laluan, kesedaran waktu solat/musafir, pelaporan komuniti jalan raya, serta analisis & eksport kajian perjalanan.

> *"Ijazah terbaik datangnya dari jalanan"* — https://github.com/ajid77/LaluMana

---

## Sejarah Ringkas Evolusi Versi

* **Versi Awal / Asas (`v1.x` – `v2.0`):** Asas navigasi peta OpenStreetMap/MapLibre, panduan destinasi, carian lokasi Malaysia, integrasi waktu solat/arah kiblat/musafir, pangkalan data amaran keselamatan & jalan komuniti (`community_alerts_malaysia.json` & `community_roads_malaysia.json`), serta jurnal kajian perjalanan (`TripAnalyticsJournal`).
* **Versi `v3.1.1`:** Penyelarasan susun atur responsif pada telefon beresolusi tinggi / skala fon besar (bar atas seimbang, ikon pintasan tidak terpotong, kotak carian satu baris kompak, had lebar kad `560 dp`) serta sokongan Android Auto.
* **Versi `v3.5.0` (Terkini):**
  * **Peta Automatik Siang & Malam (`AUTO_DAY_NIGHT`):** Penukaran automatik tema peta antara mod siang cerah dan mod malam gelap mengikut jadual waktu Maghrib–Syuruk Malaysia / tema sistem, serta kawalan manual dan penyelarasan skrin kereta.
  * **6 Bar Kategori Lapor Insiden (Jajaran Kanan, Berbingkai Pastel, Tanpa "Hantu"):**
    1. **Kemalangan** (`ACCIDENT`)
    2. **Kenderaan di Bahu Jalan** (`VEHICLE_ON_SHOULDER`)
    3. **Jalan Rosak / Halangan** (`ROAD_HAZARD_OBSTACLE`) — sub-bar: **Lubang** *(termasuk penutup besi hilang; boleh kekal hingga disahkan dibaiki)*, **Objek**, **Haiwan**
    4. **Polis Speed Trap** (`POLICE_SPEED_TRAP`) — sub-bar: **Nyata** & **Menyorok** dengan simbol ikon berbeza
    5. **Jalan Tutup** (`ROAD_CLOSED`) — diletakkan di bahagian bawah kerana jarang berlaku, dengan lencongan wajib
    6. **Bencana Alam** (`NATURAL_DISASTER`) — diletakkan di bahagian bawah kerana jarang berlaku, dengan lencongan wajib
    *(Kategori `"Hantu"` dibuang sepenuhnya).*
  * **Smart Route Engine & Sinopsis Perbandingan:**
    * Pembelajaran corak laluan manual pemandu secara automatik walaupun destinasi bukan tempat kegemaran.
    * Perbandingan **Laluan Sebenar / Manual Anda vs Route A, B, C** (masa & jarak).
    * Paparan Sinopsis kompak berikon pada telefon dan Android Auto.
    * Eksport emel dwi-lampiran: **Infografik Grafik (`.PNG`)** + **Data Dataset (`.CSV`)**.
  * **Sistem *Live Cloud* Amaran Sementara:** Ditangguhkan ke **versi 5**.

---

## GitHub Actions & Binaan APK

* **Binaan APK Automatik (`.github/workflows/build-apk.yml`):** Menjalankan `gradle assembleDebug` secara automatik pada *push* ke `main`, *push* tag `v*`, atau secara manual melalui *workflow dispatch*, serta memuat naik *artifact* APK.
* **Penyelarasan Data Komuniti (`.github/workflows/sync-community-alerts.yml`):** Menggabungkan kemas kini data komuniti yang diluluskan daripada GitHub Issues ke fail pangkalan data JSON Malaysia.
