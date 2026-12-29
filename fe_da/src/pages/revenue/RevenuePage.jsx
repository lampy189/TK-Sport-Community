import { period, comparisonPeriod, difference } from './periods';
import PaginatedList from '../../components/ui/PaginatedList';
import { useEffect, useState } from 'react';
import { request } from '../../api';
import './revenue-demo.css';

const money = n => new Intl.NumberFormat('vi-VN', { style: 'currency', currency: 'VND' }).format(n);
const label = s => s.split('-').reverse().join('/');
async function load(path, signal) {
  const response = await request(path, { signal, cache: 'no-store' });
  const data = await response.json().catch(() => ({}));
  if (!response.ok) throw new Error(data.message || `Không thể tải dữ liệu (HTTP ${response.status}).`);
  return data;
}
function dates() {
  const now = new Date(Date.now() + 7 * 3600000);
  return { to: now.toISOString().slice(0, 10), from: new Date(now.getTime() - 6 * 86400000).toISOString().slice(0, 10) };
}
export default function RevenuePage({ embedded = false, revision = 0 }) {
  const [scope, setScope] = useState(null);
  const [venue, setVenue] = useState('');
  const [selection, setSelection] = useState(dates);
  const [mode, setMode] = useState('custom');
  const [compare, setCompare] = useState('previous');
  const [anchor, setAnchor] = useState('');
  const range = period(mode, mode === 'custom' ? selection.from : selection.to, selection.to);
  const prior = compare === 'off' ? null : comparisonPeriod(range, mode, compare === 'pick' ? anchor : undefined);
  const invalid = !range || (compare !== 'off' && !prior);
  const from = range?.from, to = range?.to, priorFrom = prior?.from, priorTo = prior?.to;
  const [state, setState] = useState({ loading: true });
  const [retry, setRetry] = useState(0);
  useEffect(() => {
    const controller = new AbortController();
    const source = load('/api/v1/sport-centers', controller.signal);
    source.then(value => {
      if (controller.signal.aborted) return;
      setScope(value); if (!value.canViewAll) setVenue(String(value.assignedVenueId || ''));
    }).catch(error => { if (!controller.signal.aborted) setState({ error: error.message }); });
    return () => controller.abort();
  }, [retry]);
  const key = JSON.stringify([venue, from, to, priorFrom, priorTo, retry, revision]);
  useEffect(() => {
    if (!scope || invalid) return;
    const controller = new AbortController();
    const report = (start, end) => {
      const query = new URLSearchParams({ from: start, to: end });
      if (venue) query.set('venueId', venue);
      return load('/api/v1/revenue/daily?' + query, controller.signal);
    };
    Promise.all([report(from, to), priorFrom ? report(priorFrom, priorTo) : null])
      .then(([data, baseline]) => { if (!controller.signal.aborted) setState({ key, data, baseline }); })
      .catch(error => { if (!controller.signal.aborted) setState({ key, error: error.message }); });
    return () => controller.abort();
  }, [scope, venue, from, to, priorFrom, priorTo, key, invalid]);
  const data = !invalid && state.key === key ? state.data : null;
  const error = invalid ? 'Chọn ngày hợp lệ và khoảng thời gian từ 1 đến 366 ngày.' : (state.key === key || !scope ? state.error : null);
  return <section className={embedded ? "revenue-demo revenue-overview" : "revenue-demo"}>
    <header className="revenue-demo-header">{embedded ? <h2>Tổng quan kinh doanh</h2> : <h1>Thống kê doanh số</h1>}
    </header>
    <div className="revenue-demo-filters">
      <label>Cơ sở<select value={venue} disabled={!scope?.canViewAll} onChange={e => setVenue(e.target.value)}>
        {scope?.canViewAll && <option value="">Tổng hợp toàn bộ chuỗi</option>}
        {!scope?.canViewAll && !scope?.assignedVenueId && <option value="">Chưa được phân công</option>}
        {scope?.centers.map(center => <option key={center.id} value={center.id}>{center.name}{center.active ? '' : ' (ngừng hoạt động)'}</option>)}
      </select></label>
      <label>Kỳ báo cáo<select value={mode} onChange={e => setMode(e.target.value)}>
        <option value="day">Theo ngày</option>
        <option value="week">Theo tuần</option>
        <option value="month">Theo tháng</option>
        <option value="custom">Khoảng ngày</option>
      </select></label>
      {mode === 'custom' && <label>Từ ngày<input type="date" value={selection.from} onChange={e => setSelection({ ...selection, from: e.target.value })} /></label>}
      <label>{mode === 'month' ? 'Tháng báo cáo' : mode === 'week' ? 'Chọn ngày trong tuần' : mode === 'day' ? 'Ngày báo cáo' : 'Đến ngày'}
        <PeriodInput mode={mode} value={selection.to} onChange={to => setSelection({ ...selection, to })} />
      </label>
      <label>So sánh với<select value={compare} onChange={e => {
        if (e.target.value === 'pick') setAnchor(comparisonPeriod(range, mode)?.from || '');
        setCompare(e.target.value);
      }}>
        <option value="previous">{mode === 'day' ? 'Ngày trước' : mode === 'month' ? 'Tháng trước' : mode === 'week' ? 'Tuần trước' : 'Kỳ liền trước'}</option>
        <option value="pick">{mode === 'month' ? 'Chọn tháng khác' : mode === 'week' ? 'Chọn tuần khác' : mode === 'day' ? 'Chọn ngày khác' : 'Chọn kỳ cùng độ dài'}</option>
        <option value="off">Không so sánh</option>
      </select></label>
      {compare === 'pick' && <label>{mode === 'custom' ? 'Ngày bắt đầu kỳ so sánh' : mode === 'month' ? 'Tháng so sánh' : mode === 'week' ? 'Ngày trong tuần so sánh' : 'Ngày so sánh'}
        <PeriodInput mode={mode} value={anchor} onChange={setAnchor} />
      </label>}
      {(!embedded || error) && <button className="button button-secondary" onClick={() => setRetry(n => n + 1)}>Tải lại</button>}
    </div>
    {!invalid && <p className="period-caption"><b>{periodLabel(range)}</b>{prior && <> so với <b>{periodLabel(prior)}</b></>}{mode === 'week' && ' · Thứ Hai đến Chủ nhật'}</p>}
    <details className="revenue-demo-note">
      <summary>Cách tính doanh thu, VAT và tỷ lệ lấp đầy</summary>
      <p>Thuê sân gồm vé buổi chơi và bao sân. Bán hàng tính vào ngày giao hàng. Các khoản thu đã gồm VAT nếu có. Thu ròng bằng tổng thu trừ tiền hoàn. Ngày báo cáo theo giờ Việt Nam.</p>
      <p>Doanh số chịu thuế là giá trước VAT của đơn áp dụng 8%. Tiền thuế tính theo từng vé hoặc sản phẩm. Hai chỉ số này chưa trừ hoàn tiền. Đơn cũ không có thông tin VAT chỉ tính vào doanh thu.</p>
      <p>Mỗi khung sân có ít nhất một vé đã thanh toán được tính một lần theo ngày chơi. Tỷ lệ toàn chuỗi bằng tổng khung có khách chia cho tổng khung mở bán. Không tính giữ chỗ chưa thanh toán.</p>
    </details>
    {error && <p role="alert">{error}</p>}
    {!error && !data && <p role="status">Đang tải doanh số…</p>}
    {data && <RevenueOverview data={data} baseline={state.baseline} embedded={embedded} />}
  </section>;
}

