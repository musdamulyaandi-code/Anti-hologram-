// Dijalankan di GitHub Actions setelah `npx cap add android` dan `npx cap sync android`:
//  - kode Java notifikasi & alarm (native/java) dan ikon notifikasi (native/res)
//  - izin notifikasi, alarm tepat waktu, dan pemulihan setelah HP menyala ulang
//  - nomor versi: versionName dari file VERSION + nomor build, versionCode dari nomor build
// Pemakaian: node scripts/patch-android.mjs <nomor-build>
import { promises as fs } from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const ROOT = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..');
const APP = path.join(ROOT, 'android', 'app');
const MAIN = path.join(APP, 'src', 'main');
const PKG = 'com.musdamulyaandi.idealday';
const build = parseInt(process.argv[2] || '1', 10) || 1;
const base = (await fs.readFile(path.join(ROOT, 'VERSION'), 'utf8')).trim() || '1.0';

// 1) Kode Java (MainActivity ikut diganti supaya plugin IdealNotif terdaftar)
const javaDir = path.join(MAIN, 'java', ...PKG.split('.'));
await fs.mkdir(javaDir, { recursive: true });
for (const f of await fs.readdir(path.join(ROOT, 'native', 'java'))) {
  if (!f.endsWith('.java')) continue;
  await fs.copyFile(path.join(ROOT, 'native', 'java', f), path.join(javaDir, f));
  console.log('java:', f);
}

// 2) Ikon notifikasi
async function copyDir(src, dst) {
  await fs.mkdir(dst, { recursive: true });
  for (const e of await fs.readdir(src, { withFileTypes: true })) {
    const s = path.join(src, e.name), d = path.join(dst, e.name);
    if (e.isDirectory()) await copyDir(s, d);
    else { await fs.copyFile(s, d); console.log('res:', path.relative(MAIN, d)); }
  }
}
await copyDir(path.join(ROOT, 'native', 'res'), path.join(MAIN, 'res'));

// 3) Manifest: izin + receiver + layar alarm
const mp = path.join(MAIN, 'AndroidManifest.xml');
let m = await fs.readFile(mp, 'utf8');
const PERMS = [
  ['android.permission.POST_NOTIFICATIONS'],
  ['android.permission.SCHEDULE_EXACT_ALARM', 32],
  ['android.permission.USE_EXACT_ALARM'],
  ['android.permission.RECEIVE_BOOT_COMPLETED'],
  ['android.permission.VIBRATE'],
  ['android.permission.WAKE_LOCK'],
  ['android.permission.USE_FULL_SCREEN_INTENT'],
  ['android.permission.REQUEST_IGNORE_BATTERY_OPTIMIZATIONS'],
];
const lines = PERMS.filter(([p]) => !m.includes(`"${p}"`))
  .map(([p, max]) => `    <uses-permission android:name="${p}"${max ? ` android:maxSdkVersion="${max}"` : ''} />`);
if (lines.length) {
  const at = m.lastIndexOf('</manifest>');
  if (at < 0) throw new Error('</manifest> tidak ditemukan');
  m = m.slice(0, at) + lines.join('\n') + '\n' + m.slice(at);
}
if (!m.includes('IdealReceiver')) {
  const comp = `
        <receiver
            android:name="${PKG}.IdealReceiver"
            android:exported="false" />
        <receiver
            android:name="${PKG}.IdealBootReceiver"
            android:exported="true">
            <intent-filter>
                <action android:name="android.intent.action.BOOT_COMPLETED" />
                <action android:name="android.intent.action.MY_PACKAGE_REPLACED" />
                <action android:name="android.intent.action.TIME_SET" />
                <action android:name="android.intent.action.TIMEZONE_CHANGED" />
                <action android:name="android.app.action.SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED" />
                <action android:name="android.intent.action.QUICKBOOT_POWERON" />
            </intent-filter>
        </receiver>
        <activity
            android:name="${PKG}.AlarmActivity"
            android:exported="false"
            android:showWhenLocked="true"
            android:turnScreenOn="true"
            android:excludeFromRecents="true"
            android:launchMode="singleTask"
            android:taskAffinity="${PKG}.alarm"
            android:theme="@android:style/Theme.Material.NoActionBar" />
`;
  const at = m.lastIndexOf('</application>');
  if (at < 0) throw new Error('</application> tidak ditemukan');
  m = m.slice(0, at) + comp.trimStart().replace(/^/, '    ') + '    ' + m.slice(at);
}
await fs.writeFile(mp, m);
console.log('--- AndroidManifest.xml ---\n' + m);

// 4) Nomor versi
const gp = path.join(APP, 'build.gradle');
let g = await fs.readFile(gp, 'utf8');
if (!/versionCode\s+\d+/.test(g) || !/versionName\s+"[^"]*"/.test(g)) throw new Error('versionCode/versionName tidak ditemukan di build.gradle');
g = g.replace(/versionCode\s+\d+/, `versionCode ${build}`).replace(/versionName\s+"[^"]*"/, `versionName "${base}.${build}"`);
await fs.writeFile(gp, g);
console.log(`versi ${base}.${build} (versionCode ${build})`);
