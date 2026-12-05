#!/usr/bin/env bash
# Membangun dan memasang aplikasi MasjidLink (tv atau admin) ke perangkat FISIK, lalu membukanya.
#
# Pemakaian:
#   ./run-device.sh tv                      # pasang :tv ke satu-satunya perangkat fisik yang terhubung
#   ./run-device.sh admin                   # pasang :admin ke satu-satunya perangkat fisik yang terhubung
#   ./run-device.sh tv 192.168.1.50         # sambung via Wi-Fi (port 5555) lalu pasang (cocok untuk Android TV)
#   ./run-device.sh tv 192.168.1.50:5555    # sama, dengan port eksplisit
#   ./run-device.sh admin R58M12ABCDE       # pilih perangkat berdasarkan serial (lihat: adb devices)
#   ./run-device.sh -l                      # tampilkan daftar perangkat fisik lalu keluar
#
# Catatan:
#   - Aktifkan Opsi Pengembang > Debug USB (atau Debug nirkabel / Debug jaringan di Android TV).
#   - Emulator diabaikan; untuk emulator pakai ./run-tv.sh.

set -euo pipefail

PROJECT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"

# --- Lokasi Android SDK: ANDROID_HOME, lalu local.properties ---
SDK="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}"
if [[ -z "$SDK" && -f "$PROJECT_DIR/local.properties" ]]; then
  SDK="$(grep '^sdk.dir=' "$PROJECT_DIR/local.properties" | cut -d= -f2-)"
fi
if [[ -z "$SDK" || ! -d "$SDK" ]]; then
  echo "Android SDK tidak ditemukan. Isi sdk.dir di local.properties atau set ANDROID_HOME." >&2
  exit 1
fi
ADB="$SDK/platform-tools/adb"
[[ -x "$ADB" ]] || { echo "adb tidak ada di $ADB" >&2; exit 1; }

usage() {
  sed -n '2,15p' "${BASH_SOURCE[0]}" | sed 's/^# \{0,1\}//'
}

# Daftar serial perangkat fisik yang siap (bukan emulator, status 'device').
physical_devices() {
  "$ADB" devices | awk 'NR>1 && $2=="device" && $1 !~ /^emulator-/ {print $1}'
}

# --- Opsi ---
while getopts "lh" opt; do
  case "$opt" in
    l)
      LIST="$(physical_devices)"
      if [[ -n "$LIST" ]]; then echo "$LIST"; else echo "Tidak ada perangkat fisik terhubung."; fi
      exit 0
      ;;
    h) usage; exit 0 ;;
    *) usage >&2; exit 1 ;;
  esac
done
shift $((OPTIND - 1))

# --- Target aplikasi ---
TARGET="${1:-}"
case "$TARGET" in
  tv)    MODULE="tv";    APP_ID="com.masjidlink.tv" ;;
  admin) MODULE="admin"; APP_ID="com.masjidlink.admin" ;;
  *)
    echo "Target wajib 'tv' atau 'admin'." >&2
    echo >&2
    usage >&2
    exit 1
    ;;
esac
DEVICE_ARG="${2:-}"

# --- Sambung via Wi-Fi bila argumen berupa alamat IP ---
SERIAL=""
if [[ -n "$DEVICE_ARG" ]]; then
  if [[ "$DEVICE_ARG" =~ ^[0-9]{1,3}(\.[0-9]{1,3}){3}(:[0-9]+)?$ ]]; then
    [[ "$DEVICE_ARG" == *:* ]] || DEVICE_ARG="$DEVICE_ARG:5555"
    echo "Menyambung ke $DEVICE_ARG ..."
    "$ADB" connect "$DEVICE_ARG" || true
  fi
  SERIAL="$DEVICE_ARG"
  if ! "$ADB" devices | awk 'NR>1 && $2=="device" {print $1}' | grep -qx "$SERIAL"; then
    echo "Perangkat '$SERIAL' tidak ditemukan atau belum siap. Cek 'adb devices'." >&2
    exit 1
  fi
else
  DEVICES="$(physical_devices)"
  COUNT="$(printf '%s' "$DEVICES" | grep -c . || true)"
  if [[ "$COUNT" -eq 0 ]]; then
    echo "Tidak ada perangkat fisik yang siap." >&2
    if "$ADB" devices | awk 'NR>1 && $2=="unauthorized"' | grep -q .; then
      echo "Ada perangkat 'unauthorized': buka layar perangkat dan setujui dialog 'Izinkan debug USB'." >&2
    else
      echo "Sambungkan lewat USB (Debug USB aktif), atau jalankan: ./run-device.sh $TARGET <ip-perangkat>" >&2
    fi
    exit 1
  elif [[ "$COUNT" -gt 1 ]]; then
    echo "Ada $COUNT perangkat fisik; pilih salah satu dengan serial:" >&2
    echo "$DEVICES" | sed 's/^/  /' >&2
    echo "Contoh: ./run-device.sh $TARGET <serial>" >&2
    exit 1
  fi
  SERIAL="$DEVICES"
fi

# ANDROID_SERIAL dipakai adb maupun Gradle (installDebug) agar hanya perangkat ini yang dituju.
export ANDROID_SERIAL="$SERIAL"

MODEL="$("$ADB" shell getprop ro.product.model 2>/dev/null | tr -d '\r' || true)"
SDK_INT="$("$ADB" shell getprop ro.build.version.sdk 2>/dev/null | tr -d '\r' || true)"
echo "Perangkat: $SERIAL (${MODEL:-?}, API ${SDK_INT:-?})"

# --- Build dan pasang ---
echo "Membangun dan memasang :$MODULE ..."
(cd "$PROJECT_DIR" && ./gradlew ":$MODULE:installDebug")

# --- Buka aplikasi (coba launcher TV, lalu launcher biasa) ---
echo "Membuka $APP_ID ..."
"$ADB" shell monkey -p "$APP_ID" -c android.intent.category.LEANBACK_LAUNCHER 1 >/dev/null 2>&1 \
  || "$ADB" shell monkey -p "$APP_ID" -c android.intent.category.LAUNCHER 1 >/dev/null 2>&1 \
  || echo "Gagal membuka otomatis; buka aplikasi 'MasjidLink' dari layar perangkat."

echo "Selesai. Log aplikasi:  $ADB -s $SERIAL logcat --pid=\$($ADB -s $SERIAL shell pidof $APP_ID)"
