const { onDocumentWritten } = require("firebase-functions/v2/firestore");
const logger = require("firebase-functions/logger");
const { initializeApp } = require("firebase-admin/app");
const { getMessaging } = require("firebase-admin/messaging");

initializeApp();

/**
 * Saat superadmin menyimpan app_config/admin_update, kirim push FCM (pesan data) ke topic "admin_update".
 * Aplikasi admin (AdminMessagingService) yang menampilkan notifikasinya dan membandingkan versionCode.
 */
exports.kirimNotifikasiUpdateAdmin = onDocumentWritten(
  { document: "app_config/admin_update", region: "asia-southeast2" },
  async (event) => {
    const after = event.data && event.data.after;
    if (!after || !after.exists) return; // dokumen dihapus: tidak ada yang dikirim

    const d = after.data();
    const versionCode = Number(d.versionCode);
    if (!d.linkDrive || !Number.isInteger(versionCode) || versionCode < 1) return;

    // Hindari kirim ulang bila versionCode tidak berubah (mis. hanya catatan diedit).
    const before = event.data.before;
    if (before && before.exists && Number(before.data().versionCode) === versionCode) return;

    const message = {
      topic: "admin_update",
      data: {
        type: "admin_update",
        versionCode: String(versionCode),
        versionName: String(d.versionName || ""),
        catatan: String(d.catatan || ""),
      },
      android: { priority: "high", ttl: 24 * 60 * 60 * 1000 },
    };

    const id = await getMessaging().send(message);
    logger.info("Push update admin terkirim", { id, versionCode });
  }
);
