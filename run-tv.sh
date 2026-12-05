#!/usr/bin/env bash
# Menjalankan emulator Android, membangun dan memasang aplikasi TV MasjidLink, lalu membukanya.
#
# Pemakaian:
#   ./run-tv.sh                 # pilih AVD otomatis (utamakan yang namanya mengandung "TV")
#   ./run-tv.sh NamaAVD         # pakai AVD tertentu
#   ./run-tv.sh -w [NamaAVD]    # hapus data emulator dulu (cold start bersih)
#   ./run-tv.sh -l              # tampilkan daftar AVD lalu keluar

set -euo pipefail

PROJECT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
APP_ID="com.masjidlink.tv"
LOG_EMULATOR="/tmp/run-tv-emulator.log"

# --- Lokasi Android SDK: ANDROID_HOME, lalu local.properties ---
SDK="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}"
if [[ -z "$SDK" && -f "$PROJECT_DIR/local.properties" ]]; then
  SDK="$(grep '^sdk.dir=' "$PROJECT_DIR/local.properties" | cut -d= -f2-)"
fi
if [[ -z "$SDK" || ! -d "$SDK" ]]; then
  echo "Android SDK tidak ditemukan. Isi sdk.dir di local.properties atau set ANDROID_HOME." >&2
  exit 1
fi
EMULATOR="$SDK/emulator/emulator"
ADB="$SDK/platform-tools/adb"
[[ -x "$EMULATOR" ]] || { echo "emulator tidak ada di $EMULATOR" >&2; exit 1; }
[[ -x "$ADB" ]] || { echo "adb tidak ada di $ADB" >&2; exit 1; }

# --- Opsi ---
WIPE=0
while getopts "wl" opt; do
  case "$opt" in
    w) WIPE=1 ;;
    l) "$EMULATOR" -list-avds 2>/dev/null | grep -v -E '^(INFO|WARNING|ERROR)'; exit 0 ;;
    *) exit 1 ;;
  esac
done
shift $((OPTIND - 1))

# --- Pilih AVD ---
AVD="${1:-}"
if [[ -z "$AVD" ]]; then
  AVDS="$("$EMULATOR" -list-avds 2>/dev/null | grep -v -E '^(INFO|WARNING|ERROR)' || true)"
  [[ -n "$AVDS" ]] || { echo "Belum ada AVD. Buat di Android Studio: Device Manager > Create Device > TV." >&2; exit 1; }
  AVD="$(echo "$AVDS" | grep -i 'tv' | head -n1 || true)"
  if [[ -z "$AVD" ]]; then
    AVD="$(echo "$AVDS" | head -n1)"
    echo "Peringatan: tidak ada AVD TV, memakai '$AVD' (bukan perangkat TV)."
  fi
fi

# --- Jalankan emulator bila belum ada yang aktif ---
if "$ADB" devices | grep -q '^emulator-.*device$'; then
  echo "Emulator sudah berjalan, dipakai ulang."
else
  echo "Menjalankan emulator '$AVD' (log: $LOG_EMULATOR)..."
  ARGS=(-avd "$AVD" -netdelay none -netspeed full)
  [[ "$WIPE" == 1 ]] && ARGS+=(-wipe-data)
  nohup "$EMULATOR" "${ARGS[@]}" >"$LOG_EMULATOR" 2>&1 &
  disown
fi

# --- Tunggu sampai boot selesai ---
"$ADB" wait-for-device
echo -n "Menunggu boot selesai"
for _ in $(seq 1 120); do
  [[ "$("$ADB" shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" == "1" ]] && break
  echo -n "."
  sleep 2
done
echo
if [[ "$("$ADB" shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" != "1" ]]; then
  echo "Emulator belum selesai boot setelah 4 menit. Lihat $LOG_EMULATOR" >&2
  exit 1
fi

# --- Build dan pasang aplikasi TV ---
echo "Membangun dan memasang :tv ..."
(cd "$PROJECT_DIR" && ./gradlew :tv:installDebug)

# --- Buka aplikasi (coba launcher TV, lalu launcher biasa) ---
echo "Membuka $APP_ID ..."
"$ADB" shell monkey -p "$APP_ID" -c android.intent.category.LEANBACK_LAUNCHER 1 >/dev/null 2>&1 \
  || "$ADB" shell monkey -p "$APP_ID" -c android.intent.category.LAUNCHER 1 >/dev/null 2>&1 \
  || echo "Gagal membuka otomatis; buka aplikasi 'MasjidLink' dari layar emulator."

echo "Selesai. Log aplikasi:  $ADB logcat --pid=\$($ADB shell pidof $APP_ID)"
