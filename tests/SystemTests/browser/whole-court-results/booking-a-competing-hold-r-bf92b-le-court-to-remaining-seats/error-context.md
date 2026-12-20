# Instructions

- Following Playwright test failed.
- Explain why, be concise, respect Playwright best practices.
- Provide a snippet of code with the fix, if possible.

# Test info

- Name: booking.spec.js >> a competing hold refreshes occupancy and cannot silently downgrade whole court to remaining seats
- Location: tests\whole-court\booking.spec.js:51:1

# Error details

```
Error: expect(locator).toBeVisible() failed

Locator: getByRole('radio', { name: 'Bao sân', exact: true })
Expected: visible
Timeout: 5000ms
Error: element(s) not found

Call log:
  - Expect "toBeVisible" getByRole('radio', { name: 'Bao sân', exact: true }) with timeout 5000ms
  - waiting for getByRole('radio', { name: 'Bao sân', exact: true })

```

```yaml
- text: "[plugin:vite:oxc] Transform failed with 5 errors: [PARSE_ERROR] Identifier `bookingSkillRange` has already been declared ╭─[ src/components/SessionDetailView.jsx:10:10 ] │ 10 │ import { bookingSkillRange, skillTitle } from \"../config/skillScale\"; │ ────────┬──────── │ ╰────────── `bookingSkillRange` has already been declared here │ 12 │ import { bookingSkillLevel, bookingSkillRange, skillTitle } from \"../config/skillScale\"; │ ────────┬──────── │ ╰────────── It can not be redeclared here ────╯ [PARSE_ERROR] Identifier `skillTitle` has already been declared ╭─[ src/components/SessionDetailView.jsx:10:29 ] │ 10 │ import { bookingSkillRange, skillTitle } from \"../config/skillScale\"; │ ─────┬──── │ ╰────── `skillTitle` has already been declared here │ 12 │ import { bookingSkillLevel, bookingSkillRange, skillTitle } from \"../config/skillScale\"; │ ─────┬──── │ ╰────── It can not be redeclared here ────╯ [PARSE_ERROR] Identifier `quantity` has already been declared ╭─[ src/components/SessionDetailView.jsx:75:10 ] │ 75 │ const [quantity, setQuantity] = useState(1); │ ────┬─── │ ╰───── `quantity` has already been declared here 76 │ const [quantity, setQuantity] = useState(1); │ ────┬─── │ ╰───── It can not be redeclared here ────╯ [PARSE_ERROR] Identifier `setQuantity` has already been declared ╭─[ src/components/SessionDetailView.jsx:75:20 ] │ 75 │ const [quantity, setQuantity] = useState(1); │ ─────┬───── │ ╰─────── `setQuantity` has already been declared here 76 │ const [quantity, setQuantity] = useState(1); │ ─────┬───── │ ╰─────── It can not be redeclared here ────╯ [PARSE_ERROR] Identifier `skillBlockReason` has already been declared ╭─[ src/components/SessionDetailView.jsx:224:9 ] │ 224 │ const skillBlockReason = summary.ineligibilityReason; │ ────────┬─────── │ ╰───────── `skillBlockReason` has already been declared here │ 226 │ const skillBlockReason = summary.ineligibilityReason; │ ────────┬─────── │ ╰───────── It can not be redeclared here ─────╯ D:/code/DoAn/fe_da/src/components/SessionDetailView.jsx at transformWithOxc (file:///D:/code/DoAn/fe_da/node_modules/vite/dist/node/chunks/node.js:7581:19) at TransformPluginContext.transform (file:///D:/code/DoAn/fe_da/node_modules/vite/dist/node/chunks/node.js:7653:26) at EnvironmentPluginContainer.transform (file:///D:/code/DoAn/fe_da/node_modules/vite/dist/node/chunks/node.js:8545:51) at async loadAndTransform (file:///D:/code/DoAn/fe_da/node_modules/vite/dist/node/chunks/node.js:20157:26) at async viteTransformMiddleware (file:///D:/code/DoAn/fe_da/node_modules/vite/dist/node/chunks/node.js:20377:20) Click outside, press Esc key, or fix the code to dismiss. You can also disable this overlay by setting"
- code: server.hmr.overlay
- text: to
- code: "false"
- text: in
- code: vite.config.js
- text: .
```

# Test source

