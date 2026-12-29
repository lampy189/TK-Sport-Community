// Preview only. Saved orders use the API breakdown, including its rounding.
export function previewVat(lines) {
  let beforeVatVnd = 0;
  let vatVnd = 0;
  for (const { price, quantity } of lines) {
    beforeVatVnd += price * quantity;
    vatVnd += Math.round(price * 8 / 100) * quantity;
  }
  return { ratePercent: 8, beforeVatVnd, vatVnd, totalVnd: beforeVatVnd + vatVnd };
}
