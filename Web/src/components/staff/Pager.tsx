// Thanh số trang cuối bảng (D-223): "Hiện 21–40 trong 236", ô chọn số dòng mỗi trang và ‹ 1 2 3 … 12 ›.
//   <Pager page={list.page} total={q.data?.total} busy={q.isPlaceholderData} onPage={list.setPage} />
// busy: đang tải trang mới, total còn là của lần trước.
// total chưa có (đang tải) thì không hiện; trang vượt quá trang cuối (vừa xóa dòng cuối) thì tự lùi về.
import { useEffect, useRef } from 'react'
import { Select } from './Field'
import { PAGE_SIZES, setPageSize, usePageSize } from './pageSize'
import { pageWindow } from './pageWindow'

const cell =
  'inline-flex min-h-11 min-w-11 items-center justify-center rounded-[8px] border px-2 text-[14px] font-bold focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-brand disabled:pointer-events-none disabled:opacity-40 md:min-h-9 md:min-w-9'

export function Pager({ page: asked, total, busy, onPage }: { page: number; total?: number; busy?: boolean; onPage: (n: number, replace?: boolean) => void }) {
  const size = usePageSize()
  const nav = useRef<HTMLElement>(null)
  const pages = Math.max(1, Math.ceil((total ?? 0) / size))
  const beyond = !busy && total !== undefined && asked > pages
  const page = Math.min(asked, pages) // trong lúc chờ lùi trang vẫn vẽ thanh, tránh mất tiêu điểm ở ô chọn số dòng
  useEffect(() => {
    if (beyond) onPage(pages, true)
  }, [beyond, pages, onPage])
  if (!total) return null
  const go = (n: number) => {
    onPage(n)
    // Bảng dài: đưa về đầu danh sách, nếu không người dùng vẫn đứng ở cuối trang mới.
    nav.current?.parentElement?.scrollIntoView?.({ block: 'start' })
  }
  const resize = (n: number) => {
    setPageSize(n)
    onPage(Math.floor(((page - 1) * size) / n) + 1, true) // vẫn ở trang chứa dòng đầu đang xem
  }
  return (
    <nav ref={nav} aria-label="Phân trang" className="flex flex-wrap items-center justify-between gap-3">
      <div className="flex flex-wrap items-center gap-x-4 gap-y-2">
        <p role="status" className="text-[13px] font-semibold text-ink-secondary">
          {busy ? 'Đang tải...' : pages === 1 ? `Tổng ${total} dòng` : `Hiện ${(page - 1) * size + 1}–${Math.min(page * size, total)} trong ${total}`}
        </p>
        {total > PAGE_SIZES[0] && (
          <label className="flex items-center gap-2 text-[13px] font-semibold text-ink-secondary">
            Số dòng mỗi trang
            <Select value={size} onChange={(e) => resize(Number(e.target.value))} className="w-20">
              {PAGE_SIZES.map((n) => (
                <option key={n} value={n}>
                  {n}
                </option>
              ))}
            </Select>
          </label>
        )}
      </div>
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
