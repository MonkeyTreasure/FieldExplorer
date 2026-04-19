# Field Explorer Android

Project ini adalah implementasi Android native Kotlin + Jetpack Compose untuk desain `Field Explorer`.

## Fitur V1
- Homepage dengan MapLibre, default tampilan satelit, marker status `OPEN`, `PROGRESS`, `CLOSE`, dan titik biru lokasi user
- Form tambah laporan dengan 4 slot foto, kamera/galeri, tanggal otomatis, dan koordinat GPS terakhir
- Rekap temuan dengan filter status dan update status cepat
- Settings untuk upload dataset placeholder, export ZIP (`.md` + foto), import ZIP, dan dark mode
- Seed dummy data otomatis ke Room pada first launch

## Setup
1. Buka project ini di Android Studio terbaru.
2. Gunakan JDK 17 atau yang dibundel Android Studio.
3. Project ini sudah disetel ke Android SDK lokal `C:\Users\REDMonkey\AppData\Local\Android\Sdk` lewat `local.properties`.
4. Compile/target SDK disetel ke API 35 agar cocok dengan SDK stabil yang sudah terpasang.
5. Sync Gradle lalu jalankan ke device Android.

## Catatan
- Integrasi peta saat ini menggunakan MapLibre dengan style satelit berbasis raster online dan style jalan OpenFreeMap, jadi perangkat tetap memerlukan koneksi internet untuk memuat tile peta.
- Dataset upload pada V1 baru menyimpan file dan metadata; parsing shapefile/GeoJSON belum diaktifkan.
