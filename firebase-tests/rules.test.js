import { readFileSync } from 'node:fs';
import { after, before, beforeEach, describe, test } from 'node:test';
import { assertFails, assertSucceeds, initializeTestEnvironment } from '@firebase/rules-unit-testing';
import {
  addDoc, arrayUnion, collection, collectionGroup, deleteDoc, doc, getDoc, getDocs, limit, orderBy, query,
  serverTimestamp, setDoc, updateDoc, where,
} from 'firebase/firestore';

let env;
const masjid = (admin, device) => ({
  name: 'Masjid', address: 'Jl. A', city: 'Bandung', lat: -6.9, lng: 107.6,
  timezone: 'Asia/Jakarta', adminUids: [admin], deviceUids: [device],
});
const as = (uid, provider = 'password') =>
  env.authenticatedContext(uid, { firebase: { sign_in_provider: provider } }).firestore();
const tv = () => as('tvA', 'anonymous');
const akun = (uid, email, verified = true, provider = 'password') =>
  env.authenticatedContext(uid, { email, email_verified: verified, firebase: { sign_in_provider: provider } }).firestore();
const undangan = (masjidId, email, oleh) => ({
  masjidId, masjidName: 'Masjid', email, invitedBy: oleh, createdAt: serverTimestamp(),
});
const laporan = () => ({ name: 'TV', lastSeenAt: serverTimestamp(), freeBytes: 1000, appVersion: '1.0' });
const pesan = (from, to) => ({
  fromMasjidId: from, toMasjidId: to, participants: [from, to], body: 'Salam', createdAt: serverTimestamp(),
});

before(async () => {
  env = await initializeTestEnvironment({
    projectId: 'demo-masjidlink',
    firestore: { rules: readFileSync('../firestore.rules', 'utf8') },
  });
});
after(async () => env.cleanup());
beforeEach(async () => {
  await env.clearFirestore();
  await env.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await setDoc(doc(db, 'masjids/A'), masjid('adminA', 'tvA'));
    await setDoc(doc(db, 'masjids/B'), masjid('adminB', 'tvB'));
    await setDoc(doc(db, 'masjids/C'), masjid('adminC', 'tvC'));
    await setDoc(doc(db, 'messages/m1'), { ...pesan('A', 'B'), createdAt: new Date() });
  });
});

describe('masjid', () => {
  test('pengurus mengubah masjidnya', () =>
    assertSucceeds(updateDoc(doc(as('adminA'), 'masjids/A'), { name: 'Baru' })));
  test('pengurus lain ditolak', () =>
    assertFails(updateDoc(doc(as('adminB'), 'masjids/A'), { name: 'Baru' })));
  test('tanpa login ditolak', () =>
    assertFails(getDoc(doc(env.unauthenticatedContext().firestore(), 'masjids/A'))));
  test('akun anonim tidak bisa membuat masjid', () =>
    assertFails(setDoc(doc(as('x', 'anonymous'), 'masjids/X'), { ...masjid('x', 'y'), deviceUids: [] })));
  test('akun email membuat masjid miliknya', () =>
    assertSucceeds(setDoc(doc(as('x'), 'masjids/X'), { ...masjid('x', 'y'), deviceUids: [] })));
  test('pengurus mengubah config', () =>
    assertSucceeds(setDoc(doc(as('adminA'), 'masjids/A/config/display'),
      { durasiSholatMenit: 10, runningText: 'Halo', updatedAt: serverTimestamp() })));
});

