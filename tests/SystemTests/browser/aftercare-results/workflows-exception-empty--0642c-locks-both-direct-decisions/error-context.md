# Instructions

- Following Playwright test failed.
- Explain why, be concise, respect Playwright best practices.
- Provide a snippet of code with the fix, if possible.

# Test info

- Name: workflows.spec.js >> exception: empty or whitespace reason blocks both direct decisions
- Location: tests\duc\workflows.spec.js:34:1

# Error details

```
Error: expect(locator).toHaveCount(expected) failed

Locator:  locator('select')
Expected: 0
Received: 2
Timeout:  5000ms

Call log:
  - Expect "toHaveCount" locator('select') with timeout 5000ms
  - waiting for locator('select')
    13 × locator resolved to 2 elements
       - unexpected value "2"

```

# Page snapshot

```yaml
- main [ref=f1e3]:
  - paragraph [ref=f1e4]: KIỂM THỬ — dữ liệu giả lập API, không phải giao dịch thật
  - generic [ref=f1e5]:
    - heading "Ngoại lệ trình độ" [level=2] [ref=f1e6]
    - generic [ref=f1e7]:
      - generic [ref=f1e8]:
        - text: Tìm người chơi
        - searchbox "Tìm người chơi" [ref=f1e9]
      - generic [ref=f1e10]:
        - text: Trạng thái xử lý
        - combobox "Trạng thái xử lý" [ref=f1e11]:
          - option "Tất cả trạng thái" [selected]
          - option "Chờ xử lý"
    - article [ref=f1e12]:
      - heading "#7 · Nguyễn An (fixture) · Cầu lông" [level=3] [ref=f1e13]
      - paragraph [ref=f1e14]:
        - strong [ref=f1e15]: Chờ xử lý
      - paragraph [ref=f1e16]: "Buổi #22 · 10/11/2026 · Trình độ gợi ý: Trung bình khá · Trình độ hiện tại: Trung bình"
      - paragraph [ref=f1e17]: Xin tham gia cùng nhóm bạn
      - generic [ref=f1e18]:
        - generic [ref=f1e19]:
          - text: Lý do / nhận xét
          - textbox "Lý do / nhận xét" [ref=f1e20]
        - generic [ref=f1e21]:
          - button "Chấp nhận" [disabled] [ref=f1e22]
          - button "Từ chối" [disabled] [ref=f1e23]
    - navigation "Phân trang danh sách" [ref=f1e24]:
      - generic [ref=f1e25]: 1–1 / 1 mục
      - generic [ref=f1e26]:
        - text: Số mục / trang
        - combobox "Số mục / trang" [ref=f1e27]:
          - option "10" [selected]
          - option "20"
          - option "50"
      - generic [ref=f1e28]:
        - button "Trang trước" [disabled] [ref=f1e29]: Trước
        - button "Trang 1" [ref=f1e31] [cursor=pointer]: "1"
        - button "Trang sau" [disabled] [ref=f1e32]: Sau
```

# Test source

