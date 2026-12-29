import test from 'node:test';
import assert from 'node:assert/strict';
import { previewVat } from '../../src/components/previewVat.js';

test('Cart rounds VAT on each unit before multiplying quantities', () => {
  assert.deepEqual(previewVat([{ price: 10007, quantity: 3 }, { price: 50000, quantity: 1 }]),
    { ratePercent: 8, beforeVatVnd: 80021, vatVnd: 6403, totalVnd: 86424 });
});

test('Ticket preview recomputes for multiple seats and slots', () => {
  assert.equal(previewVat([{ price: 100000, quantity: 1 }]).totalVnd, 108000);
  assert.equal(previewVat([{ price: 40000, quantity: 4 }, { price: 50000, quantity: 4 }]).totalVnd, 388800);
  assert.equal(previewVat([]).totalVnd, 0);
});
