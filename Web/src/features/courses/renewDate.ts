// D-33: gia hạn khi còn hạn thì cộng dồn vào ngày hết hạn; đã hết hạn thì tính từ hôm nay.
// shortcut: cộng theo ngày dương lịch của máy, backend (EntitlementGranter) là nguồn thật khi thanh toán.
export function newExpiry(expiresAt: string | null, accessDays: number, now = Date.now()) {
  const base = Math.max(now, expiresAt ? new Date(expiresAt).getTime() : now)
  return new Date(base + accessDays * 86_400_000)
}
