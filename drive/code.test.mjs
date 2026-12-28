import test from 'node:test';
import assert from 'node:assert/strict';
import vm from 'node:vm';
import { readFileSync } from 'node:fs';
const G = [], P = {}; let n = 0, made = false;
const range = (r, c, h = 1, w = 1) => ({ setNumberFormat() {}, setValues(v) { v.forEach((x, i) => { (G[r - 1 + i] ??= []).splice(c - 1, w, ...x); }); },
  getValues: () => G.slice(r - 1, r - 1 + h).map(x => x.slice(c - 1, c - 1 + w)), getDisplayValues: () => G.slice(r - 1, r - 1 + h).map(x => x.slice(c - 1, c - 1 + w).map(String)) });
const S = { getRange: (a, ...b) => typeof a == 'string' ? range(1, 1) : range(a, ...b), setFrozenRows() {}, getLastRow: () => G.length };
const cx = vm.createContext({ console: { log() {}, error() {} }, Utilities: { getUuid: () => 'u-' + n++ }, LockService: { getScriptLock: () => ({ tryLock: () => true, releaseLock() {} }) },
  PropertiesService: { getScriptProperties: () => ({ getProperty: k => P[k] ?? null, setProperty: (k, v) => { P[k] = v; } }) },
  SpreadsheetApp: { flush() {}, getActiveSpreadsheet: () => ({ getSheetByName: () => made ? S : null, insertSheet: () => (made = true, S) }) },
  ContentService: { MimeType: { JSON: 1 }, createTextOutput: t => ({ setMimeType: () => t }) } });
vm.runInContext(readFileSync(new URL('./Code.gs', import.meta.url), 'utf8'), cx);
const call = b => JSON.parse(cx.doPost({ postData: { contents: typeof b == 'string' ? b : JSON.stringify(b) } }));
const w = (days, token = P.WRITE_TOKEN) => call({ op: 'write', token, days }), rd = (from, to, token = P.READ_TOKEN) => call({ op: 'read', token, from, to });
test('sem setup ninguém entra', () => { assert.equal(call({ op: 'read' }).error, 'token'); assert.equal(call({ op: 'read', token: null }).error, 'token'); });
test('tokens separados', () => { cx.setup(); assert.notEqual(P.WRITE_TOKEN, P.READ_TOKEN); assert.equal(w([], P.READ_TOKEN).error, 'token'); assert.equal(rd('2027-01-01', '2027-01-31', P.WRITE_TOKEN).error, 'token'); });
test('reenvio, ordem e campo ausente', () => {
  w([{ date: '2027-01-04', at: 10, steps: 5000, hrv: 40, x: 1, hr5: [1] }, { date: '2027-01-05', at: 10, steps: 1 }]);
  assert.equal(w([{ date: '2027-01-04', at: 20, steps: 9000 }]).saved, 1); assert.equal(w([{ date: '2027-01-04', at: 15, steps: 1 }]).saved, 0);
  assert.equal(G.length, 3);
  const d = rd('2027-01-04', '2027-01-04').days; assert.equal(d.length, 1); assert.deepEqual([d[0].steps, d[0].hrv, d[0].x, d[0].hr5], [9000, 40, undefined, undefined]);
});
test('entrada inválida', () => { assert.equal(call('{').error, 'invalid'); assert.equal(w([{ date: '2027-13-01', at: 1 }]).error, 'days'); assert.equal(rd('b', 'a').error, 'range'); });
