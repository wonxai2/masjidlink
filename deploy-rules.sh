#!/usr/bin/env bash
# Deploy aturan Firestore (firestore.rules) MasjidLink.
#
# Pemakaian:
#   ./deploy-rules.sh              # deploy ke alias "staging" (minta konfirmasi)
#   ./deploy-rules.sh ALIAS        # deploy ke alias/ID project lain
#   ./deploy-rules.sh -n [ALIAS]   # dry run: periksa aturan tanpa merilis
#   ./deploy-rules.sh -y [ALIAS]   # tanpa konfirmasi

set -euo pipefail

PROJECT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
cd "$PROJECT_DIR"

DRY_RUN=0
YA=0
while getopts "ny" opt; do
  case "$opt" in
    n) DRY_RUN=1 ;;
    y) YA=1 ;;
    *) echo "Pemakaian: $0 [-n] [-y] [ALIAS]" >&2; exit 1 ;;
  esac
done
shift $((OPTIND - 1))
TARGET="${1:-staging}"

for f in firebase.json .firebaserc firestore.rules; do
  [[ -f "$f" ]] || { echo "Berkas $f tidak ditemukan di $PROJECT_DIR" >&2; exit 1; }
done

# --- Firebase CLI: pakai yang terpasang, kalau tidak ada lewat npx ---
if command -v firebase >/dev/null 2>&1; then
  FIREBASE=(firebase)
elif command -v npx >/dev/null 2>&1; then
  FIREBASE=(npx --yes firebase-tools)
else
  echo "Firebase CLI tidak ditemukan. Pasang dengan: npm install -g firebase-tools" >&2
  exit 1
fi

# --- Pastikan sudah login ---
if ! "${FIREBASE[@]}" projects:list >/dev/null 2>&1; then
  echo "Belum login atau tidak bisa menghubungi Firebase. Jalankan: ${FIREBASE[*]} login" >&2
  exit 1
fi

ARGS=(deploy --only firestore:rules --project "$TARGET")

if [[ "$DRY_RUN" == 1 ]]; then
  echo "Dry run aturan Firestore untuk '$TARGET'..."
  "${FIREBASE[@]}" "${ARGS[@]}" --dry-run
  exit 0
fi

if [[ "$YA" != 1 ]]; then
  read -r -p "Deploy firestore.rules ke '$TARGET'? [y/N] " jawab
  [[ "$jawab" == "y" || "$jawab" == "Y" ]] || { echo "Dibatalkan."; exit 0; }
fi

"${FIREBASE[@]}" "${ARGS[@]}"
echo "Selesai. Aturan Firestore sudah dirilis ke '$TARGET'."
