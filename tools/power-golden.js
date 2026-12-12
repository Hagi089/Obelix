/*
 * Erzeugt die Vergleichswerte für PowerParityTest aus dem Original: PURE-Block in app.js des Victron-Monitors.
 * Aufruf: node tools/power-golden.js <Pfad zu victron-monitor/app.js> > app/src/test/resources/power/golden.json
 * Nur Zufalls- und Testdaten, keine echten Schlüssel. Fester Startwert, daher wiederholbar.
 */
const fs = require('fs');
const { webcrypto } = require('crypto');
const src = fs.readFileSync(process.argv[2], 'utf8');
const pure = src.slice(src.indexOf('/* PURE-BEGIN */'), src.indexOf('/* PURE-END */'));
const P = new Function(pure + '\nreturn { decodeAny, decryptPayload, JbdAssembler, decodeJbdBasic, decodeJbdCells, jbdView, SemAssembler, decodeSemMeasure, decodeSemDay, decodeSemYear, semView };')();

let seed = 20261212;
const rnd = n => { seed = (seed * 48271) % 2147483647; return seed % n; };
const bytes = len => Array.from({ length: len }, () => rnd(256));
const hex = a => Buffer.from(a).toString('hex');
/* einzige bewusste Abweichung: Kotlin zeigt nie „-0“ */
const noNegZero = s => (/^-0(,0+)?$/.test(s) ? s.slice(1) : s);
const view = r => r && {
  stateText: r.stateText, stateLevel: r.stateLevel, alarm: r.alarm, info: r.info || '', plausible: r.plausible, check: r.check,
  metrics: r.metrics.map(m => [m[0], noNegZero(m[1]), m[2], m[3] || ''])
};
function setBits(b, off, n, val) {
  for (let i = 0; i < n; i++) {
    const p = off + i;
    if (Math.floor(val / 2 ** i) % 2) b[p >> 3] |= 1 << (p & 7); else b[p >> 3] &= ~(1 << (p & 7));
  }
}

/* Victron: reine Zufallsbytes plus gezielte Sonderwerte („nicht verfügbar“) */
const victron = [];
for (const [type, len] of [[1, 12], [2, 15], [8, 13]]) {
  for (let i = 0; i < 80; i++) {
    const b = bytes(len);
    if (i % 2 === 0) setBits(b, 0, 8, [0, 3, 4, 5, 248, 252][rnd(6)]);
    if (type === 1 && i % 3 === 0) setBits(b, 80, 9, 0x1FF);
    if (type === 2 && i % 4 === 1) setBits(b, 66, 22, 0x1FFFFF);
    if (type === 2 && i % 4 === 2) setBits(b, 88, 20, 0xFFFFF);
    if (type === 2 && i % 4 === 3) setBits(b, 108, 10, 0x3FF);
    if (type === 2 && i % 2 === 0) setBits(b, 108, 10, rnd(1001));
    if (type === 2 && i % 5 === 0) setBits(b, 48, 16, 0xFFFF);
    if (type === 8 && i % 3 === 0) { setBits(b, 40, 13, 0x1FFF); setBits(b, 53, 11, 0x7FF); setBits(b, 88, 7, 0x7F); setBits(b, 95, 9, 0x1FF); }
    victron.push({ type, data: hex(b), expected: view(P.decodeAny(type, Uint8Array.from(b))) });
  }
}

/* Restlaufzeit mit Glättung über mehrere Meldungen (auch lange Funkpausen) */
const smoothing = [];
for (let s = 0; s < 8; s++) {
  const state = {}; let now = 1000000; const steps = [];
  const realNow = Date.now;
  for (let i = 0; i < 12; i++) {
    const b = new Array(15).fill(0);
    setBits(b, 16, 16, 1250); setBits(b, 48, 16, 0xFFFF); setBits(b, 64, 2, 3);
    const amps = rnd(3) === 0 ? rnd(40) / 1000 : -rnd(30000) / 1000;
    setBits(b, 66, 22, Math.round(amps * 1000) < 0 ? 2 ** 22 + Math.round(amps * 1000) : Math.round(amps * 1000));
    setBits(b, 108, 10, 500 + rnd(501));
    now += rnd(6) === 0 ? 400000 : 1000 + rnd(30000);
    Date.now = () => now;
    steps.push({ now, data: hex(b), expected: view(P.decodeAny(2, Uint8Array.from(b), state)) });
  }
  Date.now = realNow;
  smoothing.push(steps);
}

/* JBD: Folgen mit einem Zell-Wächter je Folge, Rahmen in zufälligen Häppchen mit Müll davor */
const jbdFrame = (cmd, data) => {
  const f = [0xDD, cmd, 0, data.length, ...data];
  let s = 0; for (let i = 2; i < f.length; i++) s += f[i];
  const k = (0x10000 - s) & 0xFFFF;
  return [...f, k >> 8, k & 255, 0x77];
};
const u16 = v => [(v >> 8) & 255, v & 255];
const jbd = [];
for (let s = 0; s < 20; s++) {
  const state = {}, asm = new P.JbdAssembler(); let now = 5000000; const steps = [];
  for (let i = 0; i < 10; i++) {
    const current = rnd(2) === 0 ? rnd(90) - 45 : rnd(6000) - 3000;
    const basic = [...u16(1100 + rnd(400)), ...u16(current & 0xFFFF), ...u16(rnd(20000)), ...u16(20000), ...u16(rnd(500)),
      0, 0, 0, 0, ...u16(rnd(4) === 0 ? rnd(8192) : 0), 0, rnd(101), rnd(4) === 0 ? rnd(4) : 3, rnd(8) === 0 ? 0 : 4, 2,
      ...u16(2731 + rnd(400) - 100), ...u16(2731 + rnd(400) - 100)];
    const base = rnd(2) === 0 ? 3180 + rnd(80) : 2960 + rnd(80);
    const cells = [0, 1, 2, 3].map(() => (rnd(12) === 0 ? 0 : base + rnd(40)));
    let stream = [...bytes(rnd(3)), ...jbdFrame(3, basic), ...jbdFrame(4, cells.flatMap(u16))];
    if (rnd(8) === 0) { const broken = jbdFrame(3, basic); broken[broken.length - 2] ^= 1; stream = [...broken, ...stream]; }
    const chunks = [], frames = [];
    while (stream.length) { const c = stream.splice(0, 1 + rnd(25)); chunks.push(hex(c)); frames.push(...asm.push(c)); }
    now += rnd(10) === 0 ? 200000 : 30000 + rnd(80000);
    const b = frames.find(f => f.cmd === 3), z = frames.find(f => f.cmd === 4);
    steps.push({
      now, chunks, frames: frames.map(f => ({ cmd: f.cmd, data: hex(f.data) })),
      expected: b && z ? view(P.jbdView(P.decodeJbdBasic(b.data), P.decodeJbdCells(z.data), state, now)) : null
    });
  }
  jbd.push(steps);
}

/* SEM6000: Messung, Tag, Jahr in Häppchen; richtige, zu kleine Länge und falsche Prüfsumme */
const semRaw = (body, short, badSum) => {
  let s = 1; body.forEach(x => { s += x; });
  return [0x0F, body.length + 1 - (short ? 2 : 0), ...body, (s + (badSum ? 1 : 0)) & 255, 0xFF, 0xFF];
};
const sem = [];
for (let n = 0; n < 60; n++) {
  const short = rnd(3) === 0;
  const measure = semRaw([0x04, 0x00, rnd(2), rnd(20), rnd(256), rnd(256), 200 + rnd(50), rnd(16), rnd(256), 49 + rnd(3),
    ...(short ? [0, 0] : []), 0, 0, rnd(2), rnd(256)], short, rnd(10) === 0);
  const day = semRaw([0x0A, 0x00, ...Array.from({ length: 24 }, () => u16(rnd(900))).flat()], false, rnd(10) === 0);
  const year = semRaw([0x0C, 0x00, ...Array.from({ length: 12 }, () => [0, rnd(30), rnd(256), rnd(256)]).flat()], false, rnd(3) === 0);
  let stream = [...bytes(rnd(3)).filter(x => x !== 0x0F), ...measure, ...day, ...year];
  const asm = new P.SemAssembler(), chunks = [], frames = [];
  while (stream.length) { const c = stream.splice(0, 1 + rnd(20)); chunks.push(hex(c)); frames.push(...asm.push(c)); }
  const hour = rnd(24);
  const m = frames.find(f => f.cmd === 4), d = frames.find(f => f.cmd === 10), y = frames.find(f => f.cmd === 12);
  const meas = m ? P.decodeSemMeasure(m.data, m.newHw) : null;
  const dd = d ? P.decodeSemDay(d.data, hour) : null, yy = y ? P.decodeSemYear(y.data) : null;
  sem.push({
    hour, chunks,
    frames: frames.map(f => ({ cmd: f.cmd, data: hex(f.data), newHardware: f.newHw, loose: f.loose })),
    totalWh: meas ? meas.totalWh : null,
    expected: meas ? view(P.semView(meas, dd, yy)) : null
  });
}

(async () => {
  const crypto = [];
  for (let i = 0; i < 20; i++) {
    const key = bytes(16), plain = bytes(1 + rnd(40)), iv = i === 0 ? 0xFFFF : rnd(65536);
    const ck = await webcrypto.subtle.importKey('raw', Uint8Array.from(key), { name: 'AES-CBC' }, false, ['encrypt']);
    const out = await P.decryptPayload(webcrypto.subtle, ck, iv, Uint8Array.from(plain));
    crypto.push({ key: hex(key), iv, input: hex(plain), output: hex(out) });
  }
  console.log(JSON.stringify({ victron, smoothing, jbd, sem, crypto }));
})();
