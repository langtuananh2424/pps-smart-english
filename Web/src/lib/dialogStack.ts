import { useEffect, useRef } from 'react'

// Hộp thoại lồng nhau: chỉ hộp trên cùng xử lý Esc và bẫy Tab.
const stack: symbol[] = []

export function useDialogStack() {
  const id = useRef(Symbol('dialog')).current
  useEffect(() => {
    stack.push(id)
    return () => {
      const i = stack.indexOf(id)
      if (i >= 0) stack.splice(i, 1)
    }
  }, [id])
  const isTop = () => stack[stack.length - 1] === id
  // Esc đã có hộp xử lý (preventDefault) thì hộp khác bỏ qua, kể cả khi hộp đó vừa gỡ khỏi chồng.
  const claimEsc = (e: KeyboardEvent) => {
    if (e.key !== 'Escape' || e.defaultPrevented || !isTop()) return false
    e.preventDefault()
    return true
  }
  return { isTop, claimEsc }
}

const FOCUSABLE = 'a[href], button, input, select, textarea, summary, [tabindex]:not([tabindex="-1"])'

// Giữ Tab trong hộp thoại để không lọt ra trang nền (A11Y-08).
export function trapTab(e: KeyboardEvent, box: HTMLElement | null) {
  if (e.key !== 'Tab' || !box) return
  const items = [...box.querySelectorAll<HTMLElement>(FOCUSABLE)].filter((el) => !el.hasAttribute('disabled') && el.getClientRects().length > 0)
  if (items.length === 0) return
  const first = items[0]
  const last = items[items.length - 1]
  const inside = box.contains(document.activeElement)
  if (e.shiftKey && (!inside || document.activeElement === first || document.activeElement === box)) {
    e.preventDefault()
    last.focus()
  } else if (!e.shiftKey && (!inside || document.activeElement === last)) {
    e.preventDefault()
    first.focus()
  }
}
