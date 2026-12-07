package com.masjidlink.admin.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.masjidlink.admin.ui.LoginViewModel.UiState

@Composable
fun LoginScreen(
    state: UiState,
    onMasuk: (String, String) -> Unit,
    onDaftar: (String, String) -> Unit,
    onGoogle: () -> Unit,
    onResetSandi: (String) -> Unit,
    onTutupPesan: () -> Unit,
) {
    var email by remember { mutableStateOf("") }
    var sandi by remember { mutableStateOf("") }
    val sibuk = state is UiState.Sibuk

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterVertically),
    ) {
        Text(
            "MasjidLink Admin", style = MaterialTheme.typography.headlineLarge,
            color = MaterialTheme.colorScheme.primary, textAlign = TextAlign.Center,
        )
        Text(
            "Masuk untuk mengelola jadwal sholat dan pengumuman masjid.",
            style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(4.dp))

        KolomIsian(email, { email = it.trim() }, "Email", keyboard = KeyboardType.Email, petunjuk = "Contoh: pengurus@gmail.com")
        KolomSandi(sandi, { sandi = it })

        when (state) {
            is UiState.Galat -> BannerPesan(state.pesan, null, onTutupPesan)
            is UiState.Info -> BannerPesan(null, state.pesan, onTutupPesan)
            else -> Unit
        }

        if (sibuk) {
            CircularProgressIndicator()
            Text((state as UiState.Sibuk).keterangan, style = MaterialTheme.typography.bodyLarge)
        }

        TombolBesar("Masuk", { onMasuk(email, sandi) }, aktif = !sibuk)
        TombolSekunder("Daftar akun baru", { onDaftar(email, sandi) }, aktif = !sibuk)
        TextButton(onClick = { onResetSandi(email) }, enabled = !sibuk) { Text("Lupa sandi?") }

        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.weight(1f).height(1.dp).background(MaterialTheme.colorScheme.outlineVariant))
            Text("ATAU", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Box(Modifier.weight(1f).height(1.dp).background(MaterialTheme.colorScheme.outlineVariant))
        }
        TombolSekunder("Masuk dengan Google", onGoogle, aktif = !sibuk)
    }
}

/** Layar untuk akun email yang belum terverifikasi; verifikasi wajib agar bisa menerima undangan pengurus. */
@Composable
fun VerifikasiEmailScreen(
    email: String,
    state: UiState,
    onKirimUlang: () -> Unit,
    onSudahVerifikasi: () -> Unit,
    onKeluar: () -> Unit,
    onTutupPesan: () -> Unit,
) {
    Halaman("Verifikasi Email", Modifier.fillMaxSize()) {
        Text(
            "Kami mengirim tautan ke $email. Buka email Anda, ketuk tautannya, lalu kembali ke sini.",
            style = MaterialTheme.typography.bodyLarge,
        )
        Text("Periksa juga folder Spam bila email tidak terlihat.", style = MaterialTheme.typography.bodyMedium)
        when (state) {
            is UiState.Galat -> BannerPesan(state.pesan, null, onTutupPesan)
            is UiState.Info -> BannerPesan(null, state.pesan, onTutupPesan)
            else -> Unit
        }
        val sibuk = state is UiState.Sibuk
        TombolBesar("Saya sudah verifikasi", onSudahVerifikasi, aktif = !sibuk)
        TombolSekunder("Kirim ulang email", onKirimUlang, aktif = !sibuk)
        TextButton(onClick = onKeluar) { Text("Keluar") }
    }
}