describe('perangkat TV', () => {
  test('membaca masjidnya', () => assertSucceeds(getDoc(doc(tv(), 'masjids/A'))));
  test('menemukan masjidnya lewat query', () =>
    assertSucceeds(getDocs(query(collection(tv(), 'masjids'), where('deviceUids', 'array-contains', 'tvA'), limit(1)))));
  test('tidak membaca masjid lain', () => assertFails(getDoc(doc(tv(), 'masjids/B'))));
  test('tidak mengubah masjid', () => assertFails(updateDoc(doc(tv(), 'masjids/A'), { name: 'X' })));
  test('tidak mengubah config', () =>
    assertFails(setDoc(doc(tv(), 'masjids/A/config/display'), { durasiSholatMenit: 1, runningText: '' })));
  test('memperbarui dokumen miliknya', () =>
    assertSucceeds(setDoc(doc(tv(), 'masjids/A/devices/tvA'), laporan())));
  test('tidak memperbarui dokumen perangkat lain', () =>
    assertFails(setDoc(doc(tv(), 'masjids/A/devices/lain'), laporan())));
  test('tidak membaca pesan', () => assertFails(getDoc(doc(tv(), 'messages/m1'))));
});

describe('pesan', () => {
  test('pengirim dan penerima membaca', async () => {
    await assertSucceeds(getDoc(doc(as('adminA'), 'messages/m1')));
    await assertSucceeds(getDoc(doc(as('adminB'), 'messages/m1')));
  });
  test('pihak ketiga ditolak', () => assertFails(getDoc(doc(as('adminC'), 'messages/m1'))));
  test('query kotak masuk diizinkan', () =>
    assertSucceeds(getDocs(query(collection(as('adminB'), 'messages'),
      where('toMasjidId', '==', 'B'), orderBy('createdAt', 'desc'), limit(30)))));
  test('query milik masjid lain ditolak', () =>
    assertFails(getDocs(query(collection(as('adminC'), 'messages'), where('toMasjidId', '==', 'B'), limit(30)))));
  test('mengirim dari masjid sendiri', () =>
    assertSucceeds(addDoc(collection(as('adminA'), 'messages'), pesan('A', 'B'))));
  test('fromMasjidId palsu ditolak', () =>
    assertFails(addDoc(collection(as('adminC'), 'messages'), pesan('A', 'B'))));
  test('participants palsu ditolak', () =>
    assertFails(addDoc(collection(as('adminA'), 'messages'), { ...pesan('A', 'B'), participants: ['A', 'C'] })));
});

