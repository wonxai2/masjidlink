package com.masjidlink.admin.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp

/** Tinggi minimum tombol: besar agar mudah diketuk pengurus awam. */
private val TINGGI_TOMBOL = 56.dp

@Composable
fun TombolBesar(teks: String, onClick: () -> Unit, modifier: Modifier = Modifier, aktif: Boolean = true) {
    Button(
        onClick = onClick,
        enabled = aktif,
        shape = MaterialTheme.shapes.medium,
        colors = ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            disabledContainerColor = MaterialTheme.colorScheme.surfaceVariant,
            disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        ),
        modifier = modifier.fillMaxWidth().heightIn(min = TINGGI_TOMBOL),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
    ) { Text(teks, style = MaterialTheme.typography.titleMedium) }
}

@Composable
fun TombolSekunder(teks: String, onClick: () -> Unit, modifier: Modifier = Modifier, aktif: Boolean = true) {
    OutlinedButton(
        onClick = onClick,
        enabled = aktif,
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(
            1.5.dp,
            if (aktif) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
        ),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.primary),
        modifier = modifier.fillMaxWidth().heightIn(min = TINGGI_TOMBOL),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
    ) { Text(teks, style = MaterialTheme.typography.titleMedium) }
}

@Composable
fun TombolBahaya(teks: String, onClick: () -> Unit, modifier: Modifier = Modifier, aktif: Boolean = true) {
    Button(
        onClick = onClick,
        enabled = aktif,
        shape = MaterialTheme.shapes.medium,
        modifier = modifier.heightIn(min = TINGGI_TOMBOL),
        colors = ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.error,
            contentColor = MaterialTheme.colorScheme.onError,
        ),
    ) { Text(teks, style = MaterialTheme.typography.titleMedium) }
}

@Composable
fun KolomIsian(
    nilai: String,
    onUbah: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    keyboard: KeyboardType = KeyboardType.Text,
    tampilTeks: VisualTransformation = VisualTransformation.None,
    petunjuk: String? = null,
) {
    OutlinedTextField(
        value = nilai,
        onValueChange = onUbah,
        label = { Text(label) },
        supportingText = petunjuk?.let { { Text(it) } },
        singleLine = true,
        shape = MaterialTheme.shapes.medium,
        keyboardOptions = KeyboardOptions(keyboardType = keyboard),
        visualTransformation = tampilTeks,
        textStyle = MaterialTheme.typography.bodyLarge,
        modifier = modifier.fillMaxWidth(),
    )
}

/** Kolom sandi dengan tombol Lihat/Sembunyikan. */
@Composable
fun KolomSandi(nilai: String, onUbah: (String) -> Unit, modifier: Modifier = Modifier) {
    var lihat by remember { mutableStateOf(false) }
    Column(modifier) {
        KolomIsian(
            nilai = nilai, onUbah = onUbah, label = "Sandi", keyboard = KeyboardType.Password,
            tampilTeks = if (lihat) VisualTransformation.None else PasswordVisualTransformation(),
            petunjuk = "Minimal 6 karakter",
        )
        TextButton(onClick = { lihat = !lihat }) { Text(if (lihat) "Sembunyikan sandi" else "Lihat sandi") }
    }
}

/** Banner pesan galat (merah) atau info (hijau). Tidak tampil bila keduanya null. */
@Composable
fun BannerPesan(galat: String?, info: String?, onTutup: () -> Unit) {
    val pesan = galat ?: info ?: return
    val warna = if (galat != null) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.primaryContainer
    val warnaTeks = if (galat != null) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onPrimaryContainer
    val warnaAksen = if (galat != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
    Card(
        colors = CardDefaults.cardColors(containerColor = warna),
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(Modifier.height(IntrinsicSize.Min)) {
            Box(Modifier.width(6.dp).fillMaxHeight().background(warnaAksen))
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(pesan, color = warnaTeks, style = MaterialTheme.typography.bodyLarge)
                TextButton(onClick = onTutup) { Text("Tutup", color = warnaTeks) }
            }
        }
    }
}

@Composable
fun Halaman(judul: String, modifier: Modifier = Modifier, isi: @Composable () -> Unit) {
    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text(judul, style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.primary)
        isi()
    }
}
