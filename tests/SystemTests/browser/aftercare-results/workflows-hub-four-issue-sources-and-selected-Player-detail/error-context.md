# Instructions

- Following Playwright test failed.
- Explain why, be concise, respect Playwright best practices.
- Provide a snippet of code with the fix, if possible.

# Test info

- Name: workflows.spec.js >> hub: four issue sources and selected Player detail
- Location: tests\duc\workflows.spec.js:82:1

# Error details

```
Error: expect(locator).toHaveCount(expected) failed

Locator:  locator('.issue-row')
Expected: 4
Received: 2
Timeout:  5000ms

Call log:
  - Expect "toHaveCount" locator('.issue-row') with timeout 5000ms
  - waiting for locator('.issue-row')
    13 × locator resolved to 2 elements
       - unexpected value "2"

```

# Page snapshot

```yaml
- main [ref=e3]:
  - paragraph [ref=e4]: KIỂM THỬ — dữ liệu giả lập API, không phải giao dịch thật
  - generic [ref=e5]:
    - heading "Sự cố" [level=1] [ref=e7]
    - navigation "Chức năng xử lý vé" [ref=e8]:
      - button "Sự cố" [pressed] [ref=e9] [cursor=pointer]
      - button "Báo sự cố sân" [ref=e10] [cursor=pointer]
    - region "Quản lý sự cố tập trung" [ref=e11]:
      - paragraph [ref=e13]: Tình trạng sân, báo cáo người chơi và ngoại lệ vận hành.
      - generic [ref=e14]:
        - text: Loại sự cố
        - combobox "Loại sự cố" [ref=e15]:
          - option "Tất cả" [selected]
          - option "Sự cố sân"
          - option "Báo cáo người chơi"
          - option "Ngoại lệ vận hành"
      - generic [ref=e16]:
        - text: Bộ lọc sự cố
        - combobox "Bộ lọc sự cố" [ref=e17]:
          - option "Còn việc chờ" [selected]
          - option "Đã đóng / kết thúc"
          - option "Tất cả & lịch sử"
      - generic [ref=e18]:
        - generic "Danh sách sự cố" [ref=e19]:
          - 'button "Báo cáo / trao đổi Player · Chờ phản hồi Vé #41 · Nguyễn An (fixture) [Báo cáo sự cố · Sân ngập] Sân bị ngập nước, không thể chơi. Chưa nhận xử lý · Chưa phân công" [ref=e20] [cursor=pointer]':
            - generic [ref=e21]: Báo cáo / trao đổi Player · Chờ phản hồi
            - strong [ref=e22]: "Vé #41 · Nguyễn An (fixture)"
            - generic [ref=e23]: "[Báo cáo sự cố · Sân ngập] Sân bị ngập nước, không thể chơi."
            - generic [ref=e24]: Chưa nhận xử lý · Chưa phân công
          - button "Sự cố sân · Tạm ngưng Cầu lông · Sân 1 TK Sport · 2026-11-10 Chưa nhận xử lý · Chưa phân công" [ref=e25] [cursor=pointer]:
            - generic [ref=e26]: Sự cố sân · Tạm ngưng
            - strong [ref=e27]: Cầu lông · Sân 1
            - generic [ref=e28]: TK Sport · 2026-11-10
            - generic [ref=e29]: Chưa nhận xử lý · Chưa phân công
          - navigation "Phân trang danh sách" [ref=e30]:
            - generic [ref=e31]: 1–2 / 2 mục
            - generic [ref=e32]:
              - text: Số mục / trang
              - combobox "Số mục / trang" [ref=e33]:
                - option "10" [selected]
                - option "20"
                - option "50"
            - generic [ref=e34]:
              - button "Trang trước" [disabled] [ref=e35]: Trước
              - button "Trang 1" [ref=e37] [cursor=pointer]: "1"
              - button "Trang sau" [disabled] [ref=e38]: Sau
        - region "Chi tiết sự cố" [ref=e39]:
          - paragraph [ref=e40]: Chọn một sự cố trong danh sách để xem chi tiết và phản hồi.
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
  38  |  await expect(page.locator('select')).toHaveCount(0);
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
> 83  |  await fixture(page);await screen(page,'hub');await expect(page.locator('.issue-row')).toHaveCount(4);
      |                                                                                        ^ Error: expect(locator).toHaveCount(expected) failed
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
  139 | });
  140 | test('exchange settlement: additional payment includes bank reference',async({page})=>{
  141 |  const posts=await fixture(page);await screen(page,'hub');await page.getByRole('button',{name:'Yêu cầu đổi vé',exact:true}).click();
  142 |  await page.getByLabel('Nội dung đối soát / bằng chứng').fill('Đã nhận 20.000đ chênh lệch và đối chiếu.');await page.getByRole('checkbox').check();await page.getByLabel('Mã giao dịch ngân hàng').fill('BANK-CHANGE');
  143 |  await shot(page,'08-exchange-evidence');await page.getByRole('button',{name:'Xác nhận đổi và cấp QR mới',exact:true}).click();await expect.poll(()=>posts.length).toBe(1);expect(posts[0].path).toBe('/api/ticket-aftercare/changes/6/complete');
  144 | });
  145 | test('refund approval: API failure preserves evidence',async({page})=>{
  146 |  await fixture(page,{fail:true});await screen(page,'hub');await page.getByRole('button',{name:'Hoàn tiền',exact:true}).click();await page.getByLabel('Lý do / căn cứ xử lý').fill('Independent refund decision with evidence');await page.getByRole('button',{name:'Duyệt khoản hoàn',exact:true}).click();await expect(page.getByRole('alert')).toContainText('Dữ liệu đã thay đổi');await expect(page.getByLabel('Lý do / căn cứ xử lý')).toHaveValue('Independent refund decision with evidence');
  147 | });
  148 | test('appeal: keep score sends expected history and no correction',async({page})=>{
  149 |  const posts=await fixture(page);await screen(page,'appeal');await page.getByLabel('Lý do / nhận xét').fill('Giữ nguyên điểm theo bằng chứng trọng tài.');await shot(page,'05-appeal-decision');
  150 |  await page.getByRole('button',{name:'Phê duyệt kết quả',exact:true}).click();await expect.poll(()=>posts.length).toBe(1);
  151 |  expect(posts[0].body).toEqual({reason:'Giữ nguyên điểm theo bằng chứng trọng tài.',correct:false,score:null,expectedHistoryId:8});
  152 | });
  153 | test('appeal: corrected score boundary 100',async({page})=>{
  154 |  const posts=await fixture(page);await screen(page,'appeal');await page.getByLabel('Quyết định').selectOption('correct');await page.getByLabel('Điểm điều chỉnh (0–100)').fill('100');
  155 |  await page.getByLabel('Lý do / nhận xét').fill('Điều chỉnh theo review đã được xác minh.');await page.getByRole('button',{name:'Phê duyệt kết quả',exact:true}).click();
  156 |  await expect.poll(()=>posts.length).toBe(1);expect(posts[0].body).toMatchObject({correct:true,score:100,expectedHistoryId:8});
  157 | });
  158 | test('appeal: invalid score blocks submission',async({page})=>{
  159 |  const posts=await fixture(page);await screen(page,'appeal');await page.getByLabel('Quyết định').selectOption('correct');await page.getByLabel('Điểm điều chỉnh (0–100)').fill('101');
  160 |  await page.getByLabel('Lý do / nhận xét').fill('Điểm điều chỉnh cần được kiểm tra');await page.getByRole('button',{name:'Phê duyệt kết quả',exact:true}).click();expect(posts).toHaveLength(0);
  161 | });
  162 | test('mobile: hub fits viewport and opens details',async({page})=>{
  163 |  await page.setViewportSize({width:390,height:844});await fixture(page);await screen(page,'hub');await page.locator('.issue-row').first().click();
  164 |  await expect(page.getByRole('heading',{name:'Trao đổi về vé #41'})).toBeVisible();expect(await page.evaluate(()=>document.documentElement.scrollWidth<=innerWidth)).toBe(true);await shot(page,'06-mobile-issue-hub');
  165 | });
  166 | 
```