import { test, expect } from '@playwright/test';

const API = 'https://script.google.com/macros/s/teste/exec';
const day = { date: '2027-01-06', steps: 9120, hr: { min: 49, max: 171, rest: 54 }, sleep: { min: 447, start: '2027-01-06T01:20:00Z', end: '2027-01-06T09:00:00Z' }, bia: { fatPct: 18.4, muscleKg: 36.2 }, workouts: [{ type: 'strength', min: 58, kcal: 410, avg: 128, max: 171 }] };
const saved = p => p.evaluate(() => JSON.parse(localStorage.vambora));
let erros;
test.beforeEach(async ({ page }) => { erros = []; page.on('pageerror', e => erros.push(e.message)); await page.clock.install({ time: new Date('2027-01-06T15:00:00Z') }); });
test.afterEach(() => expect(erros).toEqual([]));

test('abas abrem sem rolagem lateral', async ({ page }) => {
  await page.goto('/');
  for (const k of ['semana', 'corpo', 'marmitas', 'metas', 'hoje']) {
    await page.click(`[data-k=${k}]`);
    expect(await page.evaluate(() => document.documentElement.scrollWidth)).toBeLessThanOrEqual(390);
  }
});
test('hábito e peso continuam salvos', async ({ page }) => {
  await page.goto('/'); await page.click('[data-id=agua]'); await page.click('[data-k=corpo]');
  await page.fill('#kg', '80,5'); await page.click('#wf button'); await page.reload();
  const s = await saved(page); expect(s.h['2027-01-06'].agua).toBe(1); expect(s.w[0].kg).toBe(80.5);
});
test('backup restaura e não leva o token', async ({ page, context }) => {
  await context.grantPermissions(['clipboard-read', 'clipboard-write']); await page.goto('/');
  await page.click('[data-a=cfg]'); await page.fill('[data-p=token]', 'segredo'); await page.press('[data-p=token]', 'Tab'); await page.click('[data-a=copy]');
  const t = await page.evaluate(() => navigator.clipboard.readText()); expect(t).not.toContain('segredo');
  await page.fill('#pst', t); await page.click('[data-a=paste]'); await expect(page.locator('#toast')).toHaveText('Dados restaurados');
  expect((await saved(page)).api.token).toBe('segredo');
});
test('data importante aparece em Hoje', async ({ page }) => {
  await page.goto('/'); await page.click('[data-a=cfg]'); await page.fill('[data-m=n]', 'a <b>prova</b>'); await page.fill('[data-m=d]', '2027-01-16'); await page.press('[data-m=d]', 'Tab'); await page.click('[data-a=close]');
  await expect(page.locator('.hero')).toContainText('10 dias até a <b>prova</b>');
});
test('relógio marca hábitos e respeita quem desmarca', async ({ page, context }) => {
  await context.route(API, r => { const b = JSON.parse(r.request().postData()); r.fulfill({ headers: { 'access-control-allow-origin': '*' }, json: b.op === 'read' && b.token === 'tk' ? { ok: true, days: [day] } : { ok: false, error: 'token' } }); });
  await page.goto('/'); await page.click('[data-a=cfg]'); await page.fill('[data-p=url]', API); await page.fill('[data-p=token]', 'errado'); await page.press('[data-p=token]', 'Tab');
  await page.click('[data-a=pull]'); await expect(page.locator('#toast')).toHaveText('Token recusado');
  await page.fill('[data-p=token]', 'tk'); await page.press('[data-p=token]', 'Tab'); await page.click('[data-a=pull]'); await expect(page.locator('#toast')).toHaveText('Relógio atualizado'); await page.click('[data-a=close]');
  const h = (await saved(page)).h; expect(h['2027-01-06'].treino).toBe(1); expect(h['2027-01-05'].sono).toBe(1);
  await page.click('[data-id=treino]'); await page.reload(); await expect(page.getByText('9.120')).toBeVisible();
  await expect(page.locator('[data-id=treino]')).toHaveAttribute('aria-pressed', 'false');
  await page.click('[data-k=corpo]'); await expect(page.locator('.big', { hasText: '18,4%' })).toBeVisible();
});
test('abre sem internet', async ({ page, context }) => {
  await page.goto('/'); await page.evaluate(() => navigator.serviceWorker.ready); await page.waitForFunction(() => navigator.serviceWorker.controller);
  await context.setOffline(true); await page.reload(); await expect(page.locator('h1')).toHaveText('Hoje');
});

// Drive simulado: relógio e backup.
const drive = (days = [], bk = {}) => async r => {
  const b = JSON.parse(r.request().postData()), out = j => r.fulfill({ headers: { 'access-control-allow-origin': '*' }, json: j });
  if (b.token !== 'tk') return out({ ok: false, error: 'token' });
  if (b.op === 'read') return out({ ok: true, days });
  if (b.op === 'save') { bk[b.date] = b.data; return out({ ok: true }); }
  if (b.op === 'load') { const dates = Object.keys(bk).sort().reverse(), d = b.date || dates[0]; return out({ ok: true, date: d, data: bk[d] ?? null, dates }); }
};
const connect = async page => { await page.click('[data-a=cfg]'); await page.fill('[data-p=url]', API); await page.fill('[data-p=token]', 'tk'); await page.press('[data-p=token]', 'Tab'); await page.click('[data-a=pull]'); };
const seed = (page, o) => page.addInitScript(o => { if (!localStorage.vambora) localStorage.vambora = JSON.stringify(o); }, o);
const iso = n => new Date(Date.UTC(2027, 0, 6 + n)).toISOString().slice(0, 10);

