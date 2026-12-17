// Thanh số trang cuối bảng (D-223): "Hiện 21–40 trong 236" và ‹ 1 2 3 … 12 ›.
//   <Pager page={list.page} size={20} total={q.data?.total} busy={q.isPlaceholderData} onPage={list.setPage} />
// busy: đang tải trang mới, total còn là của lần trước.
// total chưa có (đang tải) thì không hiện; trang vượt quá trang cuối (vừa xóa dòng cuối) thì tự lùi về.
import { useEffect, useRef } from 'react'
import { pageWindow } from './pageWindow'

const cell =
  'inline-flex min-h-11 min-w-11 items-center justify-center rounded-[8px] border px-2 text-[14px] font-bold focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-brand disabled:pointer-events-none disabled:opacity-40 md:min-h-9 md:min-w-9'

export function Pager({ page, size, total, busy, onPage }: { page: number; size: number; total?: number; busy?: boolean; onPage: (n: number, replace?: boolean) => void }) {
  const nav = useRef<HTMLElement>(null)
  const pages = Math.max(1, Math.ceil((total ?? 0) / size))
  const beyond = !busy && total !== undefined && page > pages
  useEffect(() => {
    if (beyond) onPage(pages, true)
  }, [beyond, pages, onPage])
  if (!total || beyond) return null
  const go = (n: number) => {
    onPage(n)
    // Bảng dài: đưa về đầu danh sách, nếu không người dùng vẫn đứng ở cuối trang mới.
    nav.current?.parentElement?.scrollIntoView?.({ block: 'start' })
  }
  return (
    <nav ref={nav} aria-label="Phân trang" className="flex flex-wrap items-center justify-between gap-3">
      <p role="status" className="text-[13px] font-semibold text-ink-secondary">
        {busy ? 'Đang tải...' : pages === 1 ? `Tổng ${total} dòng` : `Hiện ${(page - 1) * size + 1}–${Math.min(page * size, total)} trong ${total}`}
      </p>
      {pages > 1 && (
        <div className="flex flex-wrap items-center gap-1">
          <button type="button" aria-label="Trang trước" disabled={page === 1} onClick={() => go(page - 1)} className={`${cell} border-line bg-surface text-ink hover:bg-page`}>
            ‹
          </button>
          {pageWindow(page, pages).map((n, i) =>
            n === null ? (
              <span key={`gap-${i}`} aria-hidden="true" className="px-1 text-ink-muted">
                …
              </span>
            ) : (
              <button
                key={n}
                type="button"
                aria-label={`Trang ${n}`}
                aria-current={n === page ? 'page' : undefined}
                onClick={() => n !== page && go(n)}
                className={`${cell} ${n === page ? 'border-brand-strong bg-brand-strong text-white' : 'border-line bg-surface text-ink hover:bg-page'}`}
              >
                {n}
              </button>
            ),
          )}
          <button type="button" aria-label="Trang sau" disabled={page === pages} onClick={() => go(page + 1)} className={`${cell} border-line bg-surface text-ink hover:bg-page`}>
            ›
          </button>
        </div>
      )}
    </nav>
  )
}
