LaluMana? ialah aplikasi navigasi sumber terbuka untuk pemandu Muslim & komuniti di Malaysia pada Android dan Android Auto. Dibina 100% di atas ekosistem peta terbuka (MapLibre Native + OpenStreetMap + OSRM) tanpa memerlukan kunci API berbayar Google Maps, lengkap dengan pengesanan zon waktu solat JAKIM secara luar talian (GeoJSON) dan anggaran masjid/surau sepanjang perjalanan.

Ciri-Ciri Utama (v0.3.9-beta13)
1. Navigasi 3D Ala Waze & UI Mesra Pemandu
Peralihan Kamera 2D ke 3D Sinematik: Kamera peta mencondong secara automatik ke sudut pemanduan 3D (58° tilt) dengan ikon Kereta Kuning menghala mengikut arah jalan raya.

Banner Belokan Visual Pantas: Banner latar peach di penjuru atas kiri dengan simbol anak panah hijau besar (menggantikan teks panjang yang mengganggu fokus), jarak ke simpang seterusnya, nama jalan/lebuh raya, dan kawalan suara.

Auto-Reroute & Audio Ducking: Pengiraan semula laluan secara automatik apabila tersasar > 70m serta panduan suara yang merendahkan bunyi radio/muzik kereta secara automatik (USAGE_ASSISTANCE_NAVIGATION_GUIDANCE).

Penamatan Selamat: Butang bulat X di penjuru bawah kanan dengan pengesahan "Adakah anda pasti?" bagi mengelakkan tertekan secara tidak sengaja.

2. Pintar Waktu Solat JAKIM & Kompas Kiblat Sepanjang Laluan
Pengesanan Zon JAKIM Luar Talian: Menentukan kod zon waktu solat JAKIM secara tepat berdasarkan poligon sempadan jakim_zone_boundaries.geojson mengikut koordinat GPS semasa dan sepanjang laluan merentas daerah/negeri.

Overlay Anggaran Waktu Solat Ketika Memandu: Sebaik navigasi bermula, paparan teks ringkas muncul di sebelah kompas Kiblat:

Ikon Bulan & Bintang: Nama dan waktu solat seterusnya.

Ikon Jam: Kiraan detik langsung (live countdown H:mm:ss) menjelang masuk waktu solat.

Ikon Masjid: Anggaran lokasi pemandu ketika masuk waktu solat berserta nama masjid/surau terdekat di titik perjalanan tersebut.

Overlay Kompas Kiblat Terapung: Kompas masa nyata menggunakan sensor putaran peranti + deklinasi geomagnetik yang menyala hijau zamrud apabila sejajar dengan arah Kaabah.

3. Carian Destinasi Pantas & Pengesahan Drop-Pin OpenStreetMap
Autocomplete Langsung + Penapis Masjid berdekatan: Menggabungkan carian Nominatim, Photon OSM, dan pangkalan data tempat solat tempatan.

Pratonton Drop-Pin 100% Data OpenStreetMap: Menekan hasil carian menjatuhkan pin merah pada peta dan memaparkan maklumat penuh OSM (alamat, kategori, kemudahan halal/wuduk/OKU/parkir, waktu operasi, telefon) sebelum mengira pilihan laluan.

4. Sokongan Penuh Android Auto (androidx.car.app)
Memaparkan permukaan peta 3D MapLibre + kereta kuning terus pada skrin head unit kereta melalui VirtualDisplay.

Carian 6 Masjid & Surau Terdekat (NearbyMosquesCarScreen) dengan anggaran sempat solat.

Paparan Jadual 5 Waktu Solat JAKIM (PrayerTimesCarScreen) terus di skrin kereta.

Muat Turun & Pemasangan APK
Pilihan A: Muat Turun Terus dari GitHub Actions / Releases (Tanpa Perlu Build)
Pergi ke tab Actions atau Releases di repositori ini.

Klik binaan paling terkini pada branch main dan muat turun artifak LaluMana-debug-apk.

Ekstrak dan pasang LaluMana-debug.apk pada telefon Android anda.

Buka LaluMana? sekali di telefon terlebih dahulu dan benarkan akses Lokasi (Precise) serta Notifikasi.

Tip Mengaktifkan LaluMana? di Android Auto (Sideload APK)
Oleh sebab APK ujian dipasang di luar Google Play Store, aktifkan tetapan pembangun Android Auto sekali sahaja:

Buka Settings telefon -> Connected devices -> Connection preferences -> Android Auto.

Skrol ke bawah dan ketik Version sebanyak 10 kali sehingga mod pembangun diaktifkan.

Ketik menu 3 titik (atas kanan) -> Developer settings.

Tandakan kotak Unknown sources.