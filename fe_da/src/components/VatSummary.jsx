import './VatSummary.css';

const currency = new Intl.NumberFormat('vi-VN', { style: 'currency', currency: 'VND' });

export default function VatSummary({ vat, showTotal = false }) {
  if (!vat) return null;
  return (
    <dl className="vat-summary" aria-label="Chi tiết thuế" aria-live="polite">
      <dt>Trước thuế</dt><dd>{currency.format(vat.beforeVatVnd)}</dd>
      <dt>VAT {vat.ratePercent}%</dt><dd>{currency.format(vat.vatVnd)}</dd>
      {showTotal && <>
        <dt className="vat-total">Tổng thanh toán</dt>
        <dd className="vat-total">{currency.format(vat.totalVnd)}</dd>
      </>}
    </dl>
  );
}
