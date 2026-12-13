// Giảm chuyển động khi hệ điều hành yêu cầu HOẶC học viên bật "Giảm chuyển động" trong Cài đặt (HV-GAME-15).
// CSS đã tắt animation qua data-pps-reduce-motion; chỗ chạy bằng JS (confetti, WAAPI) phải hỏi hàm này.
export function prefersReducedMotion(): boolean {
  if (typeof document !== 'undefined' && document.documentElement.dataset.ppsReduceMotion === '1') return true
  return typeof window !== 'undefined' && !!window.matchMedia?.('(prefers-reduced-motion: reduce)').matches
}
