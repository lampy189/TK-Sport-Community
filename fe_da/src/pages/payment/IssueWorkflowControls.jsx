import { useEffect, useState } from 'react';
import { incidents, issueLabels } from './incidentClient';

const historyLabels = {
  operational_requested: 'Đã gửi yêu cầu',
  operational_approved: 'Đã chấp thuận phương án',
  operational_rejected: 'Đã từ chối phương án',
  operational_executed: 'Đã thực hiện phương án',
  operational_closed: 'Đã đóng hồ sơ',
  operational_return_verified: 'Đã xác minh hoàn tiền',
  return_payout: 'Đã ghi nhận chuyển tiền',
  return_transfer_reference: 'Đã lưu mã chuyển tiền',
  issue_open: 'Đã mở lại sự cố',
  issue_in_progress: 'Đã nhận hoặc phân công xử lý',
  issue_waiting_bank: 'Chờ ngân hàng / đối soát',
  issue_waiting_approval: 'Chờ phê duyệt',
  issue_resolved: 'Đã giải quyết',
};
const historyDate = new Intl.DateTimeFormat('vi-VN', {
  dateStyle: 'short', timeStyle: 'short', timeZone: 'Asia/Ho_Chi_Minh',
});

function IssueHistoryEntry({ entry }) {
  let snapshot;
  try {
    snapshot = JSON.parse(entry.newValue);
  } catch {
    snapshot = null;
  }
  const date = new Date(snapshot?.At ?? snapshot?.UpdatedAt ?? snapshot?.RequestedAt ?? entry.createdAt ?? '');
  const note = snapshot?.Note || snapshot?.Decision || snapshot?.Reason;
  const bankReference = snapshot?.BankReference ??
    (entry.action === 'return_transfer_reference' ? entry.newValue : null);

  return <li>
    <strong>{historyLabels[entry.action] || 'Đã cập nhật hồ sơ'}</strong>
    <small>{entry.actorId == null ? 'Hệ thống' : `Người thực hiện #${entry.actorId}`}
      {!Number.isNaN(date.getTime()) && <> · <time dateTime={date.toISOString()}>{historyDate.format(date)}</time></>}
    </small>
    {note && <p>{note}</p>}
    {snapshot?.AssignedName && <p>Người phụ trách: {snapshot.AssignedName}</p>}
    {bankReference && <p>Mã chuyển tiền: {bankReference}</p>}
  </li>;
}

const exceptionCategories = {
  payment_mismatch: 'Tiền thiếu/thừa, không thể kích hoạt vé',
  funding: 'Nguồn tiền chưa phân bổ',
  refund_funds: 'Lỗi chuyển tiền / thiếu quỹ hoàn',
  court: 'Sự cố vận hành sân',
  other: 'Ngoại lệ khác',
};

function validReason(value) {
  const length = value.trim().length;
  return length >= 10 && length <= 1000;
}

export default function IssueWorkflowControls({ kind, id, role = 'staff', onUpdated }) {
  const [data, setData] = useState(null);
  const [reason, setReason] = useState('');
  const [exceptionReason, setExceptionReason] = useState('');
  const [assignee, setAssignee] = useState('');
  const [category, setCategory] = useState('other');
  const [busy, setBusy] = useState(false);
  const [handlingFeedback, setHandlingFeedback] = useState({});
  const [exceptionFeedback, setExceptionFeedback] = useState({});

  useEffect(() => {
    let live = true;
    incidents.detail(kind, id)
      .then(detail => { if (live) setData(detail); })
      .catch(error => { if (live) setHandlingFeedback({ error: error.message }); });
    return () => { live = false; };
  }, [kind, id]);

  const manager = ['manager', 'owner'].includes(role);
  const staff = data?.people.filter(person => person.role.toLowerCase() === 'staff') ?? [];
  const assigneeId = manager && staff.some(person => String(person.id) === assignee) ? Number(assignee) : null;
  const canHandle = !busy && validReason(reason);

  async function run(action, setFeedback, clearReason, success) {
    if (busy) return;
    setBusy(true);
    setFeedback({});
    try {
      await action();
      setData(await incidents.detail(kind, id));
      clearReason('');
      setFeedback({ notice: success });
      await onUpdated?.();
    } catch (error) {
      setFeedback({ error: error.message });
    } finally {
      setBusy(false);
    }
  }

  function act(action) {
    return run(() => incidents.act(kind, id, {
      action, reason, expectedVersion: data.state.version,
      assigneeId: action === 'claim' ? assigneeId : null,
    }), setHandlingFeedback, setReason, 'Đã lưu lịch sử xử lý.');
  }

  function requestException(event) {
    event.preventDefault();
    if (!validReason(exceptionReason)) return;
    return run(() => incidents.request({ kind, subjectId: id, category, reason: exceptionReason }),
      setExceptionFeedback, setExceptionReason, 'Đã gửi yêu cầu phê duyệt ngoại lệ.');
  }

  return <>
    <section className="aftercare-form" aria-label="Xử lý sự cố">
      <h3>Xử lý sự cố</h3>
      {handlingFeedback.error && <p role="alert" className="payment-error">{handlingFeedback.error}</p>}
      {handlingFeedback.notice && <p role="status">{handlingFeedback.notice}</p>}
      {data && <>
        <p><strong>{issueLabels[data.state.status] || data.state.status}</strong> · Người phụ trách: {data.state.assignedName || 'Chưa phân công'}</p>
        <p>Kết quả/việc chờ: {data.state.note || 'Chưa có ghi nhận'}</p>
        <label>Căn cứ / kết quả / bước tiếp theo
          <textarea minLength={10} maxLength={1000} placeholder="Nhập ít nhất 10 ký tự"
            value={reason} onChange={event => setReason(event.target.value)} disabled={busy} />
        </label>
        {manager && <label>Phân công người xử lý
          <select value={assigneeId ?? ''} onChange={event => setAssignee(event.target.value)} disabled={busy}>
            <option value="">Tự nhận xử lý</option>
            {staff.map(person => <option key={person.id} value={person.id}>{person.name} · {person.role}</option>)}
          </select>
        </label>}
        <div className="workflow-actions">
          {data.state.status === 'resolved' ? manager && <button type="button" className="button button-secondary" disabled={!canHandle} onClick={() => act('reopen')}>Mở lại sự cố</button> : <>
            <button type="button" className="button button-primary" disabled={!canHandle} onClick={() => act('claim')}>{assigneeId ? 'Phân công' : 'Nhận xử lý'}</button>
            <button type="button" className="button button-secondary" disabled={!canHandle || !data.state.assignedTo} onClick={() => act('wait_bank')}>Chờ ngân hàng / đối soát</button>
            <button type="button" className="button button-secondary" disabled={!canHandle || !data.state.assignedTo} onClick={() => act('wait_approval')}>Chờ phê duyệt</button>
            <button type="button" className="button button-secondary" disabled={!canHandle || !data.state.assignedTo || !data.resource.canResolve} onClick={() => act('resolve')}>Ghi kết quả & đóng sự cố</button>
          </>}
        </div>
        {!data.resource.canResolve && <p>{kind === 'operations' ? 'Bạn có thể đóng sự cố sau khi yêu cầu ngoại lệ được xử lý xong.' : 'Bạn có thể đóng sự cố sau khi hoàn tất xử lý giao dịch hoặc vé liên quan.'}</p>}
        <details>
          <summary>Lịch sử xử lý ({data.history.length})</summary>
          {data.history.length > 0 ? <ol className="issue-workflow-history">
            {data.history.map(entry => <IssueHistoryEntry key={entry.id} entry={entry} />)}
          </ol> : <p>Chưa có lịch sử xử lý.</p>}
        </details>
      </>}
    </section>
    {data && role !== 'owner' && kind !== 'operations' && data.state.status !== 'resolved' &&
      <form className="aftercare-form issue-exception-request" aria-label="Yêu cầu phê duyệt ngoại lệ" onSubmit={requestException}>
        <h3>Yêu cầu phê duyệt ngoại lệ</h3>
        {exceptionFeedback.error && <p role="alert" className="payment-error">{exceptionFeedback.error}</p>}
        {exceptionFeedback.notice && <p role="status">{exceptionFeedback.notice}</p>}
        <label>Loại ngoại lệ
          <select value={category} onChange={event => setCategory(event.target.value)} disabled={busy}>
            {Object.entries(exceptionCategories).map(([value, label]) => <option key={value} value={value}>{label}</option>)}
          </select>
        </label>
        <label>Lý do đề nghị ngoại lệ
          <textarea required minLength={10} maxLength={1000} placeholder="Nhập ít nhất 10 ký tự"
            value={exceptionReason} onChange={event => setExceptionReason(event.target.value)} disabled={busy} />
        </label>
        <button className="button button-secondary" disabled={busy || !validReason(exceptionReason)}>Gửi yêu cầu phê duyệt ngoại lệ</button>
      </form>}
  </>;
}
