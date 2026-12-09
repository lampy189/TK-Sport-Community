import { test, expect } from '@playwright/test';
import { mkdir } from 'node:fs/promises';
import { env } from 'node:process';
const evidence=env.DUC_EVIDENCE_DIR || '../docs/evidence/ui-his-qa-20261116';
for (const width of [1440, 390, 320]) test(`overall assessment at ${width}px`, async ({ page }) => {
  const form = { id: 1, playerId: 1, status: 'draft', revision: 1, totalScore: null, currentScore: 35, currentBand: 'B2' };
  const comment = width === 320 ? "" : "Giữ nhịp tốt, cần hồi vị nhanh hơn.";
  await page.setViewportSize({ width, height: 900 });
  await page.clock.setFixedTime(new Date('2026-11-16T12:00:00Z'));
  await page.route('**/api/**', route => {
    const request = route.request();
    const path = new URL(request.url()).pathname;
    if (path.endsWith('/csrf')) return route.fulfill({ json: { token: 'fixture' } });
    if (path.endsWith('/sessions')) return route.fulfill({ json: [
      { id: 1, name: 'Cầu lông', court: 'Sân kiểm thử', sessionDate: '2026-11-16', startTime: '18:00', endTime: '20:00' }
    ] });
    if (path.endsWith('/attendees')) return route.fulfill({ json: [
      { playerId: 1, name: 'Người chơi kiểm thử', profileId: 1 }
    ] });
    if (path.endsWith('/appeals')) return route.fulfill({ json: [] });
    if (request.method() === 'PUT') {
      expect(request.postDataJSON()).toEqual({ revision: 1, overallScore: 7, comment });
      return route.fulfill({ json: { ...form, revision: 2, totalScore: 65, bandResult: 'B4', comment } });
    }
    if (path.endsWith('/publish')) {
      expect(request.postDataJSON()).toEqual({ revision: 2, expectedScore: 35, expectedBand: 'B2' });
      return route.fulfill({ json: { ...form, status: 'published', totalScore: 65, bandResult: 'B4', currentScore: 65, currentBand: 'B4', comment } });
    }
    return route.fulfill({ json: form });
  });
  await page.goto('/tests/duc/?screen=assessment');
  await page.getByLabel('Chọn ngày để xem tuần').fill('2026-11-16');
  await page.getByRole('button', { name: /Chọn buổi đánh giá/ }).click();
  await page.getByRole('button', { name: /Chấm điểm Người chơi kiểm thử/ }).click();
  const score = page.getByRole('slider', { name: 'Điểm (1–10)' });
  await expect(score).toBeVisible();
  await expect(page.getByRole('combobox')).toHaveCount(0);
  await expect(page.getByRole('button', { name: 'Công bố điểm' })).toBeDisabled();
  await score.press('ArrowRight');
  await score.press('ArrowRight');
  await expect(score).toHaveValue('7');
  await page.getByRole('textbox', { name: /Nhận xét/ }).fill(comment);
  expect((await score.boundingBox()).height).toBeGreaterThanOrEqual(44);
  expect(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth)).toBe(true);
  await page.getByRole('button', { name: 'Công bố điểm' }).click();
  await expect(page.getByRole('status')).toContainText('Đã công bố điểm.');
  if (comment) await expect(page.getByText(comment, { exact: true })).toBeVisible();
  else await expect(page.getByText('Nhận xét của trọng tài')).toHaveCount(0);
});

test('ticket history filters type, payer and refund without overflow',async({page})=>{
  await page.setViewportSize({width:390,height:844});
  await page.addInitScript(()=>{window.__tickets=[
    {id:1,orderId:1,orderCode:'SOC-TEST',status:'cancelled',ticketKind:'remaining',holderName:'Người giữ (fixture)',payerName:'Người trả (fixture)',paidForOther:true,amountVnd:40000,refundStatus:'processing',refundAmountVnd:40000,payments:[{id:1,referenceCode:'FIXTURE-REFERENCE',amountVnd:40000,status:'confirmed'}],history:[{sequence:1,label:'Đã hủy vé'},{sequence:2,label:'Đã ghi chứng từ tiền ra, chờ xác minh'}]},
    {id:2,orderId:2,status:'cancelled',ticketKind:'social',holderName:'Người khác (fixture)',amountVnd:50000}
  ];});
  await page.route('**/api/**',r=>r.fulfill({json:[]}));
  await page.goto('/tests/duc/?screen=ticket-history');
  await expect(page.locator('.ticket-stub')).toHaveCount(2);
  for(const kind of ['remaining','refund']){await page.getByLabel('Loại vé').selectOption(kind);await expect(page.locator('.ticket-stub')).toHaveCount(1);}
  await page.getByRole('button',{name:'Chi tiết vé'}).click();
  await expect(page.getByLabel('Diễn biến trạng thái')).toContainText('chờ xác minh');
  await expect(page.getByLabel('Chứng từ thanh toán')).toContainText('FIXTURE-REFERENCE');
  expect(await page.evaluate(()=>document.documentElement.scrollWidth<=innerWidth)).toBe(true);
  await mkdir(evidence,{recursive:true});await page.screenshot({path:`${evidence}/ticket-history-mobile.png`,fullPage:true});
});
test('goods history handles network failure then retry and terminal statuses',async({page})=>{
  let failed=true;
  await page.route('**/api/**',route=>failed?route.abort('internetdisconnected'):route.fulfill({json:[{id:1,orderCode:'GOODS-FIXTURE',status:'Cancelled',paymentState:'Cancelled',lines:[],totalAmount:1000}]}));
  await page.goto('/tests/duc/?screen=goods-history');
  await expect(page.getByRole('alert')).toBeVisible();failed=false;
  await page.getByRole('button',{name:'Cập nhật'}).click();
  await expect(page.locator('.my-order-list')).toContainText('Đã hủy');
  await expect(page.locator('.my-order-list')).not.toContainText('Chờ thanh toán');
});
