# Instructions

- Following Playwright test failed.
- Explain why, be concise, respect Playwright best practices.
- Provide a snippet of code with the fix, if possible.

# Test info

- Name: slots.spec.js >> changing start resets duration and conflict refreshes available slots
- Location: tests\whole-court\slots.spec.js:57:1

# Error details

```
Test timeout of 30000ms exceeded.
```

```
Error: locator.selectOption: Test timeout of 30000ms exceeded.
Call log:
  - waiting for getByRole('region', { name: 'Thuê sân riêng' }).getByLabel('Giờ bắt đầu')

```

# Page snapshot

```yaml
- generic [ref=e3]:
  - generic [ref=e4]: "[plugin:vite:oxc] Transform failed with 5 errors: [PARSE_ERROR] Identifier `bookingSkillRange` has already been declared ╭─[ src/components/SessionDetailView.jsx:10:10 ] │ 10 │ import { bookingSkillRange, skillTitle } from \"../config/skillScale\"; │ ────────┬──────── │ ╰────────── `bookingSkillRange` has already been declared here │ 12 │ import { bookingSkillLevel, bookingSkillRange, skillTitle } from \"../config/skillScale\"; │ ────────┬──────── │ ╰────────── It can not be redeclared here ────╯ [PARSE_ERROR] Identifier `skillTitle` has already been declared ╭─[ src/components/SessionDetailView.jsx:10:29 ] │ 10 │ import { bookingSkillRange, skillTitle } from \"../config/skillScale\"; │ ─────┬──── │ ╰────── `skillTitle` has already been declared here │ 12 │ import { bookingSkillLevel, bookingSkillRange, skillTitle } from \"../config/skillScale\"; │ ─────┬──── │ ╰────── It can not be redeclared here ────╯ [PARSE_ERROR] Identifier `quantity` has already been declared ╭─[ src/components/SessionDetailView.jsx:75:10 ] │ 75 │ const [quantity, setQuantity] = useState(1); │ ────┬─── │ ╰───── `quantity` has already been declared here 76 │ const [quantity, setQuantity] = useState(1); │ ────┬─── │ ╰───── It can not be redeclared here ────╯ [PARSE_ERROR] Identifier `setQuantity` has already been declared ╭─[ src/components/SessionDetailView.jsx:75:20 ] │ 75 │ const [quantity, setQuantity] = useState(1); │ ─────┬───── │ ╰─────── `setQuantity` has already been declared here 76 │ const [quantity, setQuantity] = useState(1); │ ─────┬───── │ ╰─────── It can not be redeclared here ────╯ [PARSE_ERROR] Identifier `skillBlockReason` has already been declared ╭─[ src/components/SessionDetailView.jsx:224:9 ] │ 224 │ const skillBlockReason = summary.ineligibilityReason; │ ────────┬─────── │ ╰───────── `skillBlockReason` has already been declared here │ 226 │ const skillBlockReason = summary.ineligibilityReason; │ ────────┬─────── │ ╰───────── It can not be redeclared here ─────╯"
  - generic [ref=e5]: D:/code/DoAn/fe_da/src/components/SessionDetailView.jsx
  - generic [ref=e6]: at transformWithOxc (file:///D:/code/DoAn/fe_da/node_modules/vite/dist/node/chunks/node.js:7581:19) at TransformPluginContext.transform (file:///D:/code/DoAn/fe_da/node_modules/vite/dist/node/chunks/node.js:7653:26) at EnvironmentPluginContainer.transform (file:///D:/code/DoAn/fe_da/node_modules/vite/dist/node/chunks/node.js:8545:51) at async loadAndTransform (file:///D:/code/DoAn/fe_da/node_modules/vite/dist/node/chunks/node.js:20157:26) at async viteTransformMiddleware (file:///D:/code/DoAn/fe_da/node_modules/vite/dist/node/chunks/node.js:20377:20)
  - generic [ref=e7]:
    - text: Click outside, press Esc key, or fix the code to dismiss.You can also disable this overlay by setting
    - code [ref=e8]: server.hmr.overlay
    - text: to
    - code [ref=e9]: "false"
    - text: in
    - code [ref=e10]: vite.config.js
    - text: .
```

