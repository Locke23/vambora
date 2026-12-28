/**
 * Recebe os dados do relógio, guarda nesta planilha e entrega ao PWA. Também guarda o backup diário do PWA.
 * Roda na sua conta Google. A linha abaixo limita o acesso do script a esta planilha, sem ver o resto do Drive.
 * @OnlyCurrentDoc
 */
const FIELDS = ['steps', 'dist', 'kcal', 'floors', 'elev', 'hr', 'hr5', 'sleep', 'hrv', 'skin', 'spo2', 'bia', 'workouts'];
const HEAD = ['data', 'enviado', 'passos', 'km', 'kcal', 'sono (h)', 'repouso', 'HRV', 'SpO2', 'gordura %', 'músculo kg', 'treino (min)', 'json'];
const KEEP = 30, PART = 45000, PARTS = 9; // backup: dias guardados, e pedaços que cabem numa célula (limite de 50 mil)
const DATE = /^\d{4}-(0[1-9]|1[0-2])-(0[1-9]|[12]\d|3[01])$/;

/** Rode uma vez pelo editor. Os tokens aparecem no registro de execução. */
function setup() {
  const p = PropertiesService.getScriptProperties();
  ['WRITE_TOKEN', 'READ_TOKEN'].forEach(k => { if (!p.getProperty(k)) p.setProperty(k, (Utilities.getUuid() + Utilities.getUuid()).replace(/-/g, '')); });
  sheet_();
  console.log('WRITE_TOKEN (relógio): ' + p.getProperty('WRITE_TOKEN'));
  console.log('READ_TOKEN (PWA): ' + p.getProperty('READ_TOKEN'));
}

// O Apps Script responde sempre com HTTP 200: o erro vai no corpo.
function doPost(e) {
  let r;
  try { r = handle_(JSON.parse(e.postData.contents)); } catch (x) { console.error(x); r = { ok: false, error: 'invalid' }; }
  return ContentService.createTextOutput(JSON.stringify(r)).setMimeType(ContentService.MimeType.JSON);
}

function handle_(b) {
  const p = PropertiesService.getScriptProperties(), is = k => !!p.getProperty(k) && b.token === p.getProperty(k);
  if (b.op === 'write') return is('WRITE_TOKEN') ? write_(b.days) : { ok: false, error: 'token' };
  if (b.op === 'read') return is('READ_TOKEN') ? read_(b.from, b.to) : { ok: false, error: 'token' };
  if (b.op === 'save') return is('READ_TOKEN') ? save_(b.date, b.data) : { ok: false, error: 'token' };
  if (b.op === 'load') return is('READ_TOKEN') ? load_(b.date) : { ok: false, error: 'token' };
  return { ok: false, error: 'op' };
}

function sheet_() {
  const ss = SpreadsheetApp.getActiveSpreadsheet();
  let s = ss.getSheetByName('dias');
  if (!s) {
    s = ss.insertSheet('dias');
    s.getRange('A:A').setNumberFormat('@'); // texto, senão a planilha converte a data
    s.getRange(1, 1, 1, HEAD.length).setValues([HEAD]);
    s.setFrozenRows(1);
  }
  return s;
}

function rows_(s) {
  const n = s.getLastRow() - 1;
  if (n < 1) return [];
  const d = s.getRange(2, 1, n, 1).getDisplayValues(), j = s.getRange(2, HEAD.length, n, 1).getValues();
  return d.map((x, i) => ({ date: x[0], json: j[i][0] }));
}

/** Repetir o envio não duplica: cada data tem uma linha, e só um envio mais novo a altera. */
function write_(days) {
  if (!Array.isArray(days) || days.length > 70 || days.some(d => !d || !DATE.test(d.date) || !Number.isFinite(d.at))) return { ok: false, error: 'days' };
  const lock = LockService.getScriptLock();
  if (!lock.tryLock(20000)) return { ok: false, error: 'busy' };
  try {
    const s = sheet_(), at = {}, old = {};
    rows_(s).forEach((r, i) => { at[r.date] = i + 2; old[r.date] = JSON.parse(r.json); });
    let next = s.getLastRow() + 1, saved = 0;
    days.forEach(d => {
      const o = old[d.date] || {};
      if (o.at > d.at) return;
      const m = Object.assign({}, o, { date: d.date, at: d.at });
      FIELDS.forEach(k => { if (d[k] != null) m[k] = d[k]; }); // campo ausente mantém o valor anterior
      s.getRange(at[d.date] || (at[d.date] = next++), 1, 1, HEAD.length).setValues([line_(m)]);
      old[d.date] = m; saved++;
    });
    return { ok: true, saved: saved };
  } finally { SpreadsheetApp.flush(); lock.releaseLock(); }
}

function line_(m) {
  const n = v => Number.isFinite(v) ? Math.round(v * 10) / 10 : '', b = m.bia || {};
  return [m.date, new Date(m.at), n(m.steps), n(m.dist / 1000), n(m.kcal), n(m.sleep && m.sleep.min / 60), n(m.hr && m.hr.rest), n(m.hrv), n(m.spo2),
    n(b.fatPct), n(b.muscleKg), n((m.workouts || []).reduce((t, w) => t + (Number(w.min) || 0), 0)), JSON.stringify(m)];
}

function read_(from, to) {
  if (!DATE.test(from) || !DATE.test(to) || from > to) return { ok: false, error: 'range' };
  return { ok: true, days: rows_(sheet_()).filter(r => r.date >= from && r.date <= to).map(r => { const d = JSON.parse(r.json); delete d.hr5; return d; }) };
}

function backup_() {
  const ss = SpreadsheetApp.getActiveSpreadsheet();
  let s = ss.getSheetByName('backup');
  if (!s) {
    s = ss.insertSheet('backup');
    s.getRange('A:K').setNumberFormat('@');
    s.getRange(1, 1, 1, 3).setValues([['data', 'enviado', 'conteúdo (não edite)']]);
    s.setFrozenRows(1);
  }
  return s;
}
function dates_(s) { const n = s.getLastRow() - 1; return n < 1 ? [] : s.getRange(2, 1, n, 1).getDisplayValues().map(x => x[0]); }

/** Uma linha por dia. O envio seguinte do mesmo dia substitui o anterior, e ficam os últimos 30 dias. */
function save_(date, data) {
  if (!DATE.test(date) || typeof data !== 'string' || data.length > PART * PARTS) return { ok: false, error: 'data' };
  const o = JSON.parse(data);
  if (!o || typeof o.h !== 'object' || !Array.isArray(o.w)) return { ok: false, error: 'data' };
  const lock = LockService.getScriptLock();
  if (!lock.tryLock(20000)) return { ok: false, error: 'busy' };
  try {
    const s = backup_(), all = dates_(s), i = all.indexOf(date), row = [date, new Date().toISOString()];
    // O "|" impede a planilha de ler um pedaço como número, data ou fórmula.
    for (let k = 0; k < PARTS; k++) row.push(k * PART < data.length ? '|' + data.slice(k * PART, (k + 1) * PART) : '');
    s.getRange(i < 0 ? all.length + 2 : i + 2, 1, 1, row.length).setValues([row]);
    if (i < 0 && all.length >= KEEP) s.deleteRow(all.indexOf(all.slice().sort()[0]) + 2);
    return { ok: true };
  } finally { SpreadsheetApp.flush(); lock.releaseLock(); }
}

/** Sem data, devolve o mais recente. Sem nenhum backup, data vem nulo. */
function load_(date) {
  const s = backup_(), all = dates_(s), dates = all.slice().sort().reverse(), d = date || dates[0], i = all.indexOf(d);
  if (i < 0) return date ? { ok: false, error: 'range' } : { ok: true, data: null, dates: [] };
  const v = s.getRange(i + 2, 1, 1, 2 + PARTS).getValues()[0];
  return { ok: true, date: d, at: v[1], data: v.slice(2).map(x => String(x).slice(1)).join(''), dates: dates };
}
