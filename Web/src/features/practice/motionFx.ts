import { allowsMotion } from './QuestionFeedback'

// Nhún nhẹ khi học viên chọn đáp án hoặc đặt khối từ (tôn trọng prefers-reduced-motion).
export function popBounce(el: HTMLElement | null | undefined): void {
  if (!el || !allowsMotion()) return
  el.animate(
    [{ transform: 'scale(0.97)' }, { transform: 'scale(1.015)' }, { transform: 'scale(1)' }],
    { duration: 190, easing: 'cubic-bezier(0.22, 1, 0.36, 1)' },
  )
}

// Hiệu ứng trượt + nảy nhẹ cho khối vừa đặt vào vùng ghép câu.
export function slidePop(el: HTMLElement | null | undefined, fromY = 8): void {
  if (!el || !allowsMotion()) return
  el.animate(
    [
      { opacity: 0.7, transform: `translateY(${fromY}px) scale(0.97)` },
      { opacity: 1, transform: 'translateY(0) scale(1.01)' },
      { opacity: 1, transform: 'translateY(0) scale(1)' },
    ],
    { duration: 210, easing: 'cubic-bezier(0.22, 1, 0.36, 1)' },
  )
}

// Vẽ nét nối SVG mượt từ đầu này sang đầu kia khi vừa ghép một cặp mới.
export function drawLine(path: SVGPathElement | null | undefined): void {
  if (!path || !allowsMotion() || typeof path.getTotalLength !== 'function') return
  const length = path.getTotalLength()
  if (!Number.isFinite(length) || length <= 0) return
  path.style.strokeDasharray = `${length}`
  path.style.strokeDashoffset = `${length}`
  const anim = path.animate(
    [{ strokeDashoffset: length }, { strokeDashoffset: 0 }],
    { duration: 240, easing: 'ease-out' },
  )
  anim.onfinish = () => {
    path.style.strokeDasharray = ''
    path.style.strokeDashoffset = ''
  }
}
