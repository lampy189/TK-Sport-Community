import { request as authenticatedRequest } from "../../api";
// Real checkout is the default. Simulation must be enabled explicitly.
export const demoMode = import.meta.env.DEV && import.meta.env.VITE_PAYMENT_MODE === "demo";
const storageKey = "tksc-payment-demo-v1";
export function newDemoOrder() {
  const sessionDate = new Intl.DateTimeFormat('en-CA', { timeZone: 'Asia/Ho_Chi_Minh' }).format(new Date(Date.now() + 86400000));
  return {
    id: 1, orderCode: "SOC-DEMO-001", totalAmount: 43200, vat: { ratePercent: 8, beforeVatVnd: 40000, vatVnd: 3200, totalVnd: 43200 }, status: "pending",
    expiresAt: new Date(Date.now() + 15 * 60000).toISOString(), payments: [],
    tickets: [{ id: 1, orderId: 1, playerId: 1, sessionId: 1, amountVnd: 43200, status: "reserved",
      sportName: 'Badminton', courtName: 'Sân cầu lông · Demo', venueName: 'TKSC Vĩnh Phúc · Demo',
      holderName: 'Hyune (demo)', sessionDate, startTime: '18:00:00', endTime: '20:00:00',
      timeLabel: '18:00 - 20:00', canManage: true }],
  };
}
function readDemo() {
  try {
    const value = JSON.parse(localStorage.getItem(storageKey));
    if (value?.id === 1 && Array.isArray(value.payments) && Array.isArray(value.tickets)) return value;
  } catch { /* Corrupted or unavailable storage starts a new preview. */ }
  return newDemoOrder();
}
function saveDemo(order) {
  localStorage.setItem(storageKey, JSON.stringify(order));
  return order;
}
async function request(path, body) {
  const response = await authenticatedRequest(`/api/v1/commerce/payment/${path}`, {
    cache: "no-store",
    credentials: "same-origin",
    headers: { "Content-Type": "application/json", "X-TKSC-Request": "1" },
    ...(body === undefined ? {} : { method: "POST", body: JSON.stringify(body) }),
  });
  if (!response.ok) {
    const data = await response.json().catch(() => ({}));
    throw new Error(data.message || ({
      401: "Vui lòng đăng nhập để tiếp tục.", 403: "Bạn không có quyền xem nội dung này.",
      404: "Không tìm thấy đơn của bạn.", 409: "Trạng thái đơn đã thay đổi. Vui lòng tải lại.",
    }[response.status] || "Không kết nối được dịch vụ thanh toán. Vui lòng thử lại."));
  }
  return response.json();
}
export const paymentClient = {
  getAssignedSessions: async () => {
    const response = await authenticatedRequest('/api/v1/referee/sessions', {
      cache: 'no-store',
      credentials: 'same-origin',
    });
    if (!response.ok) {
      const data = await response.json().catch(() => ({}));
      throw new Error(data.message || 'Không thể tải danh sách buổi được phân công.');
    }
    return response.json();
  },
  getSessionRoster: async sessionId => {
    const response = await authenticatedRequest(`/api/v1/referee/sessions/${sessionId}/attendees`, { cache: 'no-store', credentials: 'same-origin' });
    if (!response.ok) {
      const data = await response.json().catch(() => ({}));
      throw new Error(data.message || 'Không thể tải danh sách người chơi của buổi.');
    }
    return response.json();
  },
  sendCheckInReminder: async (sessionId, ticketId) => {
    const response = await authenticatedRequest(`/api/v1/referee/sessions/${sessionId}/attendees/${ticketId}/reminder`, { method: 'POST' });
    if (!response.ok) {
      const data = await response.json().catch(() => ({}));
      throw new Error(data.message || 'Chưa thể gửi nhắc điểm danh. Vui lòng thử lại.');
    }
  },
  inspectTicket: (code, sessionId) => request('check-in/inspect', { ticketCode: code, sessionId }),
  checkIn: (code, sessionId, expectedTicketId) => request('check-in/confirm', { ticketCode: code, sessionId, expectedTicketId }),
  cancel: async (id) => {
    if (!demoMode) return request('tickets/' + id + '/cancel', {});
    const order = readDemo();
    const ticket = order.tickets.find(t => t.id === id);
    if (!ticket || ticket.status === 'cancelled') throw new Error('Vé không còn có thể hủy.');
    if (order.status === 'review_required') throw new Error('Đơn đang kiểm tra thanh toán.');
    const refundAmountVnd = order.status === 'paid' ? ticket.amountVnd : 0;
    ticket.status = 'cancelled';
    if (refundAmountVnd) { ticket.refundStatus = 'requested'; ticket.refundAmountVnd = refundAmountVnd; }
    else {
      order.totalAmount = order.tickets.filter(t => t.status !== 'cancelled').reduce((sum,t) => sum+t.amountVnd,0);
      if (!order.totalAmount) { order.status = 'cancelled'; order.vat = null; }
      order.payments.filter(p => p.status === 'pending').forEach(p => { p.status = 'failed'; });
    }
    saveDemo(order);
    return { status: 'cancelled', refundAmountVnd };
  },
  display: (id) => demoMode ? Promise.resolve(saveDemo(readDemo())) : request(`orders/${id}`),
  refresh: (id) => demoMode ? Promise.resolve(saveDemo(readDemo())) : request(`orders/${id}/refresh`, {}),
  tickets: () => demoMode ? Promise.resolve(readDemo().tickets.map(t => ({
    ...t, valid: t.status === "confirmed" && readDemo().status === "paid",
    orderStatus: readDemo().status, expiresAt: readDemo().expiresAt, paymentStatus: readDemo().payments[0]?.status ?? null,
  }))) : request("tickets"),
  reviews: () => demoMode ? Promise.resolve(readDemo().payments.filter(p => p.status === "review_required")
    .map(p => ({ ...p, orderId: 1, reasons: [{ newValue: readDemo().reviewReason }] }))) : request("reviews"),
  process: async (id) => {
    if (!demoMode) return request(`orders/${id}/process`, {});
    const order = readDemo();
    if (order.status !== "pending" || Date.parse(order.expiresAt) <= Date.now())
      throw new Error("Đơn đã hết hạn hoặc không còn đủ điều kiện thanh toán.");
    if (!order.payments.some(p => p.status === "pending")) order.payments.unshift({
      id: Date.now(), referenceCode: `DEMO${Date.now()}`, status: "pending", amountVnd: order.totalAmount,
    });
    saveDemo(order);
    return order.payments[0];
  },
  review: async (id, reason) => {
    if (!demoMode) return request(`orders/${id}/review`, { reason });
    const order = readDemo();
    if (order.status === "paid" || !order.payments.length) throw new Error("Không có giao dịch cần kiểm tra.");
    order.status = "review_required";
    order.payments[0].status = "review_required";
    order.reviewReason = reason;
    return saveDemo(order);
  },
  simulate: async (outcome) => {
    if (!demoMode) throw new Error("Chỉ khả dụng trong bản minh họa.");
    const order = readDemo();
    if (order.status !== "pending" || order.payments[0]?.status !== "pending")
      throw new Error("Giao dịch đã được xử lý.");
    const status = outcome === "success"
      ? (Date.parse(order.expiresAt) <= Date.now() ? "review_required" : "paid")
      : outcome === "mismatch" ? "review_required" : "failed";
    order.payments[0].status = status;
    order.status = status === "failed" ? "pending" : status;
    if (status === "review_required") order.reviewReason = "Giao dịch sai số tiền hoặc xác nhận sau hạn thanh toán.";
    if (status === "paid") order.tickets = order.tickets.map(t => ({
      ...t, status: "confirmed", ticketCode: `DEMO-TK-${t.id}`,
    }));
    return saveDemo(order);
  },
  reset: () => saveDemo(newDemoOrder()),
};