```ts
  1  | import { test, expect } from '@playwright/test';
  2  | 
  3  | async function sessionPage(page, occupied = 0, conflict = false) {
  4  |   const requests = [];
  5  |   const date = new Date(Date.now() + 86400000 + 7 * 3600000).toISOString().slice(0, 10);
  6  |   const summary = { id: 1, sportId: 1, sportCode: 'BADMINTON', sportName: 'Badminton', courtId: 3, courtName: 'Sân 3', venueName: 'Vĩnh Phúc', venueId: 1, timeSlotId: 2, startTime: '18:00:00', endTime: '20:00:00', timeLabel: '18:00 - 20:00', sessionDate: date, band: null, capacity: 8, occupiedPlaces: occupied, availableSlots: 8 - occupied, priceVnd: 60000, status: 'Open' };
  7  |   await page.addInitScript(() => window.history.replaceState({ tkscHome: { role: 'player', active: 'Chi tiết buổi chơi', sessionId: 1 } }, ''));
  8  |   await page.route('**/api/**', async route => {
  9  |     const path = new URL(route.request().url()).pathname;
  10 |     let body;
  11 |     if (path === '/api/auth/me') body = { id: 5, fullName: 'Người đặt sân', role: 'Player', selectedVenueId: 1, centerSelectionEnabled: true, centerRequired: false };
  12 |     else if (path === '/api/auth/csrf') body = { token: 'test-csrf' };
  13 |     else if (path === '/api/sessions/1') body = { summary, publicParticipants: [] };
  14 |     else if (path === '/api/sessions/court-bookings') {
  15 |       const request = route.request().postDataJSON(); requests.push(request);
  16 |       if (conflict) {
  17 |         summary.occupiedPlaces = 1; summary.availableSlots = 7;
  18 |         return route.fulfill({ status: 409, json: { code: 'WHOLE_COURT_UNAVAILABLE', message: 'Chỉ bao sân khi chưa có người mua vé hoặc giữ chỗ.' } });
  19 |       }
  20 |       summary.occupiedPlaces = 8; summary.availableSlots = 0;
  21 |       body = { success: true, orderId: 71, orderCode: 'SBO-COURT-test', ticketId: 70, ticketCode: 'GRP-test', quantity: 8, wholeCourt: true, amountVnd: 480000, expiresAt: new Date(Date.now() + 900000).toISOString() };
  22 |     } else return route.fulfill({ status: 503, json: { message: `Ngoài phạm vi kiểm thử: ${path}` } });
  23 |     return route.fulfill({ json: body });
  24 |   });
  25 |   await page.goto('/player/home');
> 26 |   await expect(page.getByRole('radio', { name: 'Bao sân', exact: true })).toBeVisible();
     |                                                                           ^ Error: expect(locator).toBeVisible() failed
  27 |   return requests;
  28 | }
  29 | 
  30 | test('reserve exactly one empty court using all session places and existing payOS checkout', async ({ page }) => {
  31 |   const requests = await sessionPage(page);
  32 |   await page.getByRole('radio', { name: 'Bao sân', exact: true }).check();
  33 |   await expect(page.locator('.booking-price')).toContainText('480.000');
  34 |   await expect(page.locator('.booking-price')).toContainText('/ toàn sân');
  35 |   await expect(page.getByText('Bao riêng Sân 3 trong khung giờ 18:00 - 20:00.')).toBeVisible();
  36 |   await page.setViewportSize({ width: 390, height: 844 });
  37 |   await page.locator('.detail-booking').screenshot({ path: 'test-results/whole-court-mobile.png' });
  38 |   await page.getByRole('button', { name: 'Đặt bao sân', exact: true }).click();
  39 |   await expect(page.getByRole('heading', { name: 'Đã giữ toàn bộ Sân 3' })).toBeVisible();
  40 |   expect(requests).toEqual([{ sessionIds: [1], needsReferee: false }]);
  41 |   await expect(page.getByRole('button', { name: 'Tiếp tục thanh toán qua payOS' })).toBeVisible();
  42 | });
  43 | 
  44 | test('an occupied session disables whole-court selection while keeping individual tickets available', async ({ page }) => {
  45 |   await sessionPage(page, 1);
  46 |   await expect(page.getByRole('radio', { name: 'Bao sân', exact: true })).toBeDisabled();
  47 |   await expect(page.getByRole('radio', { name: 'Vé lẻ', exact: true })).toBeChecked();
  48 |   await expect(page.getByRole('button', { name: 'Đăng ký buổi chơi' })).toBeEnabled();
  49 | });
  50 | 
  51 | test('a competing hold refreshes occupancy and cannot silently downgrade whole court to remaining seats', async ({ page }) => {
  52 |   const requests = await sessionPage(page, 0, true);
  53 |   await page.getByRole('radio', { name: 'Bao sân', exact: true }).check();
  54 |   await page.getByRole('button', { name: 'Đặt bao sân', exact: true }).click();
  55 |   await expect(page.getByRole('heading', { name: 'Chỗ còn lại không đủ' })).toBeVisible();
  56 |   await expect(page.getByRole('button', { name: 'Đặt bao sân', exact: true })).toBeDisabled();
  57 |   expect(requests).toHaveLength(1);
  58 |   await page.getByRole('radio', { name: 'Vé lẻ', exact: true }).check();
  59 |   await expect(page.getByRole('button', { name: 'Đăng ký buổi chơi' })).toBeEnabled();
  60 | });
  61 | 
```