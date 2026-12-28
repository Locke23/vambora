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
  await page.click('[data-k=corpo]'); await expect(page.getByText('18,4%')).toBeVisible();
});
test('abre sem internet', async ({ page, context }) => {
  await page.goto('/'); await page.evaluate(() => navigator.serviceWorker.ready); await page.waitForFunction(() => navigator.serviceWorker.controller);
  await context.setOffline(true); await page.reload(); await expect(page.locator('h1')).toHaveText('Hoje');
});
