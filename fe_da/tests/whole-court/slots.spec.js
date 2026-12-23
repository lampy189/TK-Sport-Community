import { test, expect } from '@playwright/test';

async function browse(page, conflict = false, multiDate = false) {
  const requests = [];
  const date = new Date(Date.now() + 7 * 3600000).toISOString().slice(0, 10);
  const base = { sportId: 1, sportName: 'Badminton', courtId: 3, courtName: 'Sân 3', sessionDate: date, capacity: 8, occupiedPlaces: 0, availableSlots: 8, priceVnd: 60000, status: 'Open' };
  const sessions = [8,10,12,14].map((hour,i) => ({ ...base, id: i+1, timeSlotId: i+1, startTime: `${String(hour).padStart(2,'0')}:00:00`, endTime: `${hour+2}:00:00`, occupiedPlaces: hour === 12 ? 1 : 0 }));
  if (multiDate) {
    const next = new Date(Date.parse(date + 'T12:00:00Z') + 86400000).toISOString().slice(0,10);
    sessions.push({...sessions[0],id:5,sessionDate:next,courtId:4,courtName:'Sân 4'});
    sessions.push({...sessions[0],id:6,courtId:5,courtName:'Sân bận',occupiedPlaces:1});
  }
  await page.addInitScript(() => window.history.replaceState({ tkscHome: { role: 'player', active: 'Lịch social' } }, ''));
  await page.route('**/api/**', async route => {
    const path = new URL(route.request().url()).pathname;
    if (path === '/api/auth/me') return route.fulfill({ json: { id: 5, fullName: 'Người đặt sân', role: 'Player', selectedVenueId: 1, centerSelectionEnabled: true } });
    if (path === '/api/auth/csrf') return route.fulfill({ json: { token: 'csrf' } });
    if (path === '/api/sessions') { const dateFilter=new URL(route.request().url()).searchParams.get('date'); return route.fulfill({json:sessions.filter(s=>!dateFilter||s.sessionDate===dateFilter)}); }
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
  await page.clock.setFixedTime(new Date(date + 'T06:00:00+07:00'));
  await page.goto('/player/home');
  return requests;
}

test('compact selects expose available durations and a visible booking button on mobile', async ({ page }) => {
  const requests = await browse(page);
  await page.setViewportSize({width:390,height:844});
  const rental=page.getByRole('region',{name:'Thuê sân riêng'});
  const submit=rental.getByRole('button',{name:'Đặt sân',exact:true});
  await expect(submit).toBeVisible();
  await expect(submit).toBeDisabled();
  await expect(rental.getByLabel('Giờ bắt đầu').locator('option')).toHaveText(['Chọn giờ bắt đầu','08:00','10:00','14:00']);
  await rental.getByLabel('Giờ bắt đầu').selectOption('1');
  await expect(rental.getByLabel('Thời lượng thuê').locator('option')).toHaveText(['Chọn thời lượng','2 giờ · 08:00–10:00','4 giờ · 08:00–12:00']);
  await rental.getByLabel('Thời lượng thuê').selectOption('2');
  await rental.getByRole('checkbox',{name:'Cần trọng tài'}).check();
  await expect(rental).toContainText('960.000');
  await expect(submit).toBeEnabled();
  await submit.scrollIntoViewIfNeeded();
  await rental.screenshot({path:'test-results/court-select-mobile.png'});
  await submit.click();
  await expect(rental.getByRole('button',{name:'Tiếp tục thanh toán qua payOS'})).toBeVisible();
  expect(requests).toEqual([{sessionIds:[1,2],needsReferee:true}]);
});

test('changing start resets duration and conflict refreshes available slots', async ({ page }) => {
  await browse(page,true);
  const rental=page.getByRole('region',{name:'Thuê sân riêng'});
  await rental.getByLabel('Giờ bắt đầu').selectOption('1');
  await rental.getByLabel('Thời lượng thuê').selectOption('2');
  await rental.getByLabel('Giờ bắt đầu').selectOption('4');
  await expect(rental.getByRole('button',{name:'Đặt sân',exact:true})).toBeDisabled();
  await expect(rental.getByLabel('Thời lượng thuê').locator('option')).toHaveText(['Chọn thời lượng','2 giờ · 14:00–16:00']);
  await rental.getByLabel('Giờ bắt đầu').selectOption('1');
  await rental.getByLabel('Thời lượng thuê').selectOption('2');
  await rental.getByRole('button',{name:'Đặt sân',exact:true}).click();
  await expect(rental.getByRole('alert')).toContainText('vừa có người đặt');
  await expect(rental.getByLabel('Giờ bắt đầu').locator('option')).toHaveText(['Chọn giờ bắt đầu','08:00','14:00']);
  await expect(rental.getByRole('button',{name:'Đặt sân',exact:true})).toBeDisabled();
});

test('defaults to today and replaces cards when selecting another day', async ({page})=>{
  await browse(page,false,true);
  const rental=page.getByRole('region',{name:'Thuê sân riêng'});
  await expect(rental.locator('.rental-day')).toHaveCount(1);
  await expect(rental.getByRole('article',{name:'Sân bận',exact:true})).toHaveCount(0);
  await expect(rental.locator('.session-photo img')).toHaveCount(1);
  await expect(rental.getByLabel('Ngày thuê sân')).toHaveValue(new Date(Date.now()+7*3600000).toISOString().slice(0,10));
  const next=new Date(Date.now()+86400000+7*3600000).toISOString().slice(0,10);
  await rental.getByLabel('Ngày thuê sân').fill(next);
  await expect(rental.locator('.rental-day')).toHaveCount(1);
  await expect(rental.getByRole('article',{name:'Sân 4',exact:true})).toBeVisible();
  await expect(rental.getByRole('article',{name:'Sân 3',exact:true})).toHaveCount(0);
  await rental.getByRole('button',{name:'Hôm nay',exact:true}).click();
  await expect(rental.locator('.rental-day')).toHaveCount(1);
  await expect(rental.getByRole('article',{name:'Sân 3',exact:true})).toBeVisible();
  await expect(rental.getByRole('article',{name:'Sân 4',exact:true})).toHaveCount(0);
  await rental.screenshot({path:'test-results/court-horizontal-desktop.png'});
  const emptyDay=new Date(Date.now()+3*86400000+7*3600000).toISOString().slice(0,10);
  await rental.getByLabel('Ngày thuê sân').fill(emptyDay);
  await expect(rental.getByText(/Không có slot trống ngày/)).toBeVisible();
  await expect(rental.locator('.rental-day')).toHaveCount(0);
});
