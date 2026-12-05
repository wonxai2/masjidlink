package com.masjidlink.core.data

import com.google.firebase.auth.FirebaseAuth
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.tasks.await

@Singleton
class AuthRepository @Inject constructor(private val auth: FirebaseAuth) {
    /** UID pengguna aktif, null bila belum masuk. */
    val uid: Flow<String?> = callbackFlow {
        val listener = FirebaseAuth.AuthStateListener { trySend(it.currentUser?.uid) }
        auth.addAuthStateListener(listener)
        awaitClose { auth.removeAuthStateListener(listener) }
    }.distinctUntilChanged()

    suspend fun masukAnonim(): String =
        auth.currentUser?.uid ?: requireNotNull(auth.signInAnonymously().await().user).uid

    suspend fun masuk(email: String, sandi: String) {
        auth.signInWithEmailAndPassword(email.trim(), sandi).await()
    }

    suspend fun masukDenganGoogle(idToken: String) {
        val credential = com.google.firebase.auth.GoogleAuthProvider.getCredential(idToken, null)
        auth.signInWithCredential(credential).await()
    }

    suspend fun daftar(email: String, sandi: String) {
        auth.createUserWithEmailAndPassword(email.trim(), sandi).await()
    }

    /** Pengguna aktif beserta email dan status verifikasinya; null bila belum masuk. */
    val pengguna: Flow<Pengguna?> = callbackFlow {
        val listener = FirebaseAuth.AuthStateListener { trySend(it.currentUser?.keePengguna()) }
        auth.addAuthStateListener(listener)
        awaitClose { auth.removeAuthStateListener(listener) }
    }.distinctUntilChanged()

    fun penggunaSaatIni(): Pengguna? = auth.currentUser?.keePengguna()

    suspend fun kirimVerifikasiEmail() {
        requireNotNull(auth.currentUser) { "Belum masuk" }.sendEmailVerification().await()
    }

    /** Memuat ulang akun dan token agar status verifikasi terbaru ikut terbaca oleh Security Rules. */
    suspend fun muatUlang(): Pengguna? {
        val user = auth.currentUser ?: return null
        user.reload().await()
        user.getIdToken(true).await()
        return auth.currentUser?.keePengguna()
    }

    suspend fun kirimResetSandi(email: String) {
        auth.sendPasswordResetEmail(email.trim()).await()
    }

    fun keluar() = auth.signOut()
}

/** Data akun yang dipakai UI; [emailTerverifikasi] wajib untuk menerima undangan pengurus. */
data class Pengguna(
    val uid: String,
    val email: String,
    val nama: String,
    val emailTerverifikasi: Boolean,
)

private fun com.google.firebase.auth.FirebaseUser.keePengguna() = Pengguna(
    uid = uid,
    email = email.orEmpty().lowercase(),
    nama = displayName.orEmpty().ifBlank { email.orEmpty().substringBefore('@') },
    emailTerverifikasi = isEmailVerified,
)
