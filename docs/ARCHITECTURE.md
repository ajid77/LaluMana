# Gambaran seni bina

LaluMana? ialah satu modul Android Kotlin. `MainActivity` menjadi hos aplikasi dan Compose; pakej di bawah `my.muslimmaps` mengumpulkan sebahagian besar domain mengikut ciri seperti `navigation`, `places`, `prayer`, `report` dan `car`.

## Aliran utama

1. Pengguna mencari destinasi dan memilih hasil.
2. Aplikasi mendapatkan pilihan laluan daripada repositori penghalaan.
3. Navigasi aktif menggunakan `NavigationTrackingService` untuk lokasi latar hadapan dan berkongsi keadaan panduan dengan UI telefon serta Android Auto.
4. Ciri pilihan seperti laporan komuniti dan waktu solat membaca atau mengemas kini data melalui repositori masing-masing.

## Arah pemecahan UI

`MainActivity.kt` masih memuatkan banyak aliran UI dan koordinasi keadaan. Pecahkan secara berperingkat, satu aliran pada satu masa, supaya perubahan mudah disemak:

- `ui/search/`: input carian, cadangan dan pemilihan destinasi.
- `ui/routes/`: pratonton serta pemilihan laluan.
- `ui/navigation/`: skrin panduan, ketibaan dan kawalan pemanduan.
- `ui/reports/`: pemilihan kategori dan pengesahan laporan.
- `viewmodel/`: keadaan skrin serta tindakan yang memanggil repositori.

Komponen Compose patut menerima keadaan dan callback yang diperlukan. Kekalkan logik rangkaian, lokasi dan pengiraan dalam repositori atau lapisan domain, bukan di dalam fungsi paparan. Buat pemindahan kecil dan kekalkan tingkah laku supaya setiap perubahan boleh diperiksa secara berasingan.

## Keutamaan pengalaman pengguna

Aliran utama telefon ialah cari destinasi → pilih laluan → mula navigasi. Ciri sekunder seperti waktu solat, laporan, tetapan dan eksport perlu kekal ditemui tanpa mengambil ruang daripada kawalan pemanduan. Skrin Android Auto perlu terus mengutamakan maklumat ringkas dan tindakan yang sesuai untuk penggunaan ketika memandu.
