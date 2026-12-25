# Lempar Teks

Aplikasi Android sederhana dan sangat ringan untuk melempar teks ke tujuan
yang ditentukan sendiri oleh user melalui Custom Action.

- Nama aplikasi: **Lempar Teks**
- Application ID: `com.lemparteks.app`
- Dua halaman saja: **Dashboard** dan **Pengaturan** (ikon gear)
- UI Mono Kotak: hitam-putih, monospace, sudut kotak
- Action bawaan hanya **Google**. Marketplace dan tujuan lain ditambah
  sendiri oleh user sebagai Custom Action.
- Lokal sepenuhnya: tanpa akun, tanpa server, tanpa izin khusus,
  tanpa akses internet dari aplikasinya sendiri.
- Target APK rilis di bawah 2 MB.

Spesifikasi lengkap ada di [`docs/SPESIFIKASI.md`](docs/SPESIFIKASI.md).

## Cara pakai

1. Ketik atau tempel teks di Dashboard, atau bagikan teks dari aplikasi
   lain lewat Sharesheet / menu seleksi teks.
2. Tekan **GO**.
3. Pilih Action tujuan. Lempar Teks mengganti placeholder pada template
   lalu membuka URL/deep link-nya.

Contoh template Custom Action:

```text
Google     https://www.google.com/search?q={encoded}
Shopee     https://shopee.co.id/search?keyword={encoded}
Tokopedia  https://www.tokopedia.com/search?st=product&q={encoded}
Lazada     https://www.lazada.co.id/catalog/?q={encoded}
Deep link  contohapp://search?q={encoded}
```

Placeholder yang tersedia: `{query}`, `{encoded}`, `{slug}`,
`{lowercase}`, `{uppercase}`, `{firstword}`. Gunakan `{encoded}` untuk
kata pencarian supaya karakter seperti `&`, `?`, `#`, dan spasi aman.

Skema berbahaya seperti `intent://`, `file://`, `content://`, dan
`javascript:` diblokir. Deep link skema custom tetap berfungsi, dengan
konfirmasi sekali per Action.

## Build dengan GitHub CI

Setiap push ke branch `main` menjalankan workflow
[`.github/workflows/build.yml`](.github/workflows/build.yml):

```text
push ke main -> unit test -> assembleDebug + assembleRelease -> artifact APK
```

Download hasilnya dari tab **Actions** di GitHub, bagian **Artifacts**:
`lemparteks-debug-apk` untuk langsung diinstall dan dicoba, dan
`lemparteks-release-unsigned-apk` untuk memeriksa ukuran hasil minify.

## Build lokal

Butuh JDK 17, Android SDK 35, dan Gradle 8.9.

```bash
gradle testDebugUnitTest assembleDebug
```

Repository ini tidak menyertakan Gradle Wrapper. Jika ingin memakainya,
jalankan `gradle wrapper --gradle-version 8.9` sekali, lalu gunakan
`./gradlew` seperti biasa. Di Android Studio, cukup buka folder ini
sebagai project.

## Teknologi

- Kotlin, single-activity, Android Views bawaan framework
- Tanpa Jetpack Compose, Material Components, AppCompat, atau library
  pihak ketiga
- SQLite bawaan Android untuk Action, SharedPreferences untuk pengaturan
- minSdk 26, targetSdk 35
