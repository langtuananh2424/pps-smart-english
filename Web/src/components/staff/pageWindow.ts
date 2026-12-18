// Các số trang cần hiện: trang đầu, trang cuối và lân cận trang đang xem; null là dấu "…".
export function pageWindow(page: number, pages: number): (number | null)[] {
  const keep = [...new Set([1, page - 1, page, page + 1, pages])].filter((n) => n >= 1 && n <= pages).sort((a, b) => a - b)
  const out: (number | null)[] = []
  for (const n of keep) {
    const prev = out.at(-1)
    if (typeof prev === 'number' && n - prev === 2) out.push(n - 1) // thiếu đúng một trang thì hiện luôn số đó
    else if (typeof prev === 'number' && n - prev > 2) out.push(null)
    out.push(n)
  }
  return out
}
