// Từ khóa, bộ lọc và số trang của một danh sách nằm trên URL (D-223) để xem chi tiết xong quay lại vẫn đúng chỗ.
//   const list = useListParams({ q: '', status: 'OPEN' })   // giá trị mặc định không ghi lên URL
//   <SearchInput value={list.text} onChange={(e) => list.setText(e.target.value)} />
//   <Select value={list.params.status} onChange={(e) => list.set('status', e.target.value)} />
import { useCallback, useEffect, useRef, useState } from 'react'
import { useLocation, useSearchParams } from 'react-router'

const PAGE = 'trang'
// Địa chỉ gần nhất của từng danh sách, để breadcrumb "về danh sách" giữ trang và bộ lọc.
const last = new Map<string, string>()
export const listUrl = (path: string) => last.get(path) ?? path

export function useListParams<P extends { q: string }>(defaults: P, delay = 300) {
  const [sp, setSp] = useSearchParams()
  const { pathname, search } = useLocation()
  const base = useRef(defaults).current
  const params = Object.fromEntries(Object.entries(base).map(([k, d]) => [k, sp.get(k) ?? d])) as P
  const page = Math.max(1, Math.trunc(Number(sp.get(PAGE))) || 1)

  useEffect(() => {
    last.set(pathname, pathname + search)
  }, [pathname, search])

  const set = useCallback(
    (key: keyof P & string, value: string) =>
      setSp(
        (p) => {
          const n = new URLSearchParams(p)
          if (value === base[key]) n.delete(key)
          else n.set(key, value)
          n.delete(PAGE) // đổi điều kiện thì về trang 1
          return n
        },
        { replace: true },
      ),
    [setSp, base],
  )
  const setPage = useCallback(
    (n: number, replace = false) =>
      setSp(
        (p) => {
          const next = new URLSearchParams(p)
          if (n <= 1) next.delete(PAGE)
          else next.set(PAGE, String(n))
          return next
        },
        { replace },
      ),
    [setSp],
  )

  // Ô tìm gõ tới đâu hiện tới đó, ngừng gõ mới ghi lên URL; URL đổi từ ngoài (bấm lại menu) thì ô theo URL.
  const [text, setTextState] = useState(params.q)
  const written = useRef(params.q)
  const timer = useRef<ReturnType<typeof setTimeout>>(undefined)
  useEffect(() => {
    if (params.q === written.current) return
    written.current = params.q
    clearTimeout(timer.current)
    setTextState(params.q)
  }, [params.q])
  useEffect(() => () => clearTimeout(timer.current), [])
  // Hẹn giờ phải gọi bản set mới nhất: bộ lọc có thể vừa đổi trong lúc chờ, bản cũ sẽ ghi đè mất.
  const latest = useRef(set)
  useEffect(() => {
    latest.current = set
  }, [set])
  const setText = (v: string) => {
    setTextState(v)
    clearTimeout(timer.current)
    timer.current = setTimeout(() => {
      written.current = v.trim()
      latest.current('q', v.trim())
    }, delay)
  }
  // "Bỏ lọc": xóa từ khóa, mọi bộ lọc và số trang trong một lần ghi URL; next là giá trị đặt lại cùng lúc.
  // replace = false: ghi thêm vào lịch sử để nút Back của trình duyệt lùi về được.
  const reset = (next: Partial<P> = {}, replace = true) => {
    clearTimeout(timer.current)
    written.current = base.q
    setTextState(base.q)
    setSp(
      (p) => {
        const n = new URLSearchParams(p)
        for (const k of [...Object.keys(base), PAGE]) n.delete(k)
        for (const [k, v] of Object.entries(next)) if (v && v !== base[k as keyof P]) n.set(k, v as string)
        return n
      },
      { replace },
    )
  }
  return { params, page, text, setText, set, setPage, reset }
}