const percent = t => t.occupancyPercent == null ? '—' : t.occupancyPercent.toLocaleString('vi-VN') + '%';
const fields = [
  ['social', 'Thuê sân'], ['goods', 'Bán hàng'], ['taxable', 'Doanh số chịu thuế'],
  ['vat', 'Tiền thuế VAT 8%'], ['refunds', 'Đã hoàn'], ['net', 'Thu ròng'],
];

function Figures({ totals }) {
  return <>
    {fields.map(([key]) => <td key={key}>{money(totals[key])}</td>)}
    <td>{percent(totals)}<small>{totals.bookedSlots}/{totals.totalSlots} khung</small></td>
  </>;
}

function RevenueTable({ data, daily = false }) {
  const rows = daily ? data.days : data.centers;
  return <section className="revenue-demo-panel">
    <h2>{daily ? 'Doanh số từng ngày' : 'So sánh cơ sở'}</h2>
    <div className="revenue-demo-table">
      <table>
        <caption>{label(data.from)} – {label(data.to)} · Đơn vị VND</caption>
        <thead><tr><th>{daily ? 'Ngày' : 'Cơ sở'}</th>
          {fields.map(([key, title]) => <th key={key}>{title}</th>)}<th>Lấp đầy sân</th>
        </tr></thead>
        <tbody><PaginatedList items={rows} columns={8} hideShortPager>{row =>
          <tr key={daily ? row.date : row.venueId}>
            <th scope="row">{daily ? label(row.date) : row.venue}</th>
            <Figures totals={daily ? row : row.totals} />
          </tr>}
        </PaginatedList></tbody>
        <tfoot><tr><th scope="row">Tổng</th><Figures totals={data.totals} /></tr></tfoot>
      </table>
    </div>
  </section>;
}

