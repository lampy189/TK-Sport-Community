# Instructions

- Following Playwright test failed.
- Explain why, be concise, respect Playwright best practices.
- Provide a snippet of code with the fix, if possible.

# Test info

- Name: audit-findings.spec.js >> 25 assigned sessions are paginated for Manager
- Location: tests\manager\audit-findings.spec.js:8:1

# Error details

```
Error: expect(locator).toHaveCount(expected) failed

Locator:  locator('.session-option')
Expected: 10
Received: 0
Timeout:  5000ms

Call log:
  - Expect "toHaveCount" locator('.session-option') with timeout 5000ms
  - waiting for locator('.session-option')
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
  2  | async function open(page, active, data, status=200) {
  3  |  await page.clock.install({time:new Date('2026-11-23T18:30:00+07:00')});
  4  |  await page.addInitScript(active=>history.replaceState({tkscHome:{role:'manager',active}},''),active);
  5  |  await page.route('**/api/**',r=>r.fulfill({status,json:data(new URL(r.request().url()).pathname)}));
  6  |  await page.goto('/tests/manager/');
  7  | }
  8  | test('25 assigned sessions are paginated for Manager',async({page})=>{
  9  |  await open(page,'Điểm danh',path=>path.endsWith('/referee/sessions')?Array.from({length:25},(_,i)=>({sessionId:i+1,sportName:'Badminton',courtName:'Sân '+i,sessionDate:'2026-11-23',startTime:'18:00:00',endTime:'20:00:00',sessionStatus:'Open',conditionCode:'ready'})):[]);
> 10 |  await expect(page.locator('.session-option')).toHaveCount(10);
     |                                                ^ Error: expect(locator).toHaveCount(expected) failed
  11 |  await page.getByRole('button',{name:'Trang sau'}).click();
  12 |  await expect(page.locator('.session-option')).toHaveCount(10);
  13 |  await page.getByRole('button',{name:'Trang sau'}).click();
  14 |  await expect(page.locator('.session-option')).toHaveCount(5);
  15 |  await expect(page.locator('.checkin-sessions .tksc-pagination')).toHaveCount(1);
  16 |  await page.screenshot({path:test.info().outputPath('attendance.png'),fullPage:true});
  17 | });
  18 | test('audit: skill review load failure has no local retry',async({page})=>{
  19 |  await open(page,'Khiếu nại đánh giá',()=>({message:'Dịch vụ tạm lỗi'}),503);
  20 |  await expect(page.locator('.skill-reviews [role=alert]')).toContainText('Dịch vụ tạm lỗi');
  21 |  await expect(page.locator('.skill-reviews button')).toHaveCount(0);
  22 | });
  23 | test('audit: ongoing selected session displays empty slot selector',async({page})=>{
  24 |  const session={id:1,sportId:1,courtId:1,timeSlotId:1,sportName:'Badminton',courtName:'Sân 1',sessionDate:'2026-11-23',startTime:'18:00:00',endTime:'20:00:00',status:'Open',capacity:8,priceVnd:0,referees:[],staff:[]};
  25 |  await open(page,'Quản lý buổi chơi',path=>path.endsWith('/manage/options')?{sports:[{id:1,name:'Badminton'}],courts:[{id:1,name:'Sân 1'}],timeSlots:[{id:1,startTime:'18:00:00',endTime:'20:00:00',label:'18–20'}],personnel:[]}:path.endsWith('/manage')?[session]:[]);
  26 |  await page.locator('.manager-session-row').click();
  27 |  await expect(page.getByLabel('Khung giờ')).toHaveValue('');
  28 |  await expect(page.getByRole('button',{name:'Lưu buổi & phân công'})).toBeDisabled();
  29 |  await page.screenshot({path:test.info().outputPath('ongoing-session.png'),fullPage:true});
  30 | });
  31 | 
```