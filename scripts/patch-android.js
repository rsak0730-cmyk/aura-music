// Generates launcher icon + splash PNGs (no external deps) and applies them,
// plus a dark theme, to the freshly generated Capacitor Android project.
const fs = require('fs');
const path = require('path');
const zlib = require('zlib');

const RES = path.join(__dirname, '..', 'android', 'app', 'src', 'main', 'res');

const crcTable = (() => {
  const t = new Uint32Array(256);
  for (let n = 0; n < 256; n++) {
    let c = n;
    for (let k = 0; k < 8; k++) c = c & 1 ? 0xedb88320 ^ (c >>> 1) : c >>> 1;
    t[n] = c >>> 0;
  }
  return t;
})();
const crc32 = (buf) => {
  let c = 0xffffffff;
  for (let i = 0; i < buf.length; i++) c = crcTable[(c ^ buf[i]) & 255] ^ (c >>> 8);
  return (c ^ 0xffffffff) >>> 0;
};
const chunk = (type, data) => {
  const len = Buffer.alloc(4); len.writeUInt32BE(data.length);
  const td = Buffer.concat([Buffer.from(type), data]);
  const crc = Buffer.alloc(4); crc.writeUInt32BE(crc32(td));
  return Buffer.concat([len, td, crc]);
};
function png(w, h, fn) {
  const stride = w * 4 + 1;
  const raw = Buffer.alloc(stride * h);
  const S = 2;
  for (let y = 0; y < h; y++) {
    raw[y * stride] = 0;
    for (let x = 0; x < w; x++) {
      let r = 0, g = 0, b = 0, a = 0;
      for (let sy = 0; sy < S; sy++) for (let sx = 0; sx < S; sx++) {
        const p = fn((x + (sx + .5) / S) / w, (y + (sy + .5) / S) / h, w, h);
        r += p[0] * p[3]; g += p[1] * p[3]; b += p[2] * p[3]; a += p[3];
      }
      const o = y * stride + 1 + x * 4;
      raw[o] = a ? Math.round(r / a) : 0;
      raw[o + 1] = a ? Math.round(g / a) : 0;
      raw[o + 2] = a ? Math.round(b / a) : 0;
      raw[o + 3] = Math.round(a / (S * S) * 255);
    }
  }
  const ihdr = Buffer.alloc(13);
  ihdr.writeUInt32BE(w, 0); ihdr.writeUInt32BE(h, 4); ihdr[8] = 8; ihdr[9] = 6;
  return Buffer.concat([
    Buffer.from([137, 80, 78, 71, 13, 10, 26, 10]),
    chunk('IHDR', ihdr), chunk('IDAT', zlib.deflateSync(raw, { level: 9 })), chunk('IEND', Buffer.alloc(0)),
  ]);
}
const mix = (a, b, t) => a.map((v, i) => v + (b[i] - v) * t);
const clamp = (v, a, b) => Math.min(b, Math.max(a, v));
const tri = (p, a, b, c) => {
  const s = (p1, p2, p3) => (p1[0] - p3[0]) * (p2[1] - p3[1]) - (p2[0] - p3[0]) * (p1[1] - p3[1]);
  const d1 = s(p, a, b), d2 = s(p, b, c), d3 = s(p, c, a);
  return !((d1 < 0 || d2 < 0 || d3 < 0) && (d1 > 0 || d2 > 0 || d3 > 0));
};
// ring + play triangle in a unit square
function glyph(u, v) {
  const d = Math.hypot(u - .5, v - .5);
  return Math.abs(d - .27) < .028 || tri([u, v], [.45, .37], [.45, .63], [.65, .5]);
}
function bg(x, y) {
  const c = mix([124, 74, 255], [20, 9, 66], (x + y) / 2);
  const g = Math.max(0, 1 - Math.hypot(x - .3, y - .25) * 2.1);
  return c.map((v, i) => clamp(v + [110, 80, 130][i] * g * .55, 0, 255));
}
function iconPx(round) {
  return (x, y, w) => {
    let a;
    if (round) a = clamp((.5 - Math.hypot(x - .5, y - .5)) * w, 0, 1);
    else {
      const r = .22, qx = Math.abs(x - .5) - (.5 - r), qy = Math.abs(y - .5) - (.5 - r);
      const d = Math.hypot(Math.max(qx, 0), Math.max(qy, 0)) + Math.min(Math.max(qx, qy), 0) - r;
      a = clamp(-d * w, 0, 1);
    }
    const c = glyph(x, y) ? [255, 255, 255] : bg(x, y);
    return [c[0], c[1], c[2], a];
  };
}
function splashPx(x, y, w, h) {
  const asp = w / h;
  let c = mix([22, 10, 58], [7, 5, 16], clamp(y * 1.1, 0, 1));
  const g = Math.max(0, 1 - Math.hypot((x - .5) * asp, y - .45) * 1.6);
  c = c.map((v, i) => clamp(v + [70, 40, 120][i] * g, 0, 255));
  const s = Math.min(w, h) * .3;
  const u = (x - .5) * w / s + .5, v = (y - .5) * h / s + .5;
  if (u >= 0 && u <= 1 && v >= 0 && v <= 1 && glyph(u, v)) c = [255, 255, 255];
  return [c[0], c[1], c[2], 1];
}
function walk(dir, cb) {
  if (!fs.existsSync(dir)) return;
  for (const e of fs.readdirSync(dir, { withFileTypes: true })) {
    const p = path.join(dir, e.name);
    if (e.isDirectory()) { cb(p, true); walk(p, cb); } else cb(p, false);
  }
}

