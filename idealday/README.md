# Ideal Day (APK)

Aplikasi rutinitas harian. Datanya disimpan di HP (localStorage), tidak di server.

- Sumber web: `www/index.html`
- Build APK: workflow `.github/workflows/idealday-apk.yml` (jalan otomatis saat folder ini berubah, atau manual lewat tab Actions).
- Hasil APK: halaman Releases repo ini, nama `IdealDay-idealday-v1.0.N.apk`.
- `signing/debug.keystore` dipakai supaya setiap APK ditandatangani kunci yang sama, sehingga bisa dipasang di atas versi sebelumnya.