test('backup automático, sem token nem dados do relógio', async ({ page, context }) => {
  const bk = {}; await context.route(API, drive([day], bk)); await page.goto('/'); await connect(page);
  await expect.poll(() => Object.keys(bk).length).toBe(1); await page.click('[data-a=close]');
  await page.click('[data-id=agua]'); await page.clock.runFor(16000); await expect.poll(() => bk['2027-01-06']).toContain('"agua":1');
  expect(bk['2027-01-06']).not.toContain('"tk"'); expect(bk['2027-01-06']).not.toContain('9120');
});
test('aparelho novo pergunta antes e restaura', async ({ page, context }) => {
  const old = JSON.stringify({ v: 1, h: { '2027-01-05': { agua: 1 } }, w: [{ d: '2027-01-02', kg: 81 }], hab: [{ id: 'agua', n: 'Água', c: 'viagem', d: [2] }], books: [] }), bk = { '2027-01-05': old };
  await context.route(API, drive([], bk)); await page.goto('/'); await connect(page); await page.click('[data-a=close]');
  await expect(page.getByRole('heading', { name: 'Há um backup no Drive' })).toBeVisible(); await page.click('[data-id=leitura]'); await page.clock.runFor(16000); expect(Object.keys(bk)).toEqual(['2027-01-05']);
  await page.click('[data-a=take]'); await expect(page.locator('#toast')).toHaveText('Dados restaurados');
  const s = await saved(page); expect(s.w[0].kg).toBe(81); expect(s.api).toEqual({ url: API, token: 'tk' });
});
test('script antigo avisa que falta atualizar', async ({ page, context }) => {
  await context.route(API, r => { const b = JSON.parse(r.request().postData()); r.fulfill({ headers: { 'access-control-allow-origin': '*' }, json: b.op === 'read' ? { ok: true, days: [] } : { ok: false, error: 'op' } }); });
  await page.goto('/'); await connect(page); await expect(page.locator('#cst')).toHaveText('Atualize o Apps Script para ativar o backup');
});

const hab = [{ id: 'treino', n: 'Treino', c: 'treino', d: [2, 3, 4, 5, 6] }, { id: 'marmita', n: 'Marmita', c: 'comida', d: [0, 1, 2, 3, 4] }];
const feito = Object.fromEntries([...Array(40)].map((_, i) => [iso(-i), { treino: 1, marmita: 1 }]));
const wd = (rest = 54, now = rest) => Object.fromEntries([...Array(30)].map((_, i) => [iso(-i), { date: iso(-i), steps: 9000, sleep: { min: 440 + i % 5 * 8 }, hr: { rest: i < 7 ? now : rest } }]));
const base = o => ({ v: 1, h: feito, w: [], hab, books: [], wd: wd(), ...o });
const peso = (...l) => l.map(([n, kg, cm]) => ({ d: iso(n), kg, cm }));
for (const [nome, o, titulo] of [
  ['peso parado', { w: peso([-14, 81, 90], [0, 81, 90]) }, 'Peso parado há 2 semanas'],
  ['cintura caindo', { w: peso([-14, 81, 90], [0, 81, 88.5]) }, 'Está funcionando'],
  ['no ritmo', { w: peso([-14, 81], [0, 80.3]) }, 'No ritmo'],
  ['rápido demais', { w: peso([-14, 81], [0, 79]) }, 'Está caindo rápido demais'],
  ['rotina falhando', { h: {}, w: peso([-14, 81], [0, 81]) }, 'Primeiro a rotina'],
  ['repouso alto', { w: peso([-14, 81], [0, 81]), wd: wd(54, 60) }, 'Descanse antes de apertar'],
  ['sem peso', {}, 'Registre o peso toda semana'],
]) test('sugestão: ' + nome, async ({ page }) => {
  await seed(page, base(o)); await page.goto('/#semana'); await page.click('[data-k=resumo]'); await expect(page.locator('h3').first()).toHaveText(titulo);
});
test('gráficos mostram o valor do dia ao tocar', async ({ page }) => {
  await seed(page, base({})); await page.goto('/#corpo'); const c = page.locator('.tc[data-k=sono]'); await c.scrollIntoViewIfNeeded(); const antes = await page.locator('#tl-sono').textContent();
  await c.hover({ position: { x: 100, y: 30 } }); await expect(page.locator('#tl-sono')).not.toHaveText(antes);
  expect(await page.evaluate(() => document.documentElement.scrollWidth)).toBeLessThanOrEqual(390);
});
