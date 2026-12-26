import { useLayoutEffect, type RefObject } from 'react'

// Mỗi khu (quản trị, giáo vụ, giảng dạy) dựng sidebar riêng nên đổi khu là dựng lại; nhớ vị trí cuộn ở mức module để không về đầu.
let savedTop = 0
// scrollTop thực sau lần khôi phục gần nhất (nếu làm thay đổi vị trí), để nhận ra sự kiện cuộn do code gây ra.
let restoredTop: number | null = null

/** Mục đang chọn (aria-current="page") chưa hiện trọn trong nav thì cuộn vào, không hoạt ảnh. */
export function revealActive(nav: HTMLElement | null) {
  const item = nav?.querySelector<HTMLElement>('[aria-current="page"]')
  if (!nav || !item) return
  const n = nav.getBoundingClientRect()
  const r = item.getBoundingClientRect()
  if (r.top < n.top || r.bottom > n.bottom) item.scrollIntoView({ block: 'nearest', behavior: 'auto' })
}

/**
 * Khôi phục vị trí cuộn trước khi vẽ, lưu lại khi cuộn; đổi trang thì đưa mục đang chọn vào tầm nhìn. active = nav đang cuộn được.
 * content đổi (menu nạp xong sau khi quyền về) thì làm lại, vì lúc nav còn trống scrollTop bị kẹp về 0.
 */
export function useNavScrollMemory(ref: RefObject<HTMLElement | null>, pathname: string, content: unknown, active = true) {
  useLayoutEffect(() => {
    const el = ref.current
    if (!el || !active) return
    const onScroll = () => {
      // Sự kiện do chính lần khôi phục gây ra (có thể đã bị kẹp bởi menu ngắn hơn) không được ghi đè vị trí đã nhớ.
      if (restoredTop !== null) {
        const mine = el.scrollTop === restoredTop
        restoredTop = null
        if (mine) return
      }
      savedTop = el.scrollTop
    }
    el.addEventListener('scroll', onScroll, { passive: true })
    return () => el.removeEventListener('scroll', onScroll)
  }, [ref, active])

  useLayoutEffect(() => {
    const el = ref.current
    if (!el || !active) return
    const before = el.scrollTop
    el.scrollTop = savedTop
    restoredTop = el.scrollTop !== before ? el.scrollTop : null
  }, [ref, active, content])

  useLayoutEffect(() => {
    if (active) revealActive(ref.current)
  }, [ref, pathname, active, content])
}