# Test source

```ts
  1  | import { test, expect } from '@playwright/test';
  2  | 
  3  | async function browse(page, conflict = false, multiDate = false) {
  4  |   const requests = [];
  5  |   const date = new Date(Date.now() + 7 * 3600000).toISOString().slice(0, 10);
  6  |   const base = { sportId: 1, sportName: 'Badminton', courtId: 3, courtName: 'Sân 3', sessionDate: date, capacity: 8, occupiedPlaces: 0, availableSlots: 8, priceVnd: 60000, status: 'Open' };
  7  |   const sessions = [8,10,12,14].map((hour,i) => ({ ...base, id: i+1, timeSlotId: i+1, startTime: `${String(hour).padStart(2,'0')}:00:00`, endTime: `${hour+2}:00:00`, occupiedPlaces: hour === 12 ? 1 : 0 }));
  8  |   if (multiDate) {
  9  |     const next = new Date(Date.parse(date + 'T12:00:00Z') + 86400000).toISOString().slice(0,10);
  10 |     sessions.push({...sessions[0],id:5,sessionDate:next,courtId:4,courtName:'Sân 4'});
  11 |     sessions.push({...sessions[0],id:6,courtId:5,courtName:'Sân bận',occupiedPlaces:1});
  12 |   }
  13 |   await page.addInitScript(() => window.history.replaceState({ tkscHome: { role: 'player', active: 'Lịch social' } }, ''));
  14 |   await page.route('**/api/**', async route => {
  15 |     const path = new URL(route.request().url()).pathname;
  16 |     if (path === '/api/auth/me') return route.fulfill({ json: { id: 5, fullName: 'Người đặt sân', role: 'Player', selectedVenueId: 1, centerSelectionEnabled: true } });
  17 |     if (path === '/api/auth/csrf') return route.fulfill({ json: { token: 'csrf' } });
  18 |     if (path === '/api/sessions') { const dateFilter=new URL(route.request().url()).searchParams.get('date'); return route.fulfill({json:sessions.filter(s=>!dateFilter||s.sessionDate===dateFilter)}); }
  19 |     if (path === '/api/sessions/time-slots') return route.fulfill({ json: sessions.map(s => ({ id:s.id,startTime:s.startTime,endTime:s.endTime })) });
  20 |     if (path === '/api/sessions/court-bookings') {
  21 |       requests.push(route.request().postDataJSON());
  22 |       if (conflict) {
  23 |         sessions[1].occupiedPlaces = 1;
  24 |         return route.fulfill({ status:409, json: { message: 'Slot vừa có người đặt. Vui lòng chọn lại.' } });
  25 |       }
  26 |       sessions[0].occupiedPlaces = 8; sessions[1].occupiedPlaces = 8;
  27 |       return route.fulfill({ json: { success:true,orderId:71,amountVnd:960000,expiresAt:new Date(Date.now()+900000).toISOString() } });
  28 |     }
  29 |     return route.fulfill({ json: [] });
  30 |   });
  31 |   await page.clock.setFixedTime(new Date(date + 'T06:00:00+07:00'));
  32 |   await page.goto('/player/home');
  33 |   return requests;
  34 | }
  35 | 
  36 | test('compact selects expose available durations and a visible booking button on mobile', async ({ page }) => {
  37 |   const requests = await browse(page);
  38 |   await page.setViewportSize({width:390,height:844});
  39 |   const rental=page.getByRole('region',{name:'Thuê sân riêng'});
  40 |   const submit=rental.getByRole('button',{name:'Đặt sân',exact:true});
  41 |   await expect(submit).toBeVisible();
  42 |   await expect(submit).toBeDisabled();
  43 |   await expect(rental.getByLabel('Giờ bắt đầu').locator('option')).toHaveText(['Chọn giờ bắt đầu','08:00','10:00','14:00']);
  44 |   await rental.getByLabel('Giờ bắt đầu').selectOption('1');
  45 |   await expect(rental.getByLabel('Thời lượng thuê').locator('option')).toHaveText(['Chọn thời lượng','2 giờ · 08:00–10:00','4 giờ · 08:00–12:00']);
  46 |   await rental.getByLabel('Thời lượng thuê').selectOption('2');
  47 |   await rental.getByRole('checkbox',{name:'Cần trọng tài'}).check();
  48 |   await expect(rental).toContainText('960.000');
  49 |   await expect(submit).toBeEnabled();
  50 |   await submit.scrollIntoViewIfNeeded();
  51 |   await rental.screenshot({path:'test-results/court-select-mobile.png'});
  52 |   await submit.click();
  53 |   await expect(rental.getByRole('button',{name:'Tiếp tục thanh toán qua payOS'})).toBeVisible();
  54 |   expect(requests).toEqual([{sessionIds:[1,2],needsReferee:true}]);
  55 | });
  56 | 
  57 | test('changing start resets duration and conflict refreshes available slots', async ({ page }) => {
  58 |   await browse(page,true);
  59 |   const rental=page.getByRole('region',{name:'Thuê sân riêng'});
> 60 |   await rental.getByLabel('Giờ bắt đầu').selectOption('1');
     |                                          ^ Error: locator.selectOption: Test timeout of 30000ms exceeded.
  61 |   await rental.getByLabel('Thời lượng thuê').selectOption('2');
  62 |   await rental.getByLabel('Giờ bắt đầu').selectOption('4');
  63 |   await expect(rental.getByRole('button',{name:'Đặt sân',exact:true})).toBeDisabled();
  64 |   await expect(rental.getByLabel('Thời lượng thuê').locator('option')).toHaveText(['Chọn thời lượng','2 giờ · 14:00–16:00']);
  65 |   await rental.getByLabel('Giờ bắt đầu').selectOption('1');
  66 |   await rental.getByLabel('Thời lượng thuê').selectOption('2');
  67 |   await rental.getByRole('button',{name:'Đặt sân',exact:true}).click();
  68 |   await expect(rental.getByRole('alert')).toContainText('vừa có người đặt');
  69 |   await expect(rental.getByLabel('Giờ bắt đầu').locator('option')).toHaveText(['Chọn giờ bắt đầu','08:00','14:00']);
  70 |   await expect(rental.getByRole('button',{name:'Đặt sân',exact:true})).toBeDisabled();
  71 | });
  72 | 
  73 | test('defaults to today and replaces cards when selecting another day', async ({page})=>{
  74 |   await browse(page,false,true);
  75 |   const rental=page.getByRole('region',{name:'Thuê sân riêng'});
  76 |   await expect(rental.locator('.rental-day')).toHaveCount(1);
  77 |   await expect(rental.getByRole('article',{name:'Sân bận',exact:true})).toHaveCount(0);
  78 |   await expect(rental.locator('.session-photo img')).toHaveCount(1);
  79 |   await expect(rental.getByLabel('Ngày thuê sân')).toHaveValue(new Date(Date.now()+7*3600000).toISOString().slice(0,10));
  80 |   const next=new Date(Date.now()+86400000+7*3600000).toISOString().slice(0,10);
  81 |   await rental.getByLabel('Ngày thuê sân').fill(next);
  82 |   await expect(rental.locator('.rental-day')).toHaveCount(1);
  83 |   await expect(rental.getByRole('article',{name:'Sân 4',exact:true})).toBeVisible();
  84 |   await expect(rental.getByRole('article',{name:'Sân 3',exact:true})).toHaveCount(0);
  85 |   await rental.getByRole('button',{name:'Hôm nay',exact:true}).click();
  86 |   await expect(rental.locator('.rental-day')).toHaveCount(1);
  87 |   await expect(rental.getByRole('article',{name:'Sân 3',exact:true})).toBeVisible();
  88 |   await expect(rental.getByRole('article',{name:'Sân 4',exact:true})).toHaveCount(0);
  89 |   await rental.screenshot({path:'test-results/court-horizontal-desktop.png'});
  90 |   const emptyDay=new Date(Date.now()+3*86400000+7*3600000).toISOString().slice(0,10);
  91 |   await rental.getByLabel('Ngày thuê sân').fill(emptyDay);
  92 |   await expect(rental.getByText(/Không có slot trống ngày/)).toBeVisible();
  93 |   await expect(rental.locator('.rental-day')).toHaveCount(0);
  94 | });
  95 | 
```