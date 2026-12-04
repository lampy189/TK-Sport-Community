import { useEffect } from 'react';
import { workflowRequest } from '../workflowClient';

export function openGoodsCheckout(order, view) {
  if (!order.checkoutUrl) throw new Error('Chưa nhận được link payOS. Vui lòng thử lại.');
  const checkout = new URL(order.checkoutUrl);
  if (checkout.protocol !== 'https:') throw new Error('Link thanh toán không hợp lệ.');

  const current = new URL(window.location.href);
  for (const key of ['orderId', 'code', 'id', 'cancel', 'status', 'orderCode']) current.searchParams.delete(key);
  current.searchParams.set('goodsOrderId', order.id);
  current.searchParams.set('view', view);
  window.history.replaceState(window.history.state, '', current);
  window.location.assign(checkout);
}

export function useGoodsPaymentSync({ endpoint, enabled, onUpdate }) {
  useEffect(() => {
    if (!enabled || !endpoint) return;

    let active = true;
    let checking = false;
    let lastCheck = -Infinity;
    async function sync() {
      if (!active || checking || document.hidden || Date.now() - lastCheck < 4000) return;
      checking = true;
      lastCheck = Date.now();
      try {
        const order = await workflowRequest(endpoint, 'POST');
        if (active) onUpdate(order);
      } catch {
        // A temporary gateway or network failure is retried while the order is pending.
      } finally {
        checking = false;
      }
    }
    void sync();
    const timer = window.setInterval(sync, 10000);
    window.addEventListener('pageshow', sync);
    window.addEventListener('focus', sync);
    document.addEventListener('visibilitychange', sync);
    return () => {
      active = false;
      window.clearInterval(timer);
      window.removeEventListener('pageshow', sync);
      window.removeEventListener('focus', sync);
      document.removeEventListener('visibilitychange', sync);
    };
  }, [endpoint, enabled, onUpdate]);
}