export function RevenueOverview({ data, embedded, baseline }) {
  const t = data.totals;
  const receipts = t.social + t.goods;
  return <>
    <section className="revenue-demo-metrics" aria-label="Tổng số liệu">
      <article><span>Tổng thu</span><strong>{money(receipts)}</strong></article>
      {fields.map(([key, title]) => <article key={key}><span>{title}</span><strong>{money(t[key])}</strong></article>)}
      <article><span>Tỷ lệ lấp đầy sân</span><strong>{percent(t)}</strong>
        {t.totalSlots ? <><progress max={t.totalSlots} value={t.bookedSlots} aria-label="Khung sân có khách" /><span>{t.bookedSlots} / {t.totalSlots} khung sân</span></> : <span>Chưa có lịch sân</span>}
      </article>
    </section>
    {data.unpostedPayments > 0 && <p role="status" className="revenue-demo-banner">{data.unpostedPayments} khoản đã thu cần đối soát, chưa tính vào báo cáo (mọi ngày trong phạm vi cơ sở đang xem).</p>}
    <CenterCharts data={data} baseline={baseline} />
    {baseline && <PeriodComparison current={data} prior={baseline} />}
    <RevenueTable data={data} />
    {!embedded && <RevenueTable data={data} daily />}
  </>;
}

function periodLabel(range) {
  return range.from === range.to ? label(range.from) : label(range.from) + ' – ' + label(range.to);
}

const signed = n => n.toLocaleString('vi-VN', { signDisplay: 'exceptZero', maximumFractionDigits: 1 });
function PeriodComparison({ current, prior }) {
  const metrics = [['gross', 'Tổng thu'], ...fields, ['occupancyPercent', 'Lấp đầy sân']];
  const value = (t, key) => key === 'gross' ? t.social + t.goods : t[key];
  return <section className="revenue-demo-panel period-comparison">
    <h2>So sánh hai kỳ</h2>
    <div className="revenue-demo-table"><table>
      <thead><tr><th>Chỉ số</th><th>{periodLabel(current)}</th><th>{periodLabel(prior)}</th><th>Chênh lệch</th><th>Thay đổi</th></tr></thead>
      <tbody>{metrics.map(([key, title]) => {
        const occupancy = key === 'occupancyPercent';
        const a = value(current.totals, key), b = value(prior.totals, key);
        const delta = difference(a, b);
        const format = t => occupancy ? percent(t) : money(value(t, key));
        return <tr key={key}>
          <th scope="row">{title}</th><td>{format(current.totals)}</td><td>{format(prior.totals)}</td>
          <td>{delta ? signed(delta.change) + (occupancy ? ' điểm %' : ' ₫') : '—'}</td>
          <td><span className={delta?.change > 0 ? 'period-up' : delta?.change < 0 ? 'period-down' : ''}>
            {delta?.percent == null ? '—' : signed(delta.percent) + '%'}
          </span></td>
        </tr>;
      })}</tbody>
    </table></div>
    <small>Chênh lệch = kỳ báo cáo − kỳ so sánh. Không tính % thay đổi khi kỳ so sánh bằng 0, âm hoặc thiếu dữ liệu.</small>
  </section>;
}


