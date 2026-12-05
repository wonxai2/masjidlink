# Checklist Uji Manual — MasjidLink TV (Tahap 2 & Tahap 3)

Dokumen ini digunakan untuk verifikasi manual sebelum konfirmasi pengguna.
Setiap item harus dicentang setelah diuji pada perangkat Android TV/emulator TV.

## 1. Firebase Auth — Login Anonim

- [ ] Aplikasi TV berhasil login anonim saat pertama kali dibuka (tanpa google-services.json tetap dapat build, tapi menampilkan petunjuk setup)
- [ ] `uid` perangkat dihasilkan dan konsisten setelah restart aplikasi
- [ ] Error ditangani dengan baik jika Firebase tidak tersedia (tampilkan `SetupFirebaseScreen`)

## 2. Pairing QR — Token Kedaluwarsa & Perangkat LAN

- [ ] QR code ditampilkan pada `LayarPairing` dengan `deviceUid` yang valid
- [ ] Nama layanan NSD ditampilkan sebagai `masjidlink-<deviceUid>` (tipe `_masjidlink._tcp`)
- [ ] Token pairing sekali pakai: setelah digunakan, tidak dapat digunakan lagi
- [ ] Token kedaluwarsa setelah 10 menit (`MASA_BERLAKU`)
- [ ] Setelah token kedaluwarsa, aplikasi pengurus tidak dapat memverifikasi token tersebut
- [ ] Tombol "Mulai Server Media" memulai foreground service dan memunculkan layanan NSD
- [ ] Pairing melalui aplikasi pengurus berhasil: scan QR → verifikasi token → daftar perangkat ke Firestore

## 3. Config & Announcements Realtime (Firestore)

- [ ] `DisplayConfig` dimuat dari Firestore dan diterapkan (tema, koreksi jadwal, durasi sholat, jeda iqomah)
- [ ] `Announcement` ditampilkan secara realtime saat data berubah di Firestore
- [ ] Pengumuman yang tidak aktif pada waktu tertentu disembunyikan (`aktifPada(now)`)
- [ ] Perubahan data di Firestore ditangkap tanpa restart aplikasi (realtime listener)

## 4. lastSeenAt — Laporan Tiap 6 Jam

- [ ] Perangkat melaporkan keberadaan ke Firestore paling sering tiap 6 jam (`detakPerangkat`)
- [ ] Data yang dilaporkan: `uid`, `model`, `ruang penyimpanan tersedia`, `versi aplikasi`
- [ ] Laporan tidak terlalu sering (minimal interval 6 jam)

## 5. Offline Cache

- [ ] Saat offline, aplikasi menampilkan data cache terakhir dari Firestore
- [ ] Saat online kembali, data disinkronkan secara otomatis
- [ ] Error ditampilkan dengan jelas jika tidak ada cache dan tidak ada koneksi

## 6. Server HTTP Ktor — Foreground Service + NSD

- [ ] Foreground service berjalan dengan notifikasi yang terlihat saat media server aktif
- [ ] Channel notifikasi `masjidlink_media_server` dibuat dengan `IMPORTANCE_LOW`
- [ ] Service diumumkan lewat NSD di jaringan lokal (detektabel oleh aplikasi pengurus)
- [ ] Port server ditetapkan secara dinamis (`ServerSocket(0)`)
- [ ] Service dapat dimatikan (`hentikanServerMedia`) dan pairing dihentikan

## 7. Endpoint Server HTTP (raw socket, diakhiri `\r\n`)

### PAIR
- [ ] `PAIR <token>` berhasil memverifikasi token pairing sekali pakai
- [ ] Token yang salah atau kedaluwarsa ditolak
- [ ] Token yang sudah digunakan tidak dapat digunakan lagi

### Semua endpoint selain PAIR
- [ ] Autentikasi wajib (token aktif diperlukan untuk UPLOAD, LIST, DELETE, SPACE)
- [ ] Tanpa token aktif, endpoint ditolak