describe('undangan pengurus', () => {
  beforeEach(async () => {
    await env.withSecurityRulesDisabled(async (ctx) => {
      await setDoc(doc(ctx.firestore(), 'invites/A_calon@mail.com'), {
        masjidId: 'A', masjidName: 'Masjid', email: 'calon@mail.com',
        invitedBy: 'adminA', createdAt: new Date(),
      });
    });
  });

  test('pengurus membuat undangan untuk masjidnya', () =>
    assertSucceeds(setDoc(doc(as('adminA'), 'invites/A_baru@mail.com'), undangan('A', 'baru@mail.com', 'adminA'))));
  test('pengurus masjid lain tidak bisa mengundang ke masjid A', () =>
    assertFails(setDoc(doc(as('adminB'), 'invites/A_baru@mail.com'), undangan('A', 'baru@mail.com', 'adminB'))));
  test('email huruf besar ditolak', () =>
    assertFails(setDoc(doc(as('adminA'), 'invites/A_Baru@mail.com'), undangan('A', 'Baru@mail.com', 'adminA'))));
  test('email tidak valid ditolak', () =>
    assertFails(setDoc(doc(as('adminA'), 'invites/A_bukan-email'), undangan('A', 'bukan-email', 'adminA'))));
  test('ID dokumen tidak cocok ditolak', () =>
    assertFails(setDoc(doc(as('adminA'), 'invites/A_lain@mail.com'), undangan('A', 'baru@mail.com', 'adminA'))));
  test('akun anonim tidak bisa mengundang', () =>
    assertFails(setDoc(doc(as('adminA', 'anonymous'), 'invites/A_baru@mail.com'), undangan('A', 'baru@mail.com', 'adminA'))));
  test('undangan tidak bisa diubah', () =>
    assertFails(updateDoc(doc(as('adminA'), 'invites/A_calon@mail.com'), { masjidName: 'Lain' })));

  test('pengurus dan penerima membaca undangan', async () => {
    await assertSucceeds(getDoc(doc(as('adminA'), 'invites/A_calon@mail.com')));
    await assertSucceeds(getDoc(doc(akun('calon', 'calon@mail.com'), 'invites/A_calon@mail.com')));
  });
  test('orang lain tidak membaca undangan', () =>
    assertFails(getDoc(doc(akun('orang', 'orang@mail.com'), 'invites/A_calon@mail.com'))));

  test('calon bergabung dengan undangan dan email terverifikasi', () =>
    assertSucceeds(updateDoc(doc(akun('calon', 'calon@mail.com'), 'masjids/A'), { adminUids: arrayUnion('calon') })));
  test('email belum terverifikasi ditolak', () =>
    assertFails(updateDoc(doc(akun('calon', 'calon@mail.com', false), 'masjids/A'), { adminUids: arrayUnion('calon') })));
  test('tanpa undangan ditolak', () =>
    assertFails(updateDoc(doc(akun('orang', 'orang@mail.com'), 'masjids/A'), { adminUids: arrayUnion('orang') })));
  test('undangan masjid lain tidak berlaku', () =>
    assertFails(updateDoc(doc(akun('calon', 'calon@mail.com'), 'masjids/B'), { adminUids: arrayUnion('calon') })));
  test('bergabung sambil mengubah data lain ditolak', () =>
    assertFails(updateDoc(doc(akun('calon', 'calon@mail.com'), 'masjids/A'), { adminUids: arrayUnion('calon'), name: 'Dibajak' })));
  test('menambahkan UID orang lain ditolak', () =>
    assertFails(updateDoc(doc(akun('calon', 'calon@mail.com'), 'masjids/A'), { adminUids: arrayUnion('temanku') })));
  test('akun anonim tidak bisa bergabung', () =>
    assertFails(updateDoc(doc(akun('calon', 'calon@mail.com', true, 'anonymous'), 'masjids/A'), { adminUids: arrayUnion('calon') })));
  test('penerima menghapus undangan setelah bergabung', () =>
    assertSucceeds(deleteDoc(doc(akun('calon', 'calon@mail.com'), 'invites/A_calon@mail.com'))));
  test('orang lain tidak menghapus undangan', () =>
    assertFails(deleteDoc(doc(akun('orang', 'orang@mail.com'), 'invites/A_calon@mail.com'))));
});

describe('pengaturan tampilan (config)', () => {
  const menit = (n) => ({ subuh: n, dzuhur: n, ashar: n, maghrib: n, isya: n });
  const config = (extra = {}) => ({
    koreksiMenit: menit(0), jedaIqomahMenit: menit(10), durasiSholatMenit: 10,
    runningText: 'Selamat datang', tema: 'hijau', updatedAt: serverTimestamp(), ...extra,
  });
  const ref = (db) => doc(db, 'masjids/A/config/display');

  test('pengurus menyimpan config lengkap', () => assertSucceeds(setDoc(ref(as('adminA')), config())));
  test('koreksi negatif dalam batas diterima', () =>
    assertSucceeds(setDoc(ref(as('adminA')), config({ koreksiMenit: menit(-30) }))));
  test('koreksi di luar batas ditolak', () =>
    assertFails(setDoc(ref(as('adminA')), config({ koreksiMenit: menit(31) }))));
  test('koreksi bukan bilangan bulat ditolak', () =>
    assertFails(setDoc(ref(as('adminA')), config({ koreksiMenit: { ...menit(0), subuh: 1.5 } }))));
  test('koreksi kurang satu waktu ditolak', () =>
    assertFails(setDoc(ref(as('adminA')), config({ koreksiMenit: { subuh: 0, dzuhur: 0, ashar: 0, maghrib: 0 } }))));
  test('jeda iqomah negatif ditolak', () =>
    assertFails(setDoc(ref(as('adminA')), config({ jedaIqomahMenit: menit(-1) }))));
  test('jeda iqomah lebih dari 60 ditolak', () =>
    assertFails(setDoc(ref(as('adminA')), config({ jedaIqomahMenit: menit(61) }))));
  test('durasi sholat 0 ditolak', () => assertFails(setDoc(ref(as('adminA')), config({ durasiSholatMenit: 0 }))));
  test('durasi sholat lebih dari 60 ditolak', () =>
    assertFails(setDoc(ref(as('adminA')), config({ durasiSholatMenit: 61 }))));
  test('tema tidak dikenal ditolak', () => assertFails(setDoc(ref(as('adminA')), config({ tema: 'merah' }))));
  test('running text terlalu panjang ditolak', () =>
    assertFails(setDoc(ref(as('adminA')), config({ runningText: 'x'.repeat(501) }))));
  test('updatedAt palsu ditolak', () =>
    assertFails(setDoc(ref(as('adminA')), config({ updatedAt: new Date('2020-01-01') }))));
  test('field tambahan ditolak', () => assertFails(setDoc(ref(as('adminA')), config({ peran: 'x' }))));
  test('pengurus masjid lain ditolak', () => assertFails(setDoc(ref(as('adminB')), config())));
  test('TV tidak bisa menulis config', () => assertFails(setDoc(ref(tv()), config())));
  test('TV membaca config masjidnya', () => assertSucceeds(getDoc(ref(tv()))));
});

