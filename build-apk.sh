#!/usr/bin/env bash
# Membangun APK aplikasi MasjidLink (TV atau Admin) lalu menyalinnya ke build/apk/.
#
# Pemakaian:
#   ./build-apk.sh tv            # APK debug TV (bisa langsung dipasang)
#   ./build-apk.sh admin         # APK debug Admin
#   ./build-apk.sh -r tv         # APK release TV (belum ditandatangani bila signingConfig belum diset)
#   ./build-apk.sh -c admin      # clean dulu sebelum build
#   ./build-apk.sh -h            # bantuan

set -euo pipefail

PROJECT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
OUT_DIR="$PROJECT_DIR/build/apk"

usage() {
  sed -n '2,9p' "${BASH_SOURCE[0]}" | sed 's/^# \{0,1\}//'
}

# --- Opsi ---
VARIANT="debug"
CLEAN=0
while getopts "rch" opt; do
  case "$opt" in
    r) VARIANT="release" ;;
    c) CLEAN=1 ;;
    h) usage; exit 0 ;;
    *) usage >&2; exit 1 ;;
  esac
done
shift $((OPTIND - 1))

# --- Modul target ---
MODULE="${1:-}"
case "$MODULE" in
  tv|admin) ;;
  "") echo "Modul belum dipilih. Pakai: ./build-apk.sh tv|admin" >&2; usage >&2; exit 1 ;;
  *) echo "Modul tidak dikenal: '$MODULE'. Pilih 'tv' atau 'admin'." >&2; exit 1 ;;
esac

if [[ "$VARIANT" == "release" ]]; then
  TASK=":$MODULE:assembleRelease"
else
  TASK=":$MODULE:assembleDebug"
fi

# --- Build ---
cd "$PROJECT_DIR"
if [[ "$CLEAN" == 1 ]]; then
  echo "Membersihkan :$MODULE ..."
  ./gradlew ":$MODULE:clean"
fi
echo "Membangun APK $VARIANT untuk '$MODULE' ($TASK) ..."
./gradlew "$TASK"

# --- Cari APK hasil build (terbaru) ---
APK_SRC="$(find "$PROJECT_DIR/$MODULE/build/outputs/apk/$VARIANT" -name '*.apk' -print0 2>/dev/null \
  | xargs -0 ls -t 2>/dev/null | head -n1 || true)"
if [[ -z "$APK_SRC" || ! -f "$APK_SRC" ]]; then
  echo "APK tidak ditemukan di $MODULE/build/outputs/apk/$VARIANT" >&2
  exit 1
fi

# --- Salin dengan nama yang jelas: masjidlink-<modul>-<versionName>-vc<versionCode>-<varian>.apk ---
GRADLE_FILE="$PROJECT_DIR/$MODULE/build.gradle.kts"
VERSION="$(grep -E '^[[:space:]]*versionName[[:space:]]*=' "$GRADLE_FILE" | head -n1 | sed -E 's/.*"([^"]+)".*/\1/')"
VERSION="${VERSION:-unknown}"
VERSION_CODE="$(grep -E '^[[:space:]]*versionCode[[:space:]]*=' "$GRADLE_FILE" | head -n1 | sed -E 's/[^0-9]*([0-9]+).*/\1/')"
VERSION_CODE="${VERSION_CODE:-0}"
SUFFIX="$VARIANT"
[[ "$APK_SRC" == *unsigned* ]] && SUFFIX="$VARIANT-unsigned"

mkdir -p "$OUT_DIR"
APK_DST="$OUT_DIR/masjidlink-$MODULE-$VERSION-vc$VERSION_CODE-$SUFFIX.apk"
cp "$APK_SRC" "$APK_DST"

SIZE="$(du -h "$APK_DST" | cut -f1)"
echo
echo "Selesai: $APK_DST ($SIZE)"
if [[ "$SUFFIX" == *unsigned* ]]; then
  echo "Catatan: APK release ini belum ditandatangani, jadi tidak bisa dipasang langsung."
  echo "         Tambahkan signingConfig di $MODULE/build.gradle.kts, atau tandatangani dengan apksigner."
fi
