import { useState } from 'react'
import { Link } from 'react-router'
import { LoadError, LoadingState, StateCard, stateBtnPrimary } from '../../components/states'
import { VN_TZ, vnToday } from '../home/format'
import { pillNeutral } from '../practice/questions/ui'
import { useQuotaHistory, type HistoryEntry } from './api'

const SOURCE = { PERIODIC: 'Lượt định kỳ', POOL: 'Lượt mua thêm' }
const FILTERS = [['ALL', 'Tất cả'], ['PERIODIC', SOURCE.PERIODIC], ['POOL', SOURCE.POOL]] as const
type Filter = (typeof FILTERS)[number][0]

const dayKey = (iso: string) => vnToday(new Date(iso))
const time = (iso: string) => new Date(iso).toLocaleTimeString('vi-VN', { timeZone: VN_TZ, hour: '2-digit', minute: '2-digit' })
function dayLabel(key: string) {
  const today = vnToday()
  if (key === today) return 'Hôm nay'
  if (key === vnToday(new Date(Date.parse(today + 'T00:00:00Z') - 86_400_000 + 12 * 3_600_000))) return 'Hôm qua'
  return key.split('-').reverse().join('/')
}
const amount = (n: number) => (n > 0 ? `+${n} lượt` : `−${-n} lượt`)

// FR-AI-04: lịch sử cộng/trừ lượt của chính mình, nhóm theo ngày.
export function HistoryPage() {
  const q = useQuotaHistory()
  const [filter, setFilter] = useState<Filter>('ALL')
  if (q.isPending) return <LoadingState />
  if (q.isError) return <LoadError error={q.error} onRetry={() => void q.refetch()} />
  const all = q.data.pages.flatMap((p) => p.data)
  // shortcut: lọc ở client trên các trang đã tải; thêm tham số source cho API khi lịch sử dài.
  const rows = all.filter((e) => filter === 'ALL' || e.source === filter)
  const groups = new Map<string, HistoryEntry[]>()
  for (const e of rows) groups.set(dayKey(e.at), [...(groups.get(dayKey(e.at)) ?? []), e])
  return (
    <div className="flex flex-col gap-4 lg:gap-6">
      <h1 className="text-2xl font-black text-ink lg:text-4xl">Lịch sử dùng lượt</h1>
      <p className="-mt-2 font-semibold text-ink-secondary">Mỗi lần Cam chấm bài và mỗi lần hoàn lượt đều được ghi lại.</p>
      {all.length === 0 ? (
        <StateCard title="Chưa dùng lượt nào" hint="Khi Cam chấm bài Viết hoặc Nói của bạn, lượt đã dùng sẽ hiện ở đây."
          actions={<Link to="/bai-tap" className={stateBtnPrimary}>Làm bài tập</Link>} />
      ) : (
        <>
          <div role="group" aria-label="Lọc theo nguồn lượt" className="flex flex-wrap gap-2">
            {FILTERS.map(([k, label]) => (
              <button key={k} type="button" aria-pressed={filter === k} onClick={() => setFilter(k)}
                className={`min-h-11 rounded-full px-4 text-sm font-extrabold ${filter === k ? 'bg-brand-strong text-white' : 'border-[1.5px] border-line-input bg-surface text-ink'}`}>
                {label}
              </button>
            ))}
          </div>
          {rows.length === 0 && <p className="font-semibold text-ink-secondary">Chưa có dòng nào ở mục này.</p>}
          {[...groups].map(([key, list]) => (
            <section key={key} aria-label={dayLabel(key)} className="flex flex-col gap-2">
              <h2 className="text-sm font-extrabold text-ink-secondary">{dayLabel(key)}</h2>
              <ul className="flex flex-col divide-y divide-line rounded-lg border-[1.5px] border-line bg-surface">
                {list.map((e) => (
                  <li key={e.id} className="flex items-center gap-3 p-3">
                    <div className="min-w-0 flex-1">
                      <p className="font-extrabold text-ink">{e.label}</p>
                      <p className="text-sm font-semibold text-ink-secondary">
                        {time(e.at)} · {SOURCE[e.source]}{e.courseTitle ? ` · ${e.courseTitle}` : ''}
                      </p>
                    </div>
                    <span className={`rounded-full px-3 py-1 text-sm font-black ${e.delta > 0 ? 'bg-success-bg text-success-fg' : 'text-ink'}`}>{amount(e.delta)}</span>
                  </li>
                ))}
              </ul>
            </section>
          ))}
          {q.hasNextPage && (
            <button type="button" disabled={q.isFetchingNextPage} onClick={() => void q.fetchNextPage()} className={pillNeutral}>
              {q.isFetchingNextPage ? 'Đang tải...' : 'Xem thêm'}
            </button>
          )}
          <p className="text-sm font-semibold text-ink-secondary">Lượt định kỳ của khóa được dùng trước, hết mới trừ lượt mua thêm.</p>
        </>
      )}
      <Link to="/vi-luot" className="inline-flex min-h-12 items-center font-black text-brand-strong">Về ví lượt chấm</Link>
    </div>
  )
}