describe('pengumuman', () => {
  const mulai = new Date('2026-12-05T00:00:00Z');
  const akhir = new Date('2026-12-06T00:00:00Z');
  const umum = (extra = {}) => ({ title: 'Kajian', body: 'Ba\'da Maghrib', startAt: mulai, endAt: akhir, priority: 1, ...extra });
  const ref = (db, id = 'p1') => doc(db, `masjids/A/announcements/${id}`);

  test('pengurus membuat pengumuman', () => assertSucceeds(setDoc(ref(as('adminA')), umum())));
  test('dengan mediaId diterima', () =>
    assertSucceeds(setDoc(ref(as('adminA')), umum({ mediaId: 'media1' }))));
  test('akhir sebelum mulai ditolak', () =>
    assertFails(setDoc(ref(as('adminA')), umum({ startAt: akhir, endAt: mulai }))));
  test('akhir sama dengan mulai ditolak', () =>
    assertFails(setDoc(ref(as('adminA')), umum({ endAt: mulai }))));
  test('judul kosong ditolak', () => assertFails(setDoc(ref(as('adminA')), umum({ title: '' }))));
  test('judul terlalu panjang ditolak', () =>
    assertFails(setDoc(ref(as('adminA')), umum({ title: 'x'.repeat(121) }))));
  test('isi terlalu panjang ditolak', () =>
    assertFails(setDoc(ref(as('adminA')), umum({ body: 'x'.repeat(1001) }))));
  test('prioritas di atas 10 ditolak', () => assertFails(setDoc(ref(as('adminA')), umum({ priority: 11 }))));
  test('prioritas negatif ditolak', () => assertFails(setDoc(ref(as('adminA')), umum({ priority: -1 }))));
  test('tanpa prioritas ditolak', () => {
    const { priority, ...tanpa } = umum();
    return assertFails(setDoc(ref(as('adminA')), tanpa));
  });
  test('field tambahan ditolak', () => assertFails(setDoc(ref(as('adminA')), umum({ rahasia: 1 }))));
  test('pengurus masjid lain ditolak', () => assertFails(setDoc(ref(as('adminB')), umum())));
  test('TV tidak bisa menulis', () => assertFails(setDoc(ref(tv()), umum())));
  test('TV membaca pengumuman masjidnya', async () => {
    await env.withSecurityRulesDisabled(async (ctx) => { await setDoc(ref(ctx.firestore()), umum()); });
    await assertSucceeds(getDoc(ref(tv())));
  });
  test('TV masjid lain tidak membaca', async () => {
    await env.withSecurityRulesDisabled(async (ctx) => { await setDoc(ref(ctx.firestore()), umum()); });
    await assertFails(getDoc(ref(as('tvB', 'anonymous'))));
  });
  test('pengurus menghapus pengumuman', async () => {
    await env.withSecurityRulesDisabled(async (ctx) => { await setDoc(ref(ctx.firestore()), umum()); });
    await assertSucceeds(deleteDoc(ref(as('adminA'))));
  });
  test('TV tidak menghapus pengumuman', async () => {
    await env.withSecurityRulesDisabled(async (ctx) => { await setDoc(ref(ctx.firestore()), umum()); });
    await assertFails(deleteDoc(ref(tv())));
  });
});