const adaptive = [];
walk(RES, (p, isDir) => { if (isDir && /mipmap-anydpi/.test(p)) adaptive.push(p); });
adaptive.forEach((d) => fs.rmSync(d, { recursive: true, force: true }));

const sizes = { mdpi: 48, hdpi: 72, xhdpi: 96, xxhdpi: 144, xxxhdpi: 192 };
for (const [dens, sz] of Object.entries(sizes)) {
  const dir = path.join(RES, 'mipmap-' + dens);
  fs.mkdirSync(dir, { recursive: true });
  fs.writeFileSync(path.join(dir, 'ic_launcher.png'), png(sz, sz, iconPx(false)));
  fs.writeFileSync(path.join(dir, 'ic_launcher_round.png'), png(sz, sz, iconPx(true)));
  fs.writeFileSync(path.join(dir, 'ic_launcher_foreground.png'), png(sz, sz, iconPx(false)));
}
const portrait = png(540, 960, splashPx), land = png(960, 540, splashPx);
walk(RES, (p, isDir) => {
  if (!isDir && path.basename(p) === 'splash.png') fs.writeFileSync(p, /land/.test(p) ? land : portrait);
});
walk(RES, (p, isDir) => {
  if (!isDir && path.basename(p) === 'styles.xml') {
    let x = fs.readFileSync(p, 'utf8');
    x = x.replace(/<style name="AppTheme.NoActionBar"[^>]*>/, (m) =>
      m + '\n        <item name="android:statusBarColor">#070510</item>\n        <item name="android:navigationBarColor">#070510</item>\n        <item name="android:windowBackground">#070510</item>');
    fs.writeFileSync(p, x);
  }
});
console.log('Android resources patched.');

// ---- Native background playback (foreground service + notification player) ----
const ANDROID = path.join(__dirname, '..', 'android', 'app', 'src', 'main');
const javaDir = path.join(ANDROID, 'java', 'com', 'aura', 'music');
fs.mkdirSync(javaDir, { recursive: true });
for (const f of ['MainActivity.java', 'MediaBridgePlugin.java', 'MediaService.java']) {
  fs.copyFileSync(path.join(__dirname, '..', 'native', f), path.join(javaDir, f));
}
const manifestPath = path.join(ANDROID, 'AndroidManifest.xml');
let mf = fs.readFileSync(manifestPath, 'utf8');
const perms = ['FOREGROUND_SERVICE', 'FOREGROUND_SERVICE_MEDIA_PLAYBACK', 'POST_NOTIFICATIONS', 'WAKE_LOCK']
  .filter((p) => !mf.includes('android.permission.' + p))
  .map((p) => '    <uses-permission android:name="android.permission.' + p + '" />').join('\n');
mf = mf.replace('<application', perms + '\n    <application');
if (!mf.includes('.MediaService')) {
  mf = mf.replace('</application>', '    <service android:name=".MediaService" android:exported="false" android:foregroundServiceType="mediaPlayback" />\n    </application>');
}
fs.writeFileSync(manifestPath, mf);
console.log('Native media service installed.');
