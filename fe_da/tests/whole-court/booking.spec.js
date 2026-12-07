import { test, expect } from '@playwright/test';

async function sessionPage(page, occupied = 0, conflict = false) {
  const requests = [];
  const date = new Date(Date.now() + 86400000 + 7 * 3600000).toISOString().slice(0, 10);
  const summary = { id: 1, sportId: 1, sportCode: 'BADMINTON', sportName: 'Badminton', courtId: 3, courtName: 'Sân 3', venueName: 'Vĩnh Phúc', venueId: 1, timeSlotId: 2, startTime: '18:00:00', endTime: '20:00:00', timeLabel: '18:00 - 20:00', sessionDate: date, band: null, capacity: 8, occupiedPlaces: occupied, availableSlots: 8 - occupied, priceVnd: 60000, status: 'Open' };
  await page.addInitScript(() => window.history.replaceState({ tkscHome: { role: 'player', active: 'Chi tiết buổi chơi', sessionId: 1 } }, ''));
  await page.route('**/api/**', async route => {
    const path = new URL(route.request().url()).pathname;
    let body;
    if (path === '/api/auth/me') body = { id: 5, fullName: 'Người đặt sân', role: 'Player', selectedVenueId: 1, centerSelectionEnabled: true, centerRequired: false };
    else if (path === '/api/auth/csrf') body = { token: 'test-csrf' };
    else if (path === '/api/sessions/1') body = { summary, publicParticipants: [] };
    else if (path === '/api/sessions/court-bookings') {
      const request = route.request().postDataJSON(); requests.push(request);
      if (conflict) {
        summary.occupiedPlaces = 1; summary.availableSlots = 7;
        return route.fulfill({ status: 409, json: { code: 'WHOLE_COURT_UNAVAILABLE', message: 'Chỉ bao sân khi chưa có người mua vé hoặc giữ chỗ.' } });
      }
      summary.occupiedPlaces = 8; summary.availableSlots = 0;
      body = { success: true, orderId: 71, orderCode: 'SBO-COURT-test', ticketId: 70, ticketCode: 'GRP-test', quantity: 8, wholeCourt: true, amountVnd: 480000, expiresAt: new Date(Date.now() + 900000).toISOString() };
    } else return route.fulfill({ status: 503, json: { message: `Ngoài phạm vi kiểm thử: ${path}` } });
    return route.fulfill({ json: body });
  });
  await page.goto('/player/home');
  await expect(page.getByRole('radio', { name: 'Bao sân', exact: true })).toBeVisible();
  return requests;
}

test('reserve exactly one empty court using all session places and existing payOS checkout', async ({ page }) => {
  const requests = await sessionPage(page);
  await page.getByRole('radio', { name: 'Bao sân', exact: true }).check();
  await expect(page.locator('.booking-price')).toContainText('480.000');
  await expect(page.locator('.booking-price')).toContainText('/ toàn sân');
  await expect(page.getByText('Bao riêng Sân 3 trong khung giờ 18:00 - 20:00.')).toBeVisible();
  await page.setViewportSize({ width: 390, height: 844 });
  await page.locator('.detail-booking').screenshot({ path: 'test-results/whole-court-mobile.png' });
  await page.getByRole('button', { name: 'Đặt bao sân', exact: true }).click();
  await expect(page.getByRole('heading', { name: 'Đã giữ toàn bộ Sân 3' })).toBeVisible();
  expect(requests).toEqual([{ sessionIds: [1], needsReferee: false }]);
  await expect(page.getByRole('button', { name: 'Tiếp tục thanh toán qua payOS' })).toBeVisible();
});

test('an occupied session disables whole-court selection while keeping individual tickets available', async ({ page }) => {
  await sessionPage(page, 1);
  await expect(page.getByRole('radio', { name: 'Bao sân', exact: true })).toBeDisabled();
  await expect(page.getByRole('radio', { name: 'Vé lẻ', exact: true })).toBeChecked();
  await expect(page.getByRole('button', { name: 'Đăng ký buổi chơi' })).toBeEnabled();
});

test('a competing hold refreshes occupancy and cannot silently downgrade whole court to remaining seats', async ({ page }) => {
  const requests = await sessionPage(page, 0, true);
  await page.getByRole('radio', { name: 'Bao sân', exact: true }).check();
  await page.getByRole('button', { name: 'Đặt bao sân', exact: true }).click();
  await expect(page.getByRole('heading', { name: 'Chỗ còn lại không đủ' })).toBeVisible();
  await expect(page.getByRole('button', { name: 'Đặt bao sân', exact: true })).toBeDisabled();
  expect(requests).toHaveLength(1);
  await page.getByRole('radio', { name: 'Vé lẻ', exact: true }).check();
  await expect(page.getByRole('button', { name: 'Đăng ký buổi chơi' })).toBeEnabled();
});