describe('daftar pengurus', () => {
  const profil = () => ({ email: 'admina@mail.com', nama: 'Admin A', joinedAt: serverTimestamp() });

  test('pengurus menulis datanya sendiri', () =>
    assertSucceeds(setDoc(doc(as('adminA'), 'masjids/A/pengurus/adminA'), profil())));
  test('tidak bisa menulis atas nama orang lain', () =>
    assertFails(setDoc(doc(as('adminA'), 'masjids/A/pengurus/lain'), profil())));
  test('bukan pengurus ditolak', () =>
    assertFails(setDoc(doc(as('adminB'), 'masjids/A/pengurus/adminB'), profil())));
  test('field tambahan ditolak', () =>
    assertFails(setDoc(doc(as('adminA'), 'masjids/A/pengurus/adminA'), { ...profil(), peran: 'owner' })));
  test('pengurus membaca daftar', async () => {
    await env.withSecurityRulesDisabled(async (ctx) => {
      await setDoc(doc(ctx.firestore(), 'masjids/A/pengurus/adminA'), { email: 'a@mail.com', nama: 'A', joinedAt: new Date() });
    });
    await assertSucceeds(getDocs(collection(as('adminA'), 'masjids/A/pengurus')));
  });
  test('masjid lain tidak membaca daftar', () =>
    assertFails(getDocs(collection(as('adminB'), 'masjids/A/pengurus'))));
  test('TV tidak membaca daftar pengurus', () =>
    assertFails(getDocs(collection(tv(), 'masjids/A/pengurus'))));
  test('pengurus menghapus entri pengurus', () =>
    assertSucceeds(deleteDoc(doc(as('adminA'), 'masjids/A/pengurus/adminA'))));
});

