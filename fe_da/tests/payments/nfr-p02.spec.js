import { test, expect } from '@playwright/test';

test('NFR-P02 keeps a pending payment visible after reload without processing it again', async ({ page }) => {
  const requests = [];
  const pendingResponses = [];
  const order = {
    id: 1,
    orderCode: 'SOCIAL-PERF-01',
    totalAmount: 25000,
    status: 'pending',
    expiresAt: new Date(Date.now() + 15 * 60_000).toISOString(),
    payments: [{ id: 41, referenceCode: 'PAY-PERF-01', status: 'pending', amountVnd: 25000 }],
    tickets: [{
      id: 51, orderId: 1, amountVnd: 25000, status: 'reserved',
      sportName: 'Badminton', courtName: 'Court test', venueName: 'Test venue',
      holderName: 'Player test', sessionDate: '2099-01-01',
      startTime: '18:00:00', endTime: '20:00:00',
    }],
  };

  await page.route('**/api/**', async route => {
    const request = route.request();
    const url = new URL(request.url());
    requests.push({ method: request.method(), path: url.pathname });

    if (url.pathname === '/api/auth/csrf') {
      return route.fulfill({ json: { token: 'test-token' } });
    }
    if (url.pathname.endsWith('/commerce/payment/tickets')) {
      return route.fulfill({ json: [] });
    }
    if (url.pathname.endsWith('/commerce/payment/orders/1/refresh')) {
      await new Promise(resolve => setTimeout(resolve, 300));
      pendingResponses.push({
        orderId: order.id,
        orderCode: order.orderCode,
        status: order.status,
        paymentReference: order.payments[0].referenceCode,
        paymentStatus: order.payments[0].status,
      });
      return route.fulfill({ json: order });
    }
    if (url.pathname.endsWith('/commerce/payment/orders/1') && request.method() === 'GET') {
      return route.fulfill({ json: order });
    }
    return route.fulfill({ status: 404, json: { message: 'Unexpected test request' } });
  });

  await page.goto('/tests/payments/?screen=nfr-p02&orderId=1');
  await expect(page.getByText('Đang chờ xác nhận', { exact: true })).toBeVisible();
  await expect(page.getByText('Mã đơn: SOCIAL-PERF-01', { exact: true })).toBeVisible();
  await page.reload();
  await expect(page.getByText('Đang chờ xác nhận', { exact: true })).toBeVisible();
  await expect(page.getByText('Mã đơn: SOCIAL-PERF-01', { exact: true })).toBeVisible();

  expect(requests.filter(request => request.path.endsWith('/orders/1/refresh'))).toHaveLength(2);
  expect(pendingResponses).toHaveLength(2);
  expect(pendingResponses[0]).toEqual(pendingResponses[1]);
  expect(pendingResponses[0]).toMatchObject({
    orderId: 1,
    orderCode: 'SOCIAL-PERF-01',
    status: 'pending',
    paymentReference: 'PAY-PERF-01',
    paymentStatus: 'pending',
  });
  expect(requests.some(request => request.path.endsWith('/orders/1/process'))).toBe(false);
  expect(requests.filter(request => request.method === 'POST' && /orders$/.test(request.path))).toHaveLength(0);
});