function PeriodInput({ mode, value, onChange }) {
  const monthly = mode === 'month';
  return <input type={monthly ? 'month' : 'date'} value={monthly ? value.slice(0, 7) : value}
    onChange={e => onChange(monthly && e.target.value ? e.target.value + '-01' : e.target.value)} />;
}

const chartMetrics = [
  ['social', 'Doanh thu thuê sân'],
  ['goods', 'Doanh thu bán hàng'],
  ['occupancyPercent', 'Tỷ lệ lấp đầy sân'],
];

function CenterCharts({ data, baseline }) {
  const [sort, setSort] = useState('venue');
  const previous = new Map(baseline?.centers.map(c => [c.venueId, c.totals]));
  const rows = [...data.centers].sort((a, b) => {
    const byName = a.venue.localeCompare(b.venue, 'vi');
    return sort === 'venue' ? byName : (b.totals[sort] ?? -1) - (a.totals[sort] ?? -1) || byName;
  });
  if (!rows.length) return <p>Không có cơ sở trong phạm vi đã chọn.</p>;
  return <section className="revenue-demo-panel center-charts" aria-label="Biểu đồ theo cơ sở">
    <div className="center-chart-head">
      <div>
        <h2>Hiệu quả từng cơ sở</h2>
        <div className="center-legend">
          <span>Kỳ báo cáo · {periodLabel(data)}</span>
          {baseline && <span>Kỳ so sánh · {periodLabel(baseline)}</span>}
        </div>
      </div>
      {rows.length > 1 && <label>Sắp xếp theo<select value={sort} onChange={e => setSort(e.target.value)}>
        <option value="venue">Tên cơ sở</option>
        {chartMetrics.map(([key, title]) => <option key={key} value={key}>{title} ↓</option>)}
      </select></label>}
    </div>
    <div className="center-chart-grid">
      {chartMetrics.map(([key, title]) => {
        const occupancy = key === 'occupancyPercent';
        const max = occupancy ? 100 : rows.reduce((peak, row) =>
          Math.max(peak, row.totals[key], previous.get(row.venueId)?.[key] ?? 0), 0);
        return <figure key={key}>
          <figcaption>{title}</figcaption>
          <div className="center-scale"><span>0</span><span>{occupancy ? '100%' : max ? money(max) : 'Chưa có doanh thu'}</span></div>
          {rows.map(row => <div className="center-series" key={row.venueId}>
            <strong>{row.venue}</strong>
            {(baseline ? [data, baseline] : [data]).map((range, index) => {
              const totals = index ? previous.get(row.venueId) : row.totals;
              const amount = totals?.[key];
              const text = !totals ? 'Thiếu dữ liệu' : occupancy
                ? amount == null ? 'Chưa có lịch' : percent(totals)
                : money(amount);
              const detail = occupancy && totals ? ' · ' + totals.bookedSlots + '/' + totals.totalSlots + ' khung' : '';
              const description = periodLabel(range) + ' · ' + text + detail;
              return <div key={index} className="center-bar" role="img" aria-label={row.venue + ' · ' + title + ' · ' + description} title={description}>
                <div><i style={{ width: max && amount != null ? (100 * amount / max) + '%' : '0%' }} /></div>
                <span>{text}</span>
              </div>;
            })}
          </div>)}
        </figure>;
      })}
    </div>
  </section>;
}
