# Instructions

- Following Playwright test failed.
- Explain why, be concise, respect Playwright best practices.
- Provide a snippet of code with the fix, if possible.

# Test info

- Name: manager.spec.js >> Manager payment filters stay separate from incident and refund functions
- Location: tests\manager\manager.spec.js:39:1

# Error details

```
Error: expect(locator).toHaveCount(expected) failed

Locator:  locator('.recovery-list button').filter({ hasText: 'PAY-' })
Expected: 2
Received: 0
Timeout:  5000ms

Call log:
  - Expect "toHaveCount" locator('.recovery-list button').filter({ hasText: 'PAY-' }) with timeout 5000ms
  - waiting for locator('.recovery-list button').filter({ hasText: 'PAY-' })
    13 × locator resolved to 0 elements
       - unexpected value "0"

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
  3  | async function setup(page, active) {
  4  |   await page.clock.install({ time: new Date('2026-11-23T18:30:00+07:00') });
  5  |   await page.addInitScript(active => history.replaceState({ tkscHome: { role: 'manager', active } }, ''), active);
  6  |   const session = { sportId: 1, courtId: 1, timeSlotId: 1, sportName: 'Badminton', courtName: 'Sân 1', sessionDate: '2026-11-23', startTime: '18:00:00', endTime: '20:00:00', status: 'Open', conditionCode: 'ready', occupiedPlaces: 0, capacity: 8, priceVnd: 0, referees: [], staff: [] };
  7  |   await page.route('**/api/**', route => {
  8  |     const path = new URL(route.request().url()).pathname;
  9  |     let data = [];
  10 |     if (path === '/api/sessions/manage/options') data = { sports: [{id:1,name:'Badminton'}], courts: [{id:1,name:'Sân 1'}], personnel: [], timeSlots: [{id:1,startTime:'18:00:00',endTime:'20:00:00',label:'18–20'},{id:2,startTime:'20:00:00',endTime:'22:00:00',label:'20–22'}] };
  11 |     if (path === '/api/sessions/manage' || path === '/api/v1/referee/sessions') data = [{...session,id:1,sessionId:1}, {...session,id:2,sessionId:2,sessionDate:'2026-11-22',courtName:'Sân quá khứ'}, {...session,id:3,sessionId:3,startTime:'20:00:00',endTime:'22:00:00',conditionCode:'not_ready',courtName:'Sân tương lai'}];
  12 |     if (path === '/api/ticket-recovery') data = [{id:1,reference:'PAY-VÉ',kind:'social',status:'pending',amountVnd:100,transactions:[],history:[]},{id:2,reference:'PAY-HÀNG',kind:'goods',status:'review_required',amountVnd:200,transactions:[],history:[]}];
  13 |     if (path === '/api/ticket-aftercare/refunds') data = [{id:1,ticketId:41,recipient:'An',amountVnd:100,status:'requested'},{id:2,ticketId:42,recipient:'Bình',amountVnd:100,status:'completed'}];
  14 |     return route.fulfill({json:data});
  15 |   });
  16 |   await page.goto('/tests/manager/');
  17 | }
  18 | 
  19 | test('Manager hides past sessions and past time slots', async ({page}) => {
  20 |   await setup(page, 'Quản lý buổi chơi');
  21 |   await expect(page.getByText('Sân quá khứ')).toHaveCount(0);
  22 |   await expect(page.locator('.manager-session-row')).toHaveCount(2);
  23 |   await expect(page.getByLabel('Khung giờ').locator('option')).toHaveText(['Chọn giờ','20–22']);
  24 |   await expect(page.getByLabel('Ngày', {exact:true})).toHaveAttribute('min','2026-11-23');
  25 |   await expect(page.getByRole('button',{name:'Tải lại',exact:true})).toHaveCount(0);
  26 | });
  27 | 
  28 | test('Manager cannot open future or expired attendance; selected session expires live', async ({page}) => {
  29 |   await setup(page, 'Điểm danh');
  30 |   await expect(page.locator('.session-option')).toHaveCount(2);
  31 |   await expect(page.locator('.session-option').filter({hasText:'Sân tương lai'})).toBeDisabled();
  32 |   await page.locator('.session-option').filter({hasText:'Sân 1'}).click();
  33 |   await expect(page.getByRole('heading',{name:'Quét vé người chơi'})).toBeVisible();
  34 |   await page.clock.fastForward(90 * 60 * 1000);
  35 |   await expect(page.getByRole('heading',{name:'Quét vé người chơi'})).toHaveCount(0);
  36 |   await expect(page.getByText('Buổi hiện không thể điểm danh. Hãy chọn buổi khác.')).toBeVisible();
  37 | });
  38 | 
  39 | test('Manager payment filters stay separate from incident and refund functions', async ({page}) => {
  40 |   await setup(page, 'Thanh toán');
> 41 |   await expect(page.locator('.recovery-list button').filter({hasText:'PAY-'})).toHaveCount(2);
     |                                                                                ^ Error: expect(locator).toHaveCount(expected) failed
  42 |   await page.getByLabel('Loại thanh toán').selectOption('goods');
  43 |   await expect(page.locator('.recovery-list button').filter({hasText:'PAY-'})).toHaveCount(1);
  44 |   await expect(page.locator('.recovery-list')).toContainText('PAY-HÀNG');
  45 |   await page.getByLabel('Trạng thái thanh toán').selectOption('pending');
  46 |   await expect(page.getByText('Không có giao dịch cần kiểm tra.')).toBeVisible();
  47 |   await expect(page.getByRole('navigation',{name:'Chức năng xử lý vé'})).toHaveCount(0);
  48 |   await page.getByRole('navigation',{name:'Điều hướng chính'}).getByRole('button',{name:'Đổi & hoàn vé',exact:true}).click();
  49 |   await page.getByRole('button',{name:'Hoàn tiền',exact:true}).click();
  50 |   await page.getByLabel('Trạng thái hoàn tiền').selectOption('completed');
  51 |   await expect(page.getByLabel('Trạng thái thanh toán')).toHaveCount(0);
  52 |   await expect(page.locator('.ticket-operations')).not.toContainText('Hoàn vé #41');
  53 | });
  54 | 
  55 | test('Manager navigation fits viewport and resets content position', async ({page}) => {
  56 |   await setup(page, 'Quản lý buổi chơi');
  57 |   const nav = page.locator('.nav-inner');
  58 |   expect(await nav.evaluate(el=>el.getBoundingClientRect().height)).toBeLessThanOrEqual(768);
  59 |   await page.evaluate(()=>window.scrollTo(0,document.body.scrollHeight));
  60 |   await page.getByRole('navigation',{name:'Điều hướng chính'}).getByRole('button',{name:'Thanh toán',exact:true}).click();
  61 |   await expect(page.getByLabel('Loại thanh toán')).toBeVisible();
  62 |   expect(await page.evaluate(()=>window.scrollY)).toBe(0);
  63 | });
  64 | 
```