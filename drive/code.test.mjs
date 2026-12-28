import test from 'node:test';
import assert from 'node:assert/strict';
import vm from 'node:vm';
import { readFileSync } from 'node:fs';
const P = {}, T = {}; let n = 0;
const sheet = () => { const G = []; const range = (r, c, h = 1, w = 1) => ({ setNumberFormat() {}, setValues(v) { v.forEach((x, i) => { const l = G[r - 1 + i] ??= []; x.forEach((y, k) => { l[c - 1 + k] = y; }); }); },
  getValues: () => G.slice(r - 1, r - 1 + h).map(x => Array.from({ length: w }, (_, k) => x[c - 1 + k] ?? '')), getDisplayValues: () => G.slice(r - 1, r - 1 + h).map(x => Array.from({ length: w }, (_, k) => String(x[c - 1 + k] ?? ''))) });
  return { G, getRange: (a, ...b) => typeof a == 'string' ? range(1, 1) : range(a, ...b), setFrozenRows() {}, getLastRow: () => G.length, deleteRow: r => G.splice(r - 1, 1) }; };
const cx = vm.createContext({ console: { log() {}, error() {} }, Utilities: { getUuid: () => 'u-' + n++ }, LockService: { getScriptLock: () => ({ tryLock: () => true, releaseLock() {} }) },
  PropertiesService: { getScriptProperties: () => ({ getProperty: k => P[k] ?? null, setProperty: (k, v) => { P[k] = v; } }) },
  SpreadsheetApp: { flush() {}, getActiveSpreadsheet: () => ({ getSheetByName: k => T[k] ?? null, insertSheet: k => (T[k] = sheet()) }) },
  ContentService: { MimeType: { JSON: 1 }, createTextOutput: t => ({ setMimeType: () => t }) } });
vm.runInContext(readFileSync(new URL('./Code.gs', import.meta.url), 'utf8'), cx);
const call = b => JSON.parse(cx.doPost({ postData: { contents: typeof b == 'string' ? b : JSON.stringify(b) } }));
const w = (days, token = P.WRITE_TOKEN) => call({ op: 'write', token, days }), rd = (from, to, token = P.READ_TOKEN) => call({ op: 'read', token, from, to });
test('sem setup ninguém entra', () => { assert.equal(call({ op: 'read' }).error, 'token'); assert.equal(call({ op: 'read', token: null }).error, 'token'); });
test('tokens separados', () => { cx.setup(); assert.notEqual(P.WRITE_TOKEN, P.READ_TOKEN); assert.equal(w([], P.READ_TOKEN).error, 'token'); assert.equal(rd('2027-01-01', '2027-01-31', P.WRITE_TOKEN).error, 'token'); });
test('reenvio, ordem e campo ausente', () => {
  w([{ date: '2027-01-04', at: 10, steps: 5000, hrv: 40, x: 1, hr5: [1] }, { date: '2027-01-05', at: 10, steps: 1 }]);
  assert.equal(w([{ date: '2027-01-04', at: 20, steps: 9000 }]).saved, 1); assert.equal(w([{ date: '2027-01-04', at: 15, steps: 1 }]).saved, 0);
  assert.equal(T.dias.G.length, 3);
  const d = rd('2027-01-04', '2027-01-04').days; assert.equal(d.length, 1); assert.deepEqual([d[0].steps, d[0].hrv, d[0].x, d[0].hr5], [9000, 40, undefined, undefined]);
});
test('entrada inválida', () => { assert.equal(call('{').error, 'invalid'); assert.equal(w([{ date: '2027-13-01', at: 1 }]).error, 'days'); assert.equal(rd('b', 'a').error, 'range'); });
const S = { h: { '2027-01-04': { agua: 1 } }, w: [] }, sv = (date, o = S, token = P.READ_TOKEN) => call({ op: 'save', token, date, data: typeof o == 'string' ? o : JSON.stringify(o) }), ld = date => call({ op: 'load', token: P.READ_TOKEN, date });
test('backup: vazio, grande, substitui o dia e o relógio não acessa', () => {
  assert.deepEqual(ld(), { ok: true, data: null, dates: [] });
  const big = { ...S, x: '=1'.repeat(60000) }; assert.equal(sv('2027-01-04', big).ok, true); assert.deepEqual(JSON.parse(ld().data), big);
  sv('2027-01-04'); assert.deepEqual(JSON.parse(ld().data), S); assert.equal(T.backup.G.length, 2);
  assert.equal(sv('2027-01-05', S, P.WRITE_TOKEN).error, 'token'); assert.equal(call({ op: 'load', token: P.WRITE_TOKEN }).error, 'token');
  assert.equal(sv('2027-01-05', '[]').error, 'data'); assert.equal(sv('2027-01-05', '{').error, 'invalid'); assert.equal(ld('2026-01-01').error, 'range');
});
test('backup: guarda 30 dias', () => { for (let i = 1; i <= 35; i++) sv(new Date(Date.UTC(2027, 1, i)).toISOString().slice(0, 10)); const d = ld().dates; assert.equal(d.length, 30); assert.equal(d[0], '2027-03-07'); assert.equal(ld('2027-03-01').date, '2027-03-01'); });
