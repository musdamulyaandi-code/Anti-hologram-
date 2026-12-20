# Ideal Day (APK)

Aplikasi rutinitas harian. Datanya disimpan di HP (localStorage), tidak di server.

- Sumber web: `www/index.html`
- Kode native notifikasi & alarm: `native/java` (plugin `IdealNotif`), dipasang ke proyek Android oleh `scripts/patch-android.mjs` saat build.
- Build APK: workflow `.github/workflows/idealday-apk.yml` (jalan otomatis saat folder ini berubah, atau manual lewat tab Actions). Rilis hanya dibuat dari branch `main`.
- Hasil APK: halaman Releases repo ini, nama `IdealDay-idealday-v<VERSION>.<nomor-build>.apk`.
- `signing/debug.keystore` dipakai supaya setiap APK ditandatangani kunci yang sama, sehingga bisa dipasang di atas versi sebelumnya.

## Notifikasi & alarm

- Aplikasi menghitung jadwal 10 hari ke depan (langkah mulai, jeda, jam tidur) dan mengirimnya ke native.
- Satu kartu di panel notifikasi menunjukkan langkah sekarang, berikutnya, dan yang belum ditandai. Tombol ✓ di kartu menandai langkah tanpa membuka aplikasi.
- Tiap langkah bisa diatur: Bunyi, Diam, atau Alarm (berdering, layar penuh, Tunda 5 menit).
- Jadwal dipasang ulang otomatis setelah HP menyala ulang atau aplikasi diperbarui.
