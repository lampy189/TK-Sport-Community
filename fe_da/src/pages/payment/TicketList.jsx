import PaginatedList from '../../components/ui/PaginatedList';
import TicketSupport from './TicketSupport';
import TicketIssueActions from "./TicketIssueActions";
import { ticketState as state, sessionTime as start, ticketCancellation } from './ticketState';
import { useCallback, useState } from 'react';
import { QRCodeSVG } from 'qrcode.react';
import StatePanel from '../../components/ui/StatePanel';
const money = n => new Intl.NumberFormat('vi-VN',{style:'currency',currency:'VND'}).format(n);
const labels = {confirmed:'Sắp diễn ra',pending:'Chờ thanh toán',cancelled:'Đã hủy',expired:'Hết hạn',completed:'Đã kết thúc',checkedin:'Đã check-in',review_required:'Đang kiểm tra',invalidated:'Không còn hiệu lực',processing:'Đang xác nhận',venue_issue:'Sự cố sân',exchanged:'Đã đổi vé'};
export default function TicketList({tickets,now,busy,onRefresh,onPay,onCancel,onBrowse,initialFilter='all',checkoutOnly=false}) {
  const [filter,setFilter]=useState(initialFilter);
  const [query,setQuery]=useState('');
  const [kind,setKind]=useState('all');
  const linkedTicketId = checkoutOnly ? null : Number(new URLSearchParams(window.location.search).get('ticketId')) || null;
  const [detail,setDetail]=useState(linkedTicketId);
  const scrollToLinkedTicket = useCallback(node => node?.scrollIntoView({ block: 'center' }), []);
  const [cancelId,setCancelId]=useState(null);
  const visible=tickets.filter((t,i,all)=>!t.wholeCourt||all.findIndex(o=>o.orderId===t.orderId&&o.sessionId===t.sessionId)===i).filter(t=>(kind==='all'||(kind==='refund'?!!t.refundStatus:(t.ticketKind||'social')===kind))&&((checkoutOnly ? state(t,now)==='pending' : filter==='all')||(filter==='history'?['cancelled','expired','completed','invalidated','checkedin','exchanged'].includes(state(t,now)):state(t,now)===filter))&&[t.ticketCode,t.sportName,t.courtName,t.venueName,t.holderName,t.payerName,t.orderCode].join(' ').toLocaleLowerCase('vi').includes(query.toLocaleLowerCase('vi')))
    .sort((a,b) => Number(b.id === linkedTicketId) - Number(a.id === linkedTicketId) || (start(b) || 0) - (start(a) || 0));
  return <>
    <div className="ticket-toolbar"><input aria-label="Tìm vé" placeholder="Tìm sân, người chơi, mã vé…" value={query} onChange={e=>setQuery(e.target.value)}/><button className="button button-secondary" disabled={busy} onClick={onRefresh}>Cập nhật</button>{onBrowse&&<button className="button button-primary" onClick={onBrowse}>Đặt buổi chơi</button>}</div>
    {!checkoutOnly && <div className="ticket-filters" aria-label="Lọc vé">{[['all','Tất cả'],['confirmed','Sắp diễn ra'],['pending','Chờ thanh toán'],['venue_issue','Sự cố sân'],['history','Lịch sử']].map(([key,label])=><button key={key} className="button" aria-pressed={filter===key} onClick={()=>setFilter(key)}>{label}</button>)}</div>}
    {!checkoutOnly && <label>Loại vé <select aria-label="Loại vé" value={kind} onChange={e=>setKind(e.target.value)}>{[['all','Tất cả'],['social','Vé thường'],['remaining','Vé giờ lẻ'],['refund','Có khoản hoàn']].map(([value,label])=><option key={value} value={value}>{label}</option>)}</select></label>}
    <div className="ticket-list">{!visible.length&&<StatePanel title={checkoutOnly ? (query ? 'Không tìm thấy vé chờ thanh toán' : 'Bạn không có vé chờ thanh toán') : tickets.length?'Không có vé phù hợp':'Bạn chưa có vé nào'} description={checkoutOnly ? (query ? 'Thử tìm bằng tên sân hoặc mã vé khác.' : 'Vé cần thanh toán sẽ xuất hiện tại đây sau khi bạn đăng ký buổi chơi.') : 'Chọn buổi chơi mới hoặc thay đổi bộ lọc để tìm vé.'}/>}
    {<PaginatedList items={visible}>{t=>{const status=state(t,now); const open=detail===t.id; const cancellation=ticketCancellation(t,now,tickets); const courtAmount=tickets.filter(other=>other.orderId===t.orderId&&other.status?.toLowerCase()!=='cancelled').reduce((sum,other)=>sum+other.amountVnd,0);
      return <article className="ticket-stub" key={t.id} ref={t.id === linkedTicketId ? scrollToLinkedTicket : undefined}><div className="ticket-main">
        <div className="ticket-top"><h4>{t.sportName||'Buổi chơi'} · {t.courtName||'Thông tin sân đang cập nhật'}</h4><span className={`payment-badge ${status}`}>{labels[status]}</span></div>
        <div className="ticket-meta">{t.venueName&&<span>{t.venueName}</span>}{t.sessionDate&&<span>{new Date(t.sessionDate+'T00:00:00+07:00').toLocaleDateString('vi-VN',{timeZone:'Asia/Ho_Chi_Minh'})}</span>}{t.startTime&&<span>{t.startTime.slice(0,5)} – {t.endTime?.slice(0,5)}</span>}{t.holderName&&<span>Người giữ vé: {t.holderName}</span>}{t.payerName&&<span>Người trả: {t.payerName}</span>}</div>
        {t.wholeCourt&&<p className="ticket-refund"><strong>Thuộc đơn bao sân</strong> · Không cần điểm danh · {t.needsReferee ? 'Có yêu cầu trọng tài' : 'Không cần trọng tài'}. Hủy sẽ hủy toàn bộ slot trong đơn.</p>}
        {t.ticketKind==='remaining'&&<p className="ticket-refund"><strong>Vé giờ lẻ</strong> · Hết hiệu lực {t.validUntil ? new Date(t.validUntil).toLocaleTimeString('vi-VN',{hour:'2-digit',minute:'2-digit',timeZone:'Asia/Ho_Chi_Minh'}) : t.endTime?.slice(0,5)}. Check-in muộn không kéo dài giờ chơi.</p>}
        {status==='venue_issue'&&<TicketIssueActions ticket={t} onRefresh={onRefresh}/>}
        <strong className="ticket-price">{money(t.wholeCourt ? tickets.filter(o=>o.orderId===t.orderId&&o.sessionId===t.sessionId).reduce((sum,o)=>sum+o.amountVnd,0) : t.amountVnd)}</strong>
        {t.refundStatus&&<p className="ticket-refund">{({requested:'Đã yêu cầu hoàn tiền',processing:'Đang xử lý hoàn tiền',completed:'Đã hoàn tiền',failed:'Hoàn tiền chưa thành công'})[t.refundStatus]||'Đang kiểm tra hoàn tiền'} · {money(t.refundAmountVnd||0)}<br/><small>Hoàn về người thanh toán ban đầu.</small></p>}
        <div className="payment-actions">
          <button className="button button-secondary" aria-expanded={open} onClick={()=>setDetail(open?null:t.id)}>{open?'Thu gọn':'Chi tiết vé'}</button>
          {cancellation && <button type="button" className="button ticket-cancel"
            disabled={busy || Boolean(cancellation.reason)}
            aria-describedby={cancellation.reason ? `ticket-cancel-reason-${t.id}` : undefined}
            onClick={()=>setCancelId(t.id)}>{t.wholeCourt?'Hủy đơn bao sân':'Hủy vé'}</button>}
        </div>
        {cancellation?.reason && <p className="ticket-cancel-reason" id={`ticket-cancel-reason-${t.id}`}>{cancellation.reason}</p>}
        {open&&<div className="ticket-expanded">
          <p>Đơn: {t.orderCode || t.orderId} · {t.ticketKind==='remaining'?'Vé giờ lẻ':'Vé thường'}</p>
          {!!t.payments?.length && <section aria-label="Chứng từ thanh toán"><h5>Giao dịch thanh toán</h5>{t.payments.map(p=><p key={p.id}><code>{p.referenceCode}</code> · {money(p.amountVnd)} · {({pending:'Chờ thanh toán',confirmed:'Đã xác nhận',paid:'Đã thanh toán',failed:'Thất bại',review_required:'Đang đối soát'})[p.status]||p.status}</p>)}</section>}
          {!!t.refunds?.length && <section aria-label="Khoản hoàn"><h5>Khoản hoàn</h5>{t.refunds.map(r=><p key={r.id}>#{r.id} · {money(r.amountVnd||0)} · Người nhận: {r.recipient}<br/>{({requested:'Đã yêu cầu',processing:'Đang xử lý',completed:'Đã hoàn tiền',failed:'Thất bại',rejected:'Đã từ chối'})[r.status]||r.status}<br/>{r.payoutRecorded?'Đã ghi chứng từ tiền ra':'Chưa ghi chứng từ tiền ra'}</p>)}</section>}
          {!!t.history?.length && <section aria-label="Diễn biến trạng thái"><h5>Diễn biến đã ghi nhận</h5><ol>{t.history.map(h=><li key={h.sequence}>{h.label}</li>)}</ol></section>}
{t.wholeCourt ? <p>Thuê sân riêng · Không cần điểm danh.</p> : status==='confirmed'&&t.ticketCode?<><QRCodeSVG value={t.groupCode || t.ticketCode} size={148} title="Mã vé xuất trình tại sân"/><code className="ticket-code">{t.groupCode || t.ticketCode}</code><p>{t.groupCode ? "Cả nhóm dùng chung mã này. Mỗi lần xác nhận dùng một lượt." : "Xuất trình mã vé khi đến sân."}</p></>:<p>{labels[status]}. Vé chỉ sử dụng được khi đã xác nhận và còn hiệu lực.</p>}{status==='confirmed'&&<p>Hủy trước giờ chơi ít nhất 12 giờ để yêu cầu hoàn 100% tiền vé. Nhân viên sẽ xử lý hoàn tiền.</p>}{t.canManage===false&&<p>Người thanh toán quản lý thanh toán và hủy vé này.</p>}</div>}
        {cancelId===t.id&&cancellation&&!cancellation.reason&&<div className="ticket-confirm" role="region" aria-label="Xác nhận hủy vé"><strong>{t.wholeCourt?'Hủy toàn bộ đơn bao sân?':`Hủy vé của ${t.holderName||'bạn'}?`}</strong><p>{status==='confirmed'?`Chỗ sẽ được trả lại. Yêu cầu hoàn ${money(t.wholeCourt?courtAmount:t.amountVnd)} sẽ gửi cho nhân viên, tiền chưa được hoàn ngay.`:'Chỗ giữ sẽ được trả lại. Bạn cần đặt mới nếu muốn tham gia.'} {t.wholeCourt?'Toàn bộ vé trong đơn bao sân sẽ bị hủy.':'Các vé khác trong đơn được giữ nguyên.'}</p><div className="payment-actions"><button className="button button-secondary" disabled={busy} onClick={()=>setCancelId(null)}>Giữ vé</button><button className="button ticket-cancel" disabled={busy} onClick={async()=>{await onCancel(t.id);setCancelId(null);}}>Xác nhận hủy</button></div></div>}
        <TicketSupport ticketId={t.id}/>
      </div><div className="ticket-side">{status==='pending'&&t.canManage!==false?<button className="button button-primary" disabled={busy} onClick={()=>onPay(t)}>Thanh toán ngay</button>:<>{status==='confirmed' && !t.wholeCourt && t.ticketCode && <QRCodeSVG value={t.groupCode || t.ticketCode} size={144} marginSize={4} title="QR check-in tại sân"/>}<span className="ticket-side-label">{t.wholeCourt ? 'Đơn thuê sân' : status==='confirmed'?(t.groupCode ? 'Mã QR nhóm' : 'Mã vé'):'Trạng thái vé'}</span><strong className="ticket-code">{t.wholeCourt ? t.orderCode : status==='confirmed'?(t.groupCode || t.ticketCode):labels[status]}</strong>{status==='confirmed'&&!t.wholeCourt&&<button className="button button-secondary" onClick={()=>setDetail(open?null:t.id)}>Mở mã QR</button>}</>}</div></article>;
    }}</PaginatedList>}</div>
  </>;
}