```ts
  1   | import { Buffer } from 'node:buffer';
  2   | import { env } from 'node:process';
  3   | import { test, expect } from '@playwright/test';
  4   | import { mkdir } from 'node:fs/promises';
  5   | const evidence=env.DUC_EVIDENCE_DIR || '../docs/evidence/duc-nov-07-10';
  6   | const session={id:22,sport:'Cầu lông',court:'Sân 1',venue:'TK Sport',sessionDate:'2026-11-10',startTime:'18:00:00',endTime:'20:00:00',status:'suspended'};
  7   | const exception={id:7,player:'Nguyễn An (fixture)',sport:'Cầu lông',status:'Pending',sessionId:22,sessionDate:'2026-11-10',sessionBand:'B3',currentBand:'B2',reason:'Xin tham gia cùng nhóm bạn'};
  8   | const appeal={...exception,status:'UnderReview',disputedScore:65,disputedBand:'B3',currentScore:65,currentBand:'B3',expectedHistoryId:8};
  9   | const refund={status:'requested',recipientId:99,id:5,ticketId:41,amountVnd:100000,recipient:'Nguyễn An (fixture)',email:'player@example.test',referenceCode:'SOCIAL-41'};
  10  | const change={id:6,ticketId:41,holder:'Nguyễn An (fixture)',payer:'Nguyễn An (fixture)',court:'Sân 2',sessionDate:'2026-11-11',startTime:'18:00:00',endTime:'20:00:00',oldPriceVnd:100000,newPriceVnd:120000};
  11  | async function fixture(page,{fail=false,empty=false,refundStatus='requested',payout=null}={}) {
  12  |  const posts=[];
  13  |  await page.route('**/api/**',async route=>{
  14  |   const req=route.request(),path=new URL(req.url()).pathname;
  15  |   if(req.method()==='POST'){
  16  |    posts.push({path,body:req.postDataJSON()});await new Promise(r=>setTimeout(r,120));
  17  |    return route.fulfill({status:fail?409:200,json:fail?{message:'Dữ liệu đã thay đổi. Tải lại để xem.'}:{id:1}});
  18  |   }
  19  |   const data=path.endsWith('/csrf')?{token:'fixture'}:
  20  |    path.endsWith('/api/issue-workflow')||path.endsWith('/api/issue-workflow/cases')?[]:
  21  |    path.includes('/api/issue-workflow/')?{resource:{canResolve:true},state:{status:'open',version:0},people:[],history:[]}:
  22  |    path.endsWith('/history')?[]:
  23  |    path.endsWith('/exceptions')?[exception]:path.endsWith('/appeals')?[appeal]:
  24  |    (path.endsWith('/sessions')||path.endsWith('/incidents'))?[session]:path.endsWith('/refunds')?[{...refund,status:refundStatus,payout,decision:refundStatus==='processing'?JSON.stringify({Reason:'Manager checked original payer and allocation'}):null}]:
  25  |    path.endsWith('/changes')?[change]:path.endsWith('/reviews')?[{id:9,referenceCode:'SOCIAL-ERROR',payer:'Nguyễn Bình',amountVnd:100000,transactions:[]}]:
  26  |    path.endsWith('/inbox')?[{id:41,ticketId:41,holder:'Nguyễn An (fixture)',status:'confirmed',lastSender:'Nguyễn An (fixture)',lastMessage:'[Báo cáo sự cố · Sân ngập]\nSân bị ngập nước, không thể chơi.',lastIsStaff:false}]:
  27  |    path.endsWith('/messages')?{canProvidePayout:true,messages:[{id:1,sender:'Nguyễn An (fixture)',content:'[Báo cáo sự cố · Sân ngập]\nSân bị ngập nước, không thể chơi.',isStaff:false,createdAt:'2026-11-09T08:00:00Z'}]}:[];
  28  |   return route.fulfill({json:empty&&Array.isArray(data)?[]:data});
  29  |  });
  30  |  return posts;
  31  | }
  32  | async function screen(page,name){await page.goto('/tests/duc/?screen='+name);}
  33  | async function shot(page,name){await mkdir(evidence,{recursive:true});await page.screenshot({path:evidence+'/'+name+'.png',fullPage:true});}
  34  | test('exception: empty or whitespace reason blocks both direct decisions',async({page})=>{
  35  |  await fixture(page);await screen(page,'exception');
  36  |  await expect(page.getByRole('button',{name:'Chấp nhận',exact:true})).toBeDisabled();
  37  |  await expect(page.getByRole('button',{name:'Từ chối',exact:true})).toBeDisabled();
> 38  |  await expect(page.locator('select')).toHaveCount(0);
      |                                       ^ Error: expect(locator).toHaveCount(expected) failed
  39  |  await page.getByLabel('Lý do / nhận xét').fill('   ');
  40  |  await expect(page.getByRole('button',{name:'Chấp nhận',exact:true})).toBeDisabled();
  41  |  await page.getByLabel('Lý do / nhận xét').fill('Đã xem lịch sử, phù hợp tham gia.');
  42  |  await shot(page,'01-exception-decisions');
  43  | });
  44  | for(const [label,approved] of [['Chấp nhận',true],['Từ chối',false]]){
  45  |  test('exception: '+label+' sends explicit decision once',async({page})=>{
  46  |   const posts=await fixture(page);await screen(page,'exception');
  47  |   await page.getByLabel('Lý do / nhận xét').fill('  Đã kiểm tra lịch sử kỹ năng  ');
  48  |   await page.getByRole('button',{name:label,exact:true}).click();
  49  |   await expect.poll(()=>posts.length).toBe(1);
  50  |   expect(posts[0].body).toEqual({reason:'Đã kiểm tra lịch sử kỹ năng',approved});
  51  |  });
  52  | }
  53  | test('exception: error retains reason for retry',async({page})=>{
  54  |  await fixture(page,{fail:true});await screen(page,'exception');
  55  |  await page.getByLabel('Lý do / nhận xét').fill('Lý do vẫn được giữ khi lỗi');
  56  |  await page.getByRole('button',{name:'Chấp nhận',exact:true}).click();
  57  |  await expect(page.getByRole('alert')).toContainText('Dữ liệu đã thay đổi');
  58  |  await expect(page.getByLabel('Lý do / nhận xét')).toHaveValue('Lý do vẫn được giữ khi lỗi');
  59  | });
  60  | test('venue: reason precedes decisions, short reason blocks submission',async({page})=>{
  61  |  await fixture(page);await screen(page,'venue');
  62  |  await page.getByRole('button',{name:'Báo sân gặp sự cố',exact:true}).click();
  63  |  for(const reason of ['', '   ', 'Sân ngập']){
  64  |   await page.getByLabel('Lý do / tình trạng sân').fill(reason);
  65  |   await expect(page.getByRole('button',{name:'Hủy buổi chơi',exact:true})).toBeDisabled();
  66  |  }
  67  |  await page.getByLabel('Lý do / tình trạng sân').fill('Sân ngập nước, không đảm bảo an toàn.');
  68  |  const top=await page.getByLabel('Lý do / tình trạng sân').boundingBox();
  69  |  const button=await page.getByRole('button',{name:'Tạm ngưng buổi chơi',exact:true}).boundingBox();
  70  |  expect(top.y).toBeLessThan(button.y);await shot(page,'02-venue-reason-first');
  71  | });
  72  | for(const [label,cancel] of [['Tạm ngưng buổi chơi',false],['Hủy buổi chơi',true]]){
  73  |  test('venue: '+label+' submits reason and decision',async({page})=>{
  74  |   const posts=await fixture(page);await screen(page,'venue');
  75  |   await page.getByRole('button',{name:'Báo sân gặp sự cố',exact:true}).click();
  76  |   await page.getByLabel('Lý do / tình trạng sân').fill('  Sân ngập nước không thể sử dụng  ');
  77  |   await page.getByRole('button',{name:label,exact:true}).click();
  78  |   await expect.poll(()=>posts.length).toBe(1);
  79  |   expect(posts[0]).toEqual({path:'/api/ticket-aftercare/sessions/22/issue',body:{reason:'Sân ngập nước không thể sử dụng',cancel}});
  80  |  });
  81  | }
  82  | test('hub: four issue sources and selected Player detail',async({page})=>{
  83  |  await fixture(page);await screen(page,'hub');await expect(page.locator('.issue-row')).toHaveCount(4);
  84  |  await page.locator('.issue-row').filter({hasText:'Báo cáo / trao đổi Player'}).click();
  85  |  await expect(page.getByRole('heading',{name:'Trao đổi về vé #41'})).toBeVisible();await shot(page,'03-issue-hub-player-report');
  86  | });
  87  | test('hub: empty state',async({page})=>{
  88  |  await fixture(page,{empty:true});await screen(page,'hub');await expect(page.getByText('Không có sự cố cần xử lý.')).toBeVisible();
  89  | });
  90  | test('hub: partial failure retains available reports',async({page})=>{
  91  |  await fixture(page);await page.route('**/api/ticket-aftercare/refunds',r=>r.fulfill({status:503,json:{message:'Hoàn tiền tạm lỗi'}}));
  92  |  await screen(page,'hub');await expect(page.getByRole('alert')).toContainText('Hoàn tiền tạm lỗi');await expect(page.locator('.issue-row')).toHaveCount(3);
  93  | });
  94  | test('player report: reason required, category and content submitted',async({page})=>{
  95  |  const posts=await fixture(page);await screen(page,'player');await page.getByRole('button',{name:'Báo cáo sự cố',exact:true}).click();
  96  |  await expect(page.getByRole('button',{name:'Gửi báo cáo sự cố',exact:true})).toBeDisabled();
  97  |  await page.getByLabel('Loại sự cố').selectOption('flood');await page.locator('textarea').fill('Sân bị ngập nước không thể chơi.');
  98  |  await shot(page,'04-player-report');await page.getByRole('button',{name:'Gửi báo cáo sự cố',exact:true}).click();
  99  |  await expect(page.getByRole('status')).toContainText('Đã gửi báo cáo sự cố');
  100 |  expect(posts[0].body).toMatchObject({category:'flood',content:'Sân bị ngập nước không thể chơi.'});expect(posts[0].path).toBe('/api/ticket-aftercare/tickets/41/reports');
  101 | });
  102 | test('player report: API failure preserves draft',async({page})=>{
  103 |  await fixture(page,{fail:true});await screen(page,'player');await page.getByRole('button',{name:'Báo cáo sự cố',exact:true}).click();
  104 |  await page.locator('textarea').fill('Không nhận được trạng thái thanh toán');await page.getByRole('button',{name:'Gửi báo cáo sự cố',exact:true}).click();
  105 |  await expect(page.getByRole('alert')).toContainText('Dữ liệu đã thay đổi');await expect(page.locator('textarea')).toHaveValue('Không nhận được trạng thái thanh toán');
  106 | });
  107 | test('player report: oversized attachment rejected',async({page})=>{
  108 |  await fixture(page);await screen(page,'player');await page.getByRole('button',{name:'Báo cáo sự cố',exact:true}).click();
  109 |  await page.locator('input[type=file]').setInputFiles({name:'large.png',mimeType:'image/png',buffer:Buffer.alloc(2097153)});
  110 |  await expect(page.getByRole('alert')).toContainText('tối đa 2 MB');
  111 | });
  112 | test('reply: empty disabled then sends to selected ticket',async({page})=>{
  113 |  const posts=await fixture(page);await screen(page,'hub');await page.locator('.issue-row').first().click();
  114 |  await expect(page.getByRole('button',{name:'Gửi phản hồi',exact:true})).toBeDisabled();
  115 |  await page.getByLabel('Phản hồi cho người chơi').fill('Đã nhận báo cáo, đang kiểm tra sân.');await page.getByRole('button',{name:'Gửi phản hồi',exact:true}).click();
  116 |  await expect(page.getByRole('status')).toContainText('Đã gửi tin nhắn');expect(posts[0].path).toBe('/api/ticket-aftercare/tickets/41/messages');
  117 | });
  118 | test('reply: API error retains draft',async({page})=>{
  119 |  await fixture(page,{fail:true});await screen(page,'hub');await page.locator('.issue-row').first().click();
  120 |  await page.getByLabel('Phản hồi cho người chơi').fill('Đang kiểm tra, vui lòng chờ.');await page.getByRole('button',{name:'Gửi phản hồi',exact:true}).click();
  121 |  await expect(page.getByRole('alert')).toContainText('Dữ liệu đã thay đổi');await expect(page.getByLabel('Phản hồi cho người chơi')).toHaveValue('Đang kiểm tra, vui lòng chờ.');
  122 | });
  123 | test('refund decision: requires reason and exact amount and recipient',async({page})=>{
  124 |  const posts=await fixture(page);await screen(page,'hub');await page.getByRole('button',{name:'Hoàn tiền',exact:true}).click();
  125 |  const submit=page.getByRole('button',{name:'Duyệt khoản hoàn',exact:true});await expect(submit).toBeDisabled();
  126 |  await page.getByLabel('Lý do / căn cứ xử lý').fill('Independent approval of original payer and allocation');await shot(page,'07-refund-approval');await submit.click();await expect.poll(()=>posts.length).toBe(1);
  127 |  expect(posts[0].body).toMatchObject({approve:true,amountVnd:100000,recipientId:99});
  128 | });
  129 | test('refund payout: requires actual transfer proof',async({page})=>{
  130 |  const posts=await fixture(page,{refundStatus:'processing'});await screen(page,'hub');await page.getByRole('button',{name:'Hoàn tiền',exact:true}).click();
  131 |  const submit=page.getByRole('button',{name:'Lưu chứng từ tiền ra',exact:true});await expect(submit).toBeDisabled();
  132 |  await page.getByLabel('Mã giao dịch ngân hàng').fill('BANK-123456');await page.getByLabel('Chứng từ tiền ra').fill('Bank statement confirms original recipient and amount');await page.getByLabel('Thời điểm chuyển tiền').fill('2026-11-01T10:00');await page.getByLabel('Tôi đã chuyển đủ tiền',{exact:false}).check();
  133 |  await shot(page,'09-refund-payout');await submit.click();await expect.poll(()=>posts.length).toBe(1);expect(posts[0].path).toBe('/api/ticket-aftercare/refunds/5/payout');
  134 | });
  135 | test('refund verification: checks saved proof without requesting another payout',async({page})=>{
  136 |  const payout=JSON.stringify({BankReference:'BANK-SAVED',AmountVnd:100000,RecordedBy:12,Document:'Existing outgoing bank statement'});
  137 |  const posts=await fixture(page,{refundStatus:'processing',payout});await screen(page,'hub');await page.getByRole('button',{name:'Hoàn tiền',exact:true}).click();await expect(page.getByRole('button',{name:'Lưu chứng từ tiền ra',exact:true})).toHaveCount(0);
  138 |  await page.getByLabel('Lý do / căn cứ xử lý').fill('Independently verified transfer, recipient and amount');await page.getByLabel('Tôi là người kiểm tra độc lập',{exact:false}).check();await shot(page,'10-refund-independent-verification');await page.getByRole('button',{name:'Xác minh và hoàn tất',exact:true}).click();await expect.poll(()=>posts.length).toBe(1);expect(posts[0].body.bankReference).toBe('BANK-SAVED');
```