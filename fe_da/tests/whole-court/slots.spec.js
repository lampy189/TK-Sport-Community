import { test, expect } from '@playwright/test';

async function browse(page, conflict = false) {
  const requests = [];
  const date = new Date(Date.now() + 86400000 + 7 * 3600000).toISOString().slice(0, 10);
  const base = { sportId: 1, sportName: 'Badminton', courtId: 3, courtName: 'Sân 3', sessionDate: date, capacity: 8, occupiedPlaces: 0, availableSlots: 8, priceVnd: 60000, status: 'Open' };
  const sessions = [8,10,12,14].map((hour,i) => ({ ...base, id: i+1, timeSlotId: i+1, startTime: `${String(hour).padStart(2,'0')}:00:00`, endTime: `${hour+2}:00:00`, occupiedPlaces: hour === 12 ? 1 : 0 }));
  await page.addInitScript(() => window.history.replaceState({ tkscHome: { role: 'player', active: 'Lịch social' } }, ''));
  await page.route('**/api/**', async route => {
    const path = new URL(route.request().url()).pathname;
    if (path === '/api/auth/me') return route.fulfill({ json: { id: 5, fullName: 'Người đặt sân', role: 'Player', selectedVenueId: 1, centerSelectionEnabled: true } });
    if (path === '/api/auth/csrf') return route.fulfill({ json: { token: 'csrf' } });
    if (path === '/api/sessions') return route.fulfill({ json: sessions });
    if (path === '/api/sessions/time-slots') return route.fulfill({ json: sessions.map(s => ({ id:s.id,startTime:s.startTime,endTime:s.endTime })) });
    if (path === '/api/sessions/court-bookings') {
      requests.push(route.request().postDataJSON());
      if (conflict) {
        sessions[1].occupiedPlaces = 1;
        return route.fulfill({ status:409, json: { message: 'Slot vừa có người đặt. Vui lòng chọn lại.' } });
      }
      sessions[0].occupiedPlaces = 8; sessions[1].occupiedPlaces = 8;
      return route.fulfill({ json: { success:true,orderId:71,amountVnd:960000,expiresAt:new Date(Date.now()+900000).toISOString() } });
    }
    return route.fulfill({ json: [] });
  });
  await page.goto('/player/home');
  return requests;
}

test('browse exposes empty slots, hides occupied slot, joins adjacent slots with referee choice', async ({ page }) => {
  const requests = await browse(page);
  const rental = page.getByRole('region', { name: 'Thuê sân riêng' });
  await expect(rental.getByRole('button', { name: /08:00 Còn trống/ })).toBeVisible();
  await expect(rental.getByRole('button', { name: /12:00 Còn trống/ })).toHaveCount(0);
  await rental.getByRole('button', { name: /08:00 Còn trống/ }).click();
  await expect(rental.getByRole('button', { name: /6 giờ/ })).toHaveCount(0);
  await rental.getByRole('button', { name: /4 giờ/ }).click();
  await rental.getByRole('checkbox', { name: 'Cần trọng tài' }).check();
  await expect(rental).toContainText('2 slot · 960.000');
  await page.setViewportSize({ width:390,height:844 });
  await rental.screenshot({ path:'test-results/court-slots-mobile.png' });
  await rental.getByRole('button', { name:'Đặt sân riêng', exact:true }).click();
  await expect(rental.getByRole('button', { name:'Tiếp tục thanh toán qua payOS' })).toBeVisible();
  expect(requests).toEqual([{ sessionIds:[1,2],needsReferee:true }]);
});

test('conflict refreshes empty slots without continuing to payment', async ({ page }) => {
  await browse(page,true);
  const rental = page.getByRole('region', { name:'Thuê sân riêng' });
  await rental.getByRole('button', { name:/08:00 Còn trống/ }).click();
  await rental.getByRole('button', { name:/4 giờ/ }).click();
  await rental.getByRole('button', { name:'Đặt sân riêng',exact:true }).click();
  await expect(rental.getByRole('alert')).toContainText('vừa có người đặt');
  await expect(rental.getByRole('button', { name:/10:00 Còn trống/ })).toHaveCount(0);
  await expect(rental.getByRole('button', { name:'Tiếp tục thanh toán qua payOS' })).toHaveCount(0);
});
