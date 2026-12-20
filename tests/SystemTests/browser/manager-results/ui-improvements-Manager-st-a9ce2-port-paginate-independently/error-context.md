# Instructions

- Following Playwright test failed.
- Explain why, be concise, respect Playwright best practices.
- Provide a snippet of code with the fix, if possible.

# Test info

- Name: ui-improvements.spec.js >> Manager stock approval and supply report paginate independently
- Location: tests\manager\ui-improvements.spec.js:32:1

# Error details

```
Error: expect(locator).toHaveCount(expected) failed

Locator:  locator('tbody tr:not(.tksc-pagination-row)')
Expected: 10
Received: 0
Timeout:  5000ms

Call log:
  - Expect "toHaveCount" locator('tbody tr:not(.tksc-pagination-row)') with timeout 5000ms
  - waiting for locator('tbody tr:not(.tksc-pagination-row)')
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
  1  | import {test,expect} from '@playwright/test';
  2  | async function start(page, active, response) {
  3  |  await page.addInitScript(active=>history.replaceState({tkscHome:{role:'manager',active}},''),active);
  4  |  await page.route('**/api/**',r=>r.fulfill({json:new URL(r.request().url()).pathname==='/api/v1/sport-centers'?{centers:[{id:1,name:'TKSC Vĩnh Phúc'}],assignedVenueId:1}:response(new URL(r.request().url()).pathname)}));
  5  |  await page.goto('/tests/manager/');
  6  | }
  7  | test('policy table paginates without changing source total',async({page})=>{
  8  |  await start(page,'Chính sách & giá',p=>p.endsWith('/options')?{venues:[{id:1,name:'Vĩnh Phúc'}],products:[],sessions:[]}:Array.from({length:23},(_,i)=>({id:i+1,code:'POL-'+(i+1),name:'Chính sách '+(i+1),status:'submitted',kind:'policy'})));
  9  |  await expect(page.locator('tbody tr:not(.tksc-pagination-row)')).toHaveCount(10);
  10 |  await page.getByRole('button',{name:'Trang 3',exact:true}).click();
  11 |  await expect(page.locator('tbody tr:not(.tksc-pagination-row)')).toHaveCount(3);
  12 | });
  13 | test('personnel filters match Vietnamese names without accents',async({page})=>{
  14 |  await start(page,'Phê duyệt nhân sự',()=>({users:[],venues:[],requests:[{id:1,target:'Nguyễn An',requester:'Lâm',status:'pending',payload:'{}'},{id:2,target:'Trần Bình',requester:'Lâm',status:'executed',payload:'{}'}]}));
  15 |  await page.getByLabel('Tìm người / mã yêu cầu').fill('nguyen');
  16 |  await expect(page.locator('.ops-grid .ops-card')).toHaveCount(1);
  17 |  await page.getByLabel('Trạng thái yêu cầu').selectOption('executed');
  18 |  await expect(page.getByText('Không có yêu cầu phù hợp.')).toBeVisible();
  19 | });
  20 | test('payment prioritizes transaction and collapses auxiliary controls on desktop and mobile',async({page})=>{
  21 |  await start(page,'Thanh toán',p=>p==='/api/ticket-recovery'?[{id:1,kind:'social',reference:'SOC-001',status:'review_required',amountVnd:100000,transactions:[],history:[]}]:{state:{status:'open',version:0},resource:{canResolve:true},people:[],history:[]});
  22 |  await page.locator('.recovery-list button').click();
  23 |  await expect(page.getByLabel('Giao dịch ngân hàng')).toBeVisible();
  24 |  await expect(page.locator('.manager-disclosure').first()).not.toHaveAttribute('open');
  25 |  await expect(page.locator('.recovery-list .tksc-pagination')).toHaveCount(0);
  26 |  await page.screenshot({path:test.info().outputPath('payment-desktop.png'),fullPage:true});
  27 |  await page.setViewportSize({width:390,height:844});
  28 |  expect(await page.evaluate(()=>document.documentElement.scrollWidth<=innerWidth)).toBe(true);
  29 |  await page.screenshot({path:test.info().outputPath('payment-mobile.png'),fullPage:true});
  30 | });
  31 | 
  32 | test('Manager stock approval and supply report paginate independently',async({page})=>{
  33 |  const rows=Array.from({length:23},(_,i)=>({id:i+1,productId:i+1,name:'Mặt hàng '+(i+1),sku:'SP-'+i,status:'Pending',baseUnit:'cái',systemQuantity:10,countedQuantity:9,difference:-1,countedAt:'2026-11-23T10:00:00Z',countedByName:'Nhân viên',reason:'Kiểm kê'}));
  34 |  await start(page,'Kho & vật tư',p=>p.endsWith('/counts')?rows:p.endsWith('/reports/supplies')?{lines:rows}:[]);
> 35 |  await expect(page.locator('tbody tr:not(.tksc-pagination-row)')).toHaveCount(10);
     |                                                                   ^ Error: expect(locator).toHaveCount(expected) failed
  36 |  await page.getByRole('button',{name:'Trang 3',exact:true}).click();
  37 |  await expect(page.locator('tbody tr:not(.tksc-pagination-row)')).toHaveCount(3);
  38 |  await page.getByRole('tab',{name:'Báo cáo & đối soát'}).click();
  39 |  await expect(page.locator('tbody tr:not(.tksc-pagination-row)')).toHaveCount(10);
  40 |  await page.getByRole('button',{name:'Trang 3',exact:true}).click();
  41 |  await expect(page.locator('tbody tr:not(.tksc-pagination-row)')).toHaveCount(3);
  42 | });
  43 | 
```