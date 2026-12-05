package com.masjidlink.admin.ui

import com.google.firebase.FirebaseNetworkException
import com.google.firebase.FirebaseTooManyRequestsException
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseAuthWeakPasswordException
import com.google.firebase.firestore.FirebaseFirestoreException

/** Mengubah galat Firebase menjadi kalimat Bahasa Indonesia yang bisa dipahami pengurus awam. */
object PesanGalat {

    fun dari(e: Throwable, cadangan: String): String = when (e) {
        is FirebaseNetworkException ->
            "Tidak ada koneksi internet. Periksa WiFi atau kuota, lalu coba lagi."
        is FirebaseTooManyRequestsException ->
            "Terlalu banyak percobaan. Tunggu beberapa menit, lalu coba lagi."
        is FirebaseAuthWeakPasswordException ->
            "Sandi terlalu lemah. Gunakan minimal 6 karakter."
        is FirebaseAuthUserCollisionException ->
            "Email ini sudah terdaftar. Silakan tekan Masuk, bukan Daftar."
        is FirebaseAuthInvalidUserException ->
            "Akun dengan email ini tidak ditemukan. Periksa email atau tekan Daftar."
        is FirebaseAuthInvalidCredentialsException ->
            "Email atau sandi salah. Periksa lagi dan coba kembali."
        is FirebaseFirestoreException -> when (e.code) {
            FirebaseFirestoreException.Code.PERMISSION_DENIED ->
                "Anda tidak memiliki izin untuk melakukan ini. Hubungi pengurus utama masjid."
            FirebaseFirestoreException.Code.UNAVAILABLE ->
                "Server tidak dapat dihubungi. Periksa internet Anda, lalu coba lagi."
            FirebaseFirestoreException.Code.NOT_FOUND ->
                "Data tidak ditemukan. Mungkin sudah dihapus."
            else -> cadangan
        }
        else -> cadangan
    }

    private val POLA_EMAIL = Regex("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$")

    fun emailValid(email: String) = POLA_EMAIL.matches(email.trim())

    /** Mengembalikan pesan galat bila isian email/sandi tidak layak, atau null bila boleh dilanjutkan. */
    fun periksaLogin(email: String, sandi: String, perluSandi: Boolean = true): String? = when {
        email.isBlank() -> "Email belum diisi."
        !emailValid(email) -> "Format email salah. Contoh: nama@gmail.com"
        perluSandi && sandi.isBlank() -> "Sandi belum diisi."
        perluSandi && sandi.length < 6 -> "Sandi minimal 6 karakter."
        else -> null
    }

    /** Memeriksa isian profil masjid; null bila semua benar. */
    fun periksaProfil(nama: String, lat: Double?, lng: Double?): String? = when {
        nama.isBlank() -> "Nama masjid belum diisi."
        lat == null || lng == null -> "Koordinat belum lengkap. Isi lintang dan bujur, atau tekan Gunakan Lokasi Saya."
        lat !in -90.0..90.0 -> "Lintang harus antara -90 dan 90. Contoh Bandung: -6.9175"
        lng !in -180.0..180.0 -> "Bujur harus antara -180 dan 180. Contoh Bandung: 107.6191"
        else -> null
    }
}
