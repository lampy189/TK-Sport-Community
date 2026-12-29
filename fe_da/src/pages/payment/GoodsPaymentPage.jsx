import VatSummary from '../../components/VatSummary';
import { useEffect, useState } from "react";
import { QRCodeSVG } from "qrcode.react";
import SectionLayout from "../../components/layout/SectionLayout";
import { workflowRequest } from "../workflowClient";
import "../workflow.css";
import "./recovery.css";
import GoodsHandoverPanel from "../stock/GoodsHandoverPanel";
import ProductPhoto from "../../components/ui/ProductPhoto";

const root = "/api/v1/commerce/goods-orders";
const money = n => `${Number(n).toLocaleString("vi-VN")} ₫`;
const stateLabel = { Cart: "Giỏ hàng", PendingPayment: "Chờ chuyển khoản", Paid: "Đã thanh toán", Invoiced: "Đã xuất hóa đơn", Completed: "Hoàn tất",NeedsReview: "Cần đối soát", Pending: "Chờ thanh toán", Unpaid: "Chưa thanh toán", Cancelled:"Đã hủy",Expired:"Hết hạn",Failed:"Thất bại" };
const waitingForDelivery = order => order?.paymentState === "Paid"
  && ["Paid", "Invoiced"].includes(order.status)
  && (order.handoverState == null || order.handoverState === "Pending");

export default function GoodsPaymentPage({ initialOrderId }) {
  const [orders, setOrders] = useState([]);
  const [order, setOrder] = useState(null);
  const [received, setReceived] = useState("");
  const [cashAcknowledged, setCashAcknowledged] = useState(false);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  const [message, setMessage] = useState("");
  useEffect(() => {
    let active = true;
    async function load() {
      try {
        const list = await workflowRequest(root);
        if (active) setOrders(list);
        const id = initialOrderId ?? new URLSearchParams(window.location.search).get("goodsOrderId");
        if (id && /^\d+$/.test(id)) {
          const detail = await workflowRequest(`${root}/${id}`);
          if (active) setOrder(detail);
        }
      } catch (e) { if (active) setError(e.message); }
    }
    load();
    return () => { active = false; };
  }, [initialOrderId]);

  async function run(action) {
    setBusy(true); setError(""); setMessage("");
    try { await action(); } catch (e) { setError(e.message); } finally { setBusy(false); }
  }
  async function select(id) {
    setOrder(null); setReceived(""); setCashAcknowledged(false);
    if (id) await run(async () => setOrder(await workflowRequest(`${root}/${id}`)));
  }
  async function mutate(action, body) {
    await run(async () => {
      const updated = await workflowRequest(`${root}/${order.id}/${action}`, "POST", body);
      setOrder(updated);
      setOrders(list => list.map(o => o.id === updated.id ? updated : o));
      setMessage(action === "deliver" ? "Đã giao đơn và cập nhật tồn kho, doanh số." :
        action === "receive" ? "Đã xác nhận khách nhận hàng." :
        action === "invoice" ? "Đã xuất hóa đơn." :
        updated.paymentState === "Paid" ? "Đã xác nhận đủ tiền cho đơn hàng hóa." :
        updated.paymentState === "NeedsReview" ? "Giao dịch cần đối soát. Đơn chưa được xác nhận thanh toán." :
        action === "confirm-transfer" ? "Chưa có giao dịch đủ điều kiện. Hãy kiểm tra lại sau khi khách chuyển khoản." : "Đã tạo hướng dẫn chuyển khoản.");
    });
  }
  const cart = order?.status?.toLowerCase() === "cart";
  const paid = order?.paymentState === "Paid";
  const waiting = orders.filter(waitingForDelivery);
  const otherOrders = orders.filter(item => !waitingForDelivery(item));
  return <SectionLayout className="goods-orders-page" title="Xử lý đơn hàng" description="Xem đơn người chơi và đơn tại quầy, xác nhận thanh toán và bàn giao.">
    <div className="workflow">
      {error && <p className="workflow-error" role="alert">{error}</p>}
      {message && <p role="status">{message}</p>}
      <div className="workflow-actions"><button className="button button-secondary" disabled={busy} onClick={() => run(async () => {
        setOrders(await workflowRequest(root));
        if (order) setOrder(await workflowRequest(`${root}/${order.id}`));
      })}>Làm mới danh sách</button></div>
      <section aria-labelledby="goods-waiting-heading">
        <h3 id="goods-waiting-heading">Chờ giao ({waiting.length})</h3>
        {waiting.length === 0 ? <p>Chưa có đơn đã thanh toán chờ giao.</p> : <div className="workflow-table">
          <table>
            <thead><tr><th>Đơn hàng</th><th>Khách hàng</th><th>Đã thanh toán</th><th>Thao tác</th></tr></thead>
            <tbody>{waiting.map(item => <tr key={item.id}>
              <td>{item.orderCode}</td><td>{item.customerName || "Khách tại quầy"}</td><td>{money(item.totalAmount)}</td>
              <td><button type="button" className="button button-secondary" disabled={busy}
                aria-label={`Xem đơn ${item.orderCode}`} onClick={() => select(item.id)}>{order?.id === item.id ? "Đang xem" : "Xem đơn"}</button></td>
            </tr>)}</tbody>
          </table>
        </div>}
      </section>
      <label>Đơn khác<select disabled={busy} value={waitingForDelivery(order) ? "" : order?.id ?? ""} onChange={e => select(e.target.value)}>
        <option value="">Chọn đơn hàng</option>{otherOrders.map(o => <option key={o.id} value={o.id}>{o.orderCode}{o.customerName ? ` · ${o.customerName}` : ""} · {money(o.totalAmount)} · {stateLabel[o.status] || o.status}</option>)}
      </select></label>
      {!orders.length && <p>Cơ sở này chưa có đơn hàng.</p>}
      {order && <>
        <h3>{order.orderCode} · {order.customerName || "Khách tại quầy"}</h3>
        <p>{stateLabel[order.status] || order.status} · {stateLabel[order.paymentState] || order.paymentState || "Chưa thanh toán"}</p>
        <div className="workflow-table"><table><thead><tr><th>Sản phẩm</th><th>Số lượng</th><th>Đơn giá{order.vat && " (đã gồm VAT)"}</th><th>Thành tiền</th></tr></thead><tbody>
          {order.lines.map(line => (
            <tr key={line.productId}>
              <td><div className="product-with-photo"><ProductPhoto sku={line.sku} productId={line.productId} />{line.name}</div></td>
              <td>{line.quantity}</td>
              <td>{money(line.unitPriceVnd)}</td>
              <td>{money(line.subtotalVnd)}</td>
            </tr>
          ))}
        </tbody></table></div>
        <VatSummary vat={order.vat} />
        <strong>Tổng thanh toán: {money(order.totalAmount)}</strong>
        {order.expiresAt && !paid && <p>Hạn giữ hàng: {new Date(order.expiresAt).toLocaleString('vi-VN')}</p>}
        {!paid && order.paymentState!=='NeedsReview' && order.status!=='Cancelled' && <button className="button button-secondary" disabled={busy} onClick={()=>mutate('cancel')}>Hủy đơn / trả hàng giữ về kho</button>}
        {cart && <>
          <button className="button button-primary" disabled={busy} onClick={() => mutate("payment-instructions")}>Tạo mã chuyển khoản</button>
          <fieldset disabled={busy}><legend>Thanh toán tiền mặt</legend>
            <label>Số tiền khách đưa (VND)<input type="number" min="1" step="1" value={received} onChange={e => setReceived(e.target.value)} /></label>
            {received !== '' && Number(received) > order.totalAmount && <p role="status">Tiền thừa dự kiến: {money(Number(received) - order.totalAmount)}. Trường hợp trả tiền thừa đang chờ quy trình xử lý; chưa thể xác nhận thanh toán.</p>}
            {received !== '' && Number(received) < order.totalAmount && <p role="status">Còn thiếu: {money(order.totalAmount - Number(received))}.</p>}
            <label><span><input style={{ width: "auto" }} type="checkbox" checked={cashAcknowledged} onChange={e => setCashAcknowledged(e.target.checked)} /> Tôi đã nhận đủ tiền mặt cho đơn này.</span></label>
          </fieldset>
          <button className="button button-secondary" disabled={busy || !cashAcknowledged || Number(received) !== order.totalAmount} onClick={() => mutate("confirm-cash", { receivedAmount: Number(received) })}>Xác nhận đã nhận tiền mặt</button>
        </>}
        {order.referenceCode && <p>Mã thanh toán: <strong>{order.referenceCode}</strong></p>}
        {order.checkoutUrl && <>
          <p>Quét mã để mở trang thanh toán payOS và dùng mã QR ngân hàng trên trang đó.</p>
          <QRCodeSVG value={order.checkoutUrl} size={200} title="Mở thanh toán hàng hóa trên payOS" />
          <a href={order.checkoutUrl} target="_blank" rel="noreferrer">Mở hướng dẫn chuyển khoản</a>
          {order.expiresAt && <p>Hạn thanh toán: {new Date(order.expiresAt).toLocaleString("vi-VN", { timeZone: "Asia/Ho_Chi_Minh" })}</p>}
        </>}
        {!paid && order.paymentMethod === "payos" && <div className="workflow-actions">
          {order.paymentState === "Pending" && !order.checkoutUrl && <button className="button button-secondary" disabled={busy} onClick={() => mutate("payment-instructions")}>Lấy lại hướng dẫn chuyển khoản</button>}
          <button className="button button-primary" disabled={busy || order.paymentState === "NeedsReview"} onClick={() => mutate("confirm-transfer")}>Kiểm tra chuyển khoản</button>
        </div>}
        <GoodsHandoverPanel order={order} canDeliver={waitingForDelivery(order)} busy={busy} onAction={mutate} />
        {paid && !order.invoice && <button className="button button-secondary" disabled={busy} onClick={() => mutate("invoice")}>Xuất hóa đơn</button>}
        {order.invoice && <article className="goods-invoice" aria-label="Hóa đơn bán hàng">
          <h3>Hóa đơn {order.invoice.code}</h3>
          <p>Đơn: {order.invoice.orderCode} · Mã thanh toán: {order.invoice.paymentReference}</p>
          <p>Ngày xuất: {new Date(order.invoice.issuedAt).toLocaleString("vi-VN", { timeZone: "Asia/Ho_Chi_Minh" })}</p>
          <p>Khách hàng: {order.invoice.customerName || "Khách tại quầy"}</p>
          <VatSummary vat={order.invoice.vat} />
          <p>Đã thanh toán {money(order.invoice.totalAmount)} · {order.invoice.method === "cash" ? "Tiền mặt" : "Chuyển khoản"}</p>
          <div className="workflow-table"><table><thead><tr><th>Sản phẩm</th><th>Số lượng</th><th>Thành tiền</th></tr></thead><tbody>{order.invoice.lines.map((line, i) => <tr key={i}><td>{line.name}</td><td>{line.quantity}</td><td>{money(line.subtotalVnd)}</td></tr>)}</tbody></table></div>
          <button className="button button-secondary" onClick={()=>window.print()}>In lại hóa đơn</button>
          <button className="button button-secondary" onClick={() => {
            const invoice = order.invoice;
            const text = [`TKSC — HÓA ĐƠN ${invoice.code}`, `Đơn: ${invoice.orderCode}`, `Ngày: ${new Date(invoice.issuedAt).toLocaleString("vi-VN", { timeZone: "Asia/Ho_Chi_Minh" })}`, `Khách: ${invoice.customerName || "Khách tại quầy"}`,
              ...invoice.lines.map(l => `${l.name} | ${l.quantity} x ${money(l.unitPriceVnd)} | ${money(l.subtotalVnd)}`),
              ...(invoice.vat ? [`Trước thuế: ${money(invoice.vat.beforeVatVnd)}`, `VAT ${invoice.vat.ratePercent}%: ${money(invoice.vat.vatVnd)}`] : []),
              `Tổng: ${money(invoice.totalAmount)}`, `Thanh toán: ${invoice.method}`, `Mã: ${invoice.paymentReference}`].join("\n");
            const url = URL.createObjectURL(new Blob(["\uFEFF", text], { type: "text/plain;charset=utf-8" }));
            const a = document.createElement("a"); a.href = url; a.download = `${invoice.code}.txt`; a.click();
            window.setTimeout(() => URL.revokeObjectURL(url), 1000);
          }}>Tải hóa đơn</button>
        </article>}
      </>}
    </div>
  </SectionLayout>;
}
