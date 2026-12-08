import { useEffect, useRef, type RefObject } from 'react'

// Phím tắt màn làm bài (desktop). Bảng này cũng hiện ở Cài đặt nhanh.
export const QUIZ_KEYS: [string, string][] = [
  ['A–D / 1–4', 'Chọn đáp án'],
  ['Enter', 'Kiểm tra / Câu tiếp / Nộp bài'],
  ['← →', 'Đổi câu'],
  ['Space', 'Phát / dừng audio'],
]

const typing = (t: EventTarget | null) =>
  t instanceof HTMLElement && (t.isContentEditable || /^(INPUT|TEXTAREA|SELECT)$/.test(t.tagName))

const click = (el: Element | null | undefined) => {
  if (el instanceof HTMLButtonElement && !el.disabled) el.click()
}

interface Opts {
  article: RefObject<HTMLElement | null>
  enabled: boolean
  index: number
  count: number
  onGo: (i: number) => void
}

// Hành động lấy từ DOM (đáp án trong article, nút có data-key-*) để không phải nối dây vào từng dạng câu.
export function useQuizKeys({ article, enabled, index, count, onGo }: Opts) {
  const state = useRef({ enabled, index, count, onGo })
  state.current = { enabled, index, count, onGo }

  useEffect(() => {
    const onKey = (e: KeyboardEvent) => {
      const s = state.current
      if (!s.enabled || e.defaultPrevented || e.ctrlKey || e.metaKey || e.altKey || e.isComposing) return
      // Ô một dòng đánh dấu data-enter-submit (gõ đáp án): Enter = nút chính; các phím khác để gõ chữ
      const submitField = e.key === 'Enter' && e.target instanceof HTMLInputElement && e.target.hasAttribute('data-enter-submit')
      if (typing(e.target) && !submitField) return
      if (document.querySelector('[role="dialog"], [role="alertdialog"]')) return
      const art = article.current
      const target = e.target instanceof Element ? e.target : null
      // Nút đang focus ngoài khung câu (thanh số câu, header...) giữ hành vi Enter/Space gốc
      const nativeBtn = !!target?.closest('button, a, [role="button"]') && !art?.contains(target)
      const key = e.key

      if (key === 'Enter' || key === ' ') {
        if (nativeBtn) return
        const btn = document.querySelector(key === 'Enter' ? '[data-key-enter]' : '[data-key-space]')
        if (!btn) return
        e.preventDefault()
        return click(btn)
      }
      if (key === 'ArrowLeft' || key === 'ArrowRight') {
        const n = s.index + (key === 'ArrowLeft' ? -1 : 1)
        if (n < 0 || n >= s.count) return
        e.preventDefault()
        return s.onGo(n)
      }
      // Chỉ câu có một nhóm lựa chọn (MCQ, chọn nhiều); câu nhiều nhóm (nối đáp án) bỏ qua
      const groups = art?.querySelectorAll('[role="radiogroup"]') ?? []
      const opts = art?.querySelectorAll('[role="radio"], [role="checkbox"]') ?? []
      if (groups.length > 1 || !opts.length) return
      const i = /^[1-9]$/.test(key) ? Number(key) - 1 : /^[a-z]$/i.test(key) ? key.toLowerCase().charCodeAt(0) - 97 : -1
      if (i < 0 || i >= opts.length) return
      e.preventDefault()
      click(opts[i])
    }
    window.addEventListener('keydown', onKey)
    return () => window.removeEventListener('keydown', onKey)
  }, [article])
}