describe('update aplikasi TV (app_config/tv_update)', () => {
  const EMAIL_SUPER = 'aq.wonx@gmail.com';
  const superadmin = (email = EMAIL_SUPER, verified = true, provider = 'password') =>
    akun('super', email, verified, provider);
  const ref = (db) => doc(db, 'app_config/tv_update');
  const updateTv = (extra = {}) => ({
    linkDrive: 'https://drive.google.com/file/d/1AbCdEfGhIjKlMn/view?usp=sharing',
    versionCode: 2, versionName: '1.1.0', sha256: 'a'.repeat(64), catatan: 'Perbaikan',
    updatedBy: 'super', updatedAt: serverTimestamp(), ...extra,
  });
  const siapkan = () =>
    env.withSecurityRulesDisabled(async (ctx) => {
      await setDoc(ref(ctx.firestore()), { ...updateTv(), updatedAt: new Date() });
    });

  // Penulisan oleh superadmin
  test('superadmin menyimpan update', () => assertSucceeds(setDoc(ref(superadmin()), updateTv())));
  test('superadmin memperbarui update yang sudah ada', async () => {
    await siapkan();
    await assertSucceeds(setDoc(ref(superadmin()), updateTv({ versionCode: 3 })));
  });
  test('email superadmin huruf besar diterima', () =>
    assertSucceeds(setDoc(ref(superadmin('AQ.Wonx@Gmail.com')), updateTv())));
  test('tanpa sha256 (string kosong) dan tanpa nama versi diterima', () =>
    assertSucceeds(setDoc(ref(superadmin()), updateTv({ sha256: '', versionName: '' }))));
  test('superadmin menghapus update', async () => {
    await siapkan();
    await assertSucceeds(deleteDoc(ref(superadmin())));
  });

  // Siapa yang tidak boleh menulis
  test('pengurus masjid biasa ditolak', () =>
    assertFails(setDoc(ref(akun('super', 'admina@mail.com')), updateTv())));
  test('email mirip ditolak', async () => {
    await assertFails(setDoc(ref(superadmin('aq.wonx2@gmail.com')), updateTv()));
    await assertFails(setDoc(ref(superadmin('aq.wonx@gmail.com.evil.com')), updateTv()));
  });
  test('email superadmin belum terverifikasi ditolak', () =>
    assertFails(setDoc(ref(superadmin(EMAIL_SUPER, false)), updateTv())));
  test('akun anonim ber-email superadmin ditolak', () =>
    assertFails(setDoc(ref(superadmin(EMAIL_SUPER, true, 'anonymous')), updateTv())));
  test('TV (akun anonim) tidak bisa menulis', () => assertFails(setDoc(ref(tv()), updateTv())));
  test('tanpa login tidak bisa menulis', () =>
    assertFails(setDoc(ref(env.unauthenticatedContext().firestore()), updateTv())));
  test('pengurus biasa tidak bisa menghapus', async () => {
    await siapkan();
    await assertFails(deleteDoc(ref(akun('adminA', 'admina@mail.com'))));
  });
  test('TV tidak bisa menghapus', async () => {
    await siapkan();
    await assertFails(deleteDoc(ref(tv())));
  });

  // Pembacaan
  test('TV (akun anonim) membaca update', async () => {
    await siapkan();
    await assertSucceeds(getDoc(ref(tv())));
  });
  test('superadmin membaca update', async () => {
    await siapkan();
    await assertSucceeds(getDoc(ref(superadmin())));
  });
  test('tanpa login tidak bisa membaca', async () => {
    await siapkan();
    await assertFails(getDoc(ref(env.unauthenticatedContext().firestore())));
  });

  // Validasi isi dokumen
  test('link bukan Google Drive ditolak', () =>
    assertFails(setDoc(ref(superadmin()), updateTv({ linkDrive: 'https://example.com/app.apk' }))));
  test('link Drive tanpa https ditolak', () =>
    assertFails(setDoc(ref(superadmin()), updateTv({ linkDrive: 'http://drive.google.com/file/d/1AbCdEfGhIjKlMn/view' }))));
  test('host menyerupai Drive ditolak', async () => {
    await assertFails(setDoc(ref(superadmin()), updateTv({ linkDrive: 'https://drive.google.com.evil.com/file/d/1AbCdEfGhIjKlMn' })));
    await assertFails(setDoc(ref(superadmin()), updateTv({ linkDrive: 'https://drive.google.com@evil.com/file/d/1AbCdEfGhIjKlMn' })));
  });
  test('link terlalu panjang ditolak', () =>
    assertFails(setDoc(ref(superadmin()), updateTv({ linkDrive: 'https://drive.google.com/' + 'x'.repeat(500) }))));
  test('kode versi 0 ditolak', () => assertFails(setDoc(ref(superadmin()), updateTv({ versionCode: 0 }))));
  test('kode versi negatif ditolak', () => assertFails(setDoc(ref(superadmin()), updateTv({ versionCode: -1 }))));
  test('kode versi bukan bilangan bulat ditolak', () =>
    assertFails(setDoc(ref(superadmin()), updateTv({ versionCode: 1.5 }))));
  test('kode versi berupa teks ditolak', () =>
    assertFails(setDoc(ref(superadmin()), updateTv({ versionCode: '2' }))));
  test('nama versi terlalu panjang ditolak', () =>
    assertFails(setDoc(ref(superadmin()), updateTv({ versionName: 'x'.repeat(31) }))));
  test('sha256 lebih dari 64 karakter ditolak', () =>
    assertFails(setDoc(ref(superadmin()), updateTv({ sha256: 'a'.repeat(65) }))));
  test('catatan terlalu panjang ditolak', () =>
    assertFails(setDoc(ref(superadmin()), updateTv({ catatan: 'x'.repeat(301) }))));
  test('field tambahan ditolak', () =>
    assertFails(setDoc(ref(superadmin()), updateTv({ rahasia: 'x' }))));
  test('field wajib hilang ditolak', () => {
    const { linkDrive, ...tanpa } = updateTv();
    return assertFails(setDoc(ref(superadmin()), tanpa));
  });
  test('updatedBy palsu ditolak', () =>
    assertFails(setDoc(ref(superadmin()), updateTv({ updatedBy: 'orangLain' }))));
  test('updatedAt palsu ditolak', () =>
    assertFails(setDoc(ref(superadmin()), updateTv({ updatedAt: new Date('2020-01-01') }))));
});