### UPLOAD
- [ ] `UPLOAD <mediaId> <fileName> <size> <sha256> <type>` menerima file bertahap
- [ ] File disimpan di `getExternalFilesDir()/media/`
- [ ] Verifikasi SHA-256 cocok sebelum menyimpan file
- [ ] Jika SHA-256 tidak cocok, upload ditolak

### LIST
- [ ] `LIST` mengembalikan daftar media yang tersimpan
- [ ] Setiap item berisi `mediaId`, `fileName`, `size`, `type`

### DELETE
- [ ] `DELETE <mediaId>` menghapus file media dari penyimpanan
- [ ] Media yang tidak ada ditangani dengan baik

### SPACE
- [ ] `SPACE` mengembalikan sisa ruang penyimpanan tersedia

## 8. Keamanan File

- [ ] Path traversal dicegah (tidak ada `../` dalam nama file)
- [ ] Ukuran file dibatasi (tidak melebihi kuota yang ditetapkan)
- [ ] Tipe file yang diizinkan hanya gambar dan video sesuai `TipeMedia`
- [ ] File disimpan di `getExternalFilesDir()` (tidak perlu izin penyimpanan eksternal)

## 9. Pemutaran Media — Coil & ExoPlayer

### Gambar (Coil)
- [ ] Gambar dimuat menggunakan `rememberImagePainter` dari Coil
- [ ] Gambar besar dikecilkan untuk hemat memori
- [ ] Gambar ditampilkan dengan `ContentScale.Fit`

### Video (ExoPlayer)
- [ ] Video dimuat menggunakan `ExoPlayer` dari file lokal
- <|constraint|>Video diputar ulang (`REPEAT_MODE_ONE`) dengan volume 0
- [ ] Video siap memutar saat slide ditampilkan (`prepare()` dan `playWhenReady = true`)
- [ ] Player dilepaskan (`release()`) saat slide berubah atau Composable dihapus

## 10. Slideshow & Fase Sholat

- [ ] Slideshow menampilkan pengumuman dan media sesuai jadwal
- [ ] Setiap slide ditampilkan selama durasi yang ditetapkan (`detik`)
- [ ] Slideshow BERHENTI saat fase `Adzan` (tampilkan hanya informasi adzan)
- [ ] Slideshow BERHENTI saat fase `Iqomah` (tampilkan hanya informasi iqomah)
- [ ] Slideshow BERHENTI saat fase `Sholat` (layar gelap, pesan "Sholat sedang berlangsung")
- [ ] Slideshow KEMBALI berjalan saat kembali ke fase `Normal` atau `Menjelang`
- [ ] Pola geser piksel (burn-in protection) diterapkan tiap 5 menit

## 11. Hapus Media Kedaluwarsa

- [ ] Media yang tidak ada dalam daftar aktif dihapus setelah 7 hari
- [ ] File yang ukurannya tidak cocok dengan metadata dihapus
- [ ] Hash SHA-256 diverifikasi sebelum media dianggap valid

## 12. Izin & targetSdk 36

- [ ] Izin jaringan lokal diminta sesuai targetSdk 36
- [ ] Izin foreground service (`FOREGROUND_SERVICE_MEDIA_PLAYBACK` atau `DATA_SYNC`) terdeklarasi
- [ ] Aplikasi berjalan dengan baik pada Android TV dengan targetSdk 36
- [ ] Orientasi landscape diterapkan untuk TV

## 13. Integritas Keseluruhan

- [ ] Build `:tv:compileDebugKotlin` berhasil tanpa error
- [ ] Unit test `FaseLayarTest` semua lulus (6 tes: Normal, Menjelang, Adzan, Iqomah, Sholat, kembali ke Normal)
- [ ] Tidak ada crash saat navigasi antar layar (Pairing → Utama → Terima → Pengaturan)
- [ ] Aplikasi dapat di-install dan dijalankan pada Android TV/emulator TV

---

**Tanggal uji:** ______________  
**Penguji:** ______________  
**Versi aplikasi:** ______________  
**Perangkat:** ______________  
**Catatan:** ______________