describe('monitoring superadmin (hanya baca)', () => {
  const EMAIL_SUPER = 'aq.wonx@gmail.com';
  const superadmin = (email = EMAIL_SUPER, verified = true, provider = 'password') =>
    akun('super', email, verified, provider);
  const biasa = () => akun('adminA', 'admina@mail.com');
  const semuaPerangkat = (db) => getDocs(query(collectionGroup(db, 'devices'), limit(100)));

  beforeEach(async () => {
    await env.withSecurityRulesDisabled(async (ctx) => {
      const db = ctx.firestore();
      await setDoc(doc(db, 'masjids/A/devices/tvA'), { name: 'TV A', lastSeenAt: new Date(), freeBytes: 1000, appVersion: '1.0' });
      await setDoc(doc(db, 'masjids/B/devices/tvB'), { name: 'TV B', lastSeenAt: new Date(), freeBytes: 2000, appVersion: '1.1' });
      await setDoc(doc(db, 'masjids/A/receivers/tvA'), { host: '192.168.1.5', port: 8080, token: 'rahasia', updatedAt: new Date() });
      await setDoc(doc(db, 'masjids/A/pengurus/adminA'), { email: 'admina@mail.com', nama: 'Admin A', joinedAt: new Date() });
      await setDoc(doc(db, 'masjids/A/config/display'), { durasiSholatMenit: 10, runningText: 'Halo' });
      await setDoc(doc(db, 'masjids/A/announcements/p1'), { title: 'Kajian', body: 'x', priority: 1 });
      await setDoc(doc(db, 'masjids/A/media/m1'), { fileName: 'a.jpg', type: 'image', sizeBytes: 1, sha256: '' });
      await setDoc(doc(db, 'invites/A_calon@mail.com'), {
        masjidId: 'A', masjidName: 'Masjid', email: 'calon@mail.com', invitedBy: 'adminA', createdAt: new Date(),
      });
    });
  });

  // Yang boleh dibaca
  test('superadmin membaca dokumen masjid mana pun', async () => {
    await assertSucceeds(getDoc(doc(superadmin(), 'masjids/A')));
    await assertSucceeds(getDoc(doc(superadmin(), 'masjids/B')));
  });
  test('superadmin membaca daftar masjid urut nama dengan limit', () =>
    assertSucceeds(getDocs(query(collection(superadmin(), 'masjids'), orderBy('name'), limit(50)))));
  test('superadmin membaca collection group devices', async () => {
    const snap = await assertSucceeds(semuaPerangkat(superadmin()));
    if (snap.size !== 2) throw new Error('diharapkan 2 perangkat, dapat ' + snap.size);
  });
  test('superadmin email huruf besar tetap dianggap superadmin', () =>
    assertSucceeds(semuaPerangkat(superadmin('AQ.Wonx@Gmail.com'))));

  // Superadmin tidak boleh menulis apa pun
  test('superadmin tidak mengubah masjid', () =>
    assertFails(updateDoc(doc(superadmin(), 'masjids/A'), { name: 'Dibajak' })));
  test('superadmin tidak menghapus masjid', () => assertFails(deleteDoc(doc(superadmin(), 'masjids/A'))));
  test('superadmin tidak membuat masjid atas nama masjid lain', () =>
    assertFails(setDoc(doc(superadmin(), 'masjids/Z'), { ...masjid('orangLain', 'tvZ'), deviceUids: [] })));
  test('superadmin tidak menulis dokumen perangkat', () =>
    assertFails(setDoc(doc(superadmin(), 'masjids/A/devices/tvBaru'), laporan())));
  test('superadmin tidak mengubah dokumen perangkat yang ada', () =>
    assertFails(updateDoc(doc(superadmin(), 'masjids/A/devices/tvA'), { name: 'Dibajak' })));
  test('superadmin tidak menghapus perangkat', () =>
    assertFails(deleteDoc(doc(superadmin(), 'masjids/A/devices/tvA'))));
  test('superadmin tidak menulis config', () =>
    assertFails(setDoc(doc(superadmin(), 'masjids/A/config/display'), { durasiSholatMenit: 10, runningText: 'X', updatedAt: serverTimestamp() })));
  test('superadmin tidak menambah dirinya ke adminUids', () =>
    assertFails(updateDoc(doc(superadmin(), 'masjids/A'), { adminUids: arrayUnion('super') })));

  // Superadmin tidak boleh membaca data sensitif
  test('superadmin tidak membaca receivers', async () => {
    await assertFails(getDoc(doc(superadmin(), 'masjids/A/receivers/tvA')));
    await assertFails(getDocs(collection(superadmin(), 'masjids/A/receivers')));
    await assertFails(getDocs(collectionGroup(superadmin(), 'receivers')));
  });
  test('superadmin tidak membaca pengurus', async () => {
    await assertFails(getDoc(doc(superadmin(), 'masjids/A/pengurus/adminA')));
    await assertFails(getDocs(collection(superadmin(), 'masjids/A/pengurus')));
    await assertFails(getDocs(collectionGroup(superadmin(), 'pengurus')));
  });
  test('superadmin tidak membaca invites', async () => {
    await assertFails(getDoc(doc(superadmin(), 'invites/A_calon@mail.com')));
    await assertFails(getDocs(collection(superadmin(), 'invites')));
  });
  test('superadmin tidak membaca config, pengumuman, dan media', async () => {
    await assertFails(getDoc(doc(superadmin(), 'masjids/A/config/display')));
    await assertFails(getDoc(doc(superadmin(), 'masjids/A/announcements/p1')));
    await assertFails(getDoc(doc(superadmin(), 'masjids/A/media/m1')));
  });
  test('superadmin tidak membaca messages', () => assertFails(getDoc(doc(superadmin(), 'messages/m1'))));

  // Bukan superadmin
  test('pengurus biasa tidak membaca masjid lain', () =>
    assertFails(getDoc(doc(biasa(), 'masjids/B'))));
  test('pengurus biasa tetap membaca masjidnya sendiri', () =>
    assertSucceeds(getDoc(doc(biasa(), 'masjids/A'))));
  test('pengurus biasa tidak membaca daftar semua masjid', () =>
    assertFails(getDocs(query(collection(biasa(), 'masjids'), orderBy('name'), limit(50)))));
  test('pengurus biasa tidak membaca collection group devices', () =>
    assertFails(semuaPerangkat(biasa())));
  test('pengurus biasa tetap membaca devices masjidnya lewat path biasa', () =>
    assertSucceeds(getDocs(collection(biasa(), 'masjids/A/devices'))));
  test('TV (akun anonim) tidak membaca collection group devices', () =>
    assertFails(semuaPerangkat(tv())));
  test('tanpa login tidak membaca collection group devices', () =>
    assertFails(semuaPerangkat(env.unauthenticatedContext().firestore())));

  // Email tidak terverifikasi / mirip / anonim tidak dianggap superadmin
  test('email superadmin belum terverifikasi tidak dianggap superadmin', async () => {
    await assertFails(getDoc(doc(superadmin(EMAIL_SUPER, false), 'masjids/B')));
    await assertFails(semuaPerangkat(superadmin(EMAIL_SUPER, false)));
  });
  test('email mirip tidak dianggap superadmin', async () => {
    await assertFails(getDoc(doc(superadmin('aq.wonx2@gmail.com'), 'masjids/B')));
    await assertFails(semuaPerangkat(superadmin('aq.wonx@gmail.com.evil.com')));
  });
  test('akun anonim ber-email superadmin tidak dianggap superadmin', async () => {
    await assertFails(getDoc(doc(superadmin(EMAIL_SUPER, true, 'anonymous'), 'masjids/B')));
    await assertFails(semuaPerangkat(superadmin(EMAIL_SUPER, true, 'anonymous')));
  });
});
