import { useState } from 'react'
import { Icon } from '../../components/Icon'
import { Card, DataTable, Field, FilterBar, PageHeader, staffIcon } from '../../components/staff'
import { formatVnd } from '../checkout/format'
import { useDashboard, type Dashboard } from './commerceApi'
import { DailyBarChart, fillDays } from './DashboardChart'
import { fmtTime, Loading, RetryError } from './ui'

const PRESETS = [7, 30, 90] as const
const MAX_DAYS = 366

// Cùng giới hạn với backend (DashboardService.MAX_DAYS); ngày ISO so theo chuỗi nên không lệch múi giờ.
function validateRange(from: string, to: string): { from?: string; to?: string } {
  if (!from) return { from: 'Vui lòng chọn ngày bắt đầu' }
  if (!to) return { to: 'Vui lòng chọn ngày kết thúc' }
  if (to < from) return { to: 'Ngày kết thúc phải sau hoặc bằng ngày bắt đầu' }
  if ((Date.parse(to) - Date.parse(from)) / 86_400_000 + 1 > MAX_DAYS) return { to: `Chọn tối đa ${MAX_DAYS} ngày` }
  return {}
}
const AI_KIND: Record<string, string> = {
  WRITING_GRADE: 'Chấm bài viết',
  REWRITE_GRADE: 'Chấm bài viết lại',
  SCAFFOLD_DRAFT: 'Gợi ý dàn ý',
  SCAFFOLD_FOLLOWUP: 'Gợi ý bổ sung',
  SPEAKING_GRADE: 'Chấm bài nói',
  REFLEX_SET_GRADE: 'Chấm phản xạ nói',
  REFLEX_CLIP_WRITE_GRADE: 'Chấm Clip phản xạ (viết)',
  REFLEX_CLIP_SPEAK_GRADE: 'Chấm Clip phản xạ (nói)',
}
const TYPE_LABEL = { LEVEL: 'Gói khóa học', AI_ADDON: 'Gói lượt chấm AI' } as const

const isoDay = (d: Date) => `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`
const lastDays = (n: number) => ({ from: isoDay(new Date(Date.now() - (n - 1) * 86_400_000)), to: isoDay(new Date()) })
const num = (n: number) => n.toLocaleString('vi-VN')
const usd = (n: number) => `${Number(n).toLocaleString('vi-VN', { minimumFractionDigits: 2, maximumFractionDigits: 2 })} USD`
const fmtDate = (iso: string) => `${iso.slice(8, 10)}/${iso.slice(5, 7)}/${iso.slice(0, 4)}`

// Thẻ chỉ số không bấm được: chỉ nhấc nhẹ khi rê chuột, không giả làm link.
function Kpi({ label, value, hint, icon }: { label: string; value: string; hint?: string; icon: string }) {
  return (
    <div className="flex min-w-0 flex-col gap-1.5 rounded-[12px] border border-line bg-surface p-4 transition-all hover:-translate-y-0.5 hover:border-brand/40 hover:shadow-md">
      <div className="flex items-center gap-2.5">
        <span className="flex h-8 w-8 shrink-0 items-center justify-center rounded-full bg-brand-soft text-brand-strong">
          <Icon src={icon} size={16} />
        </span>
        <dt className="min-w-0 text-[14px] font-bold text-ink-secondary">{label}</dt>
      </div>
      <dd className="break-words text-[26px] font-extrabold leading-tight tabular-nums text-ink md:text-[28px]">{value}</dd>
      {hint && <dd className="text-[13px] text-ink-secondary">{hint}</dd>}
    </div>
  )
}

// Bộ chọn khoảng thời gian dạng segmented: nền subtle, mục đang chọn nổi trên nền surface.
const SEG = 'min-h-12 rounded-[8px] px-4 text-[15px] font-bold text-ink-secondary transition-colors hover:text-ink aria-pressed:bg-surface aria-pressed:text-brand-strong aria-pressed:shadow-sm md:min-h-10'

// FR-ADM-03: tổng quan người dùng mới, chuyển đổi, doanh thu theo gói, chi phí AI (report.view).
export function DashboardPage() {
  const [preset, setPreset] = useState<number | 'custom'>(30)
  const [range, setRange] = useState(lastDays(30))
  const [draft, setDraft] = useState(range)
  const errors = preset === 'custom' ? validateRange(draft.from, draft.to) : {}
  const q = useDashboard(range.from, range.to)

  const pick = (n: number) => {
    setPreset(n)
    const r = lastDays(n)
    setRange(r)
    setDraft(r)
  }
  const edit = (k: 'from' | 'to', v: string) => {
    const next = { ...draft, [k]: v }
    setDraft(next)
    const e = validateRange(next.from, next.to)
    if (!e.from && !e.to) setRange(next)
  }

  const d = q.data
  return (
    <>
      <PageHeader
        title="Tổng quan"
        subtitle={d ? `Từ ${fmtDate(d.from)} đến ${fmtDate(d.to)}, theo giờ ${d.timezone}. Cập nhật lúc ${fmtTime(d.generatedAt)}, số liệu làm mới mỗi phút.` : 'Người dùng mới, chuyển đổi, doanh thu và chi phí AI.'}
      />
      <FilterBar>
        <div role="group" aria-label="Khoảng thời gian" className="inline-flex flex-wrap gap-1 rounded-[12px] border border-line bg-subtle p-1">
          {PRESETS.map((n) => (
            <button
              key={n}
              type="button"
              aria-pressed={preset === n}
              onClick={() => pick(n)}
              className={SEG}
            >
              {n} ngày qua
            </button>
          ))}
          <button
            type="button"
            aria-pressed={preset === 'custom'}
            onClick={() => setPreset('custom')}
            className={SEG}
          >
            Tùy chọn
          </button>
        </div>
        {preset === 'custom' && (
          <>
            <Field icon={staffIcon.calendar} type="date" aria-label="Từ ngày" value={draft.from} onChange={(e) => edit('from', e.target.value)} aria-invalid={!!errors.from} aria-describedby={errors.from || errors.to ? 'range-err' : undefined} className="w-full sm:w-44" />
            <Field icon={staffIcon.calendar} type="date" aria-label="Đến ngày" value={draft.to} onChange={(e) => edit('to', e.target.value)} aria-invalid={!!errors.to} aria-describedby={errors.from || errors.to ? 'range-err' : undefined} className="w-full sm:w-44" />
          </>
        )}
      </FilterBar>
      {(errors.from || errors.to) && (
        <p id="range-err" role="alert" className="-mt-2 text-xs font-bold text-danger-fg">
          {errors.from ?? errors.to}
        </p>
      )}
      {preset === 'custom' && !errors.from && !errors.to && <p className="-mt-2 text-xs text-ink-muted">Tính cả hai ngày đầu cuối, tối đa {MAX_DAYS} ngày.</p>}

      {q.isPending ? <Loading text="Đang tải số liệu…" /> : q.isError ? <RetryError error={q.error} onRetry={() => q.refetch()} title="Không thể tải số liệu" /> : <Report d={q.data} />}
    </>
  )
}

function Report({ d }: { d: Dashboard }) {
  const c = d.conversion
  const ai = d.aiCost
  const empty = d.users.registered === 0 && d.revenue.totalVnd === 0 && ai.kinds.length === 0
  return (
    <>
      {empty && <p className="rounded-[8px] bg-subtle px-3 py-2 text-[13px] font-semibold text-ink-secondary">Chưa có người dùng mới, đơn đã thanh toán hay lượt chấm AI nào trong khoảng này.</p>}
      <dl className="grid grid-cols-1 gap-4 sm:grid-cols-2 lg:grid-cols-3">
        <Kpi icon={staffIcon.receipt} label="Doanh thu" value={formatVnd(d.revenue.totalVnd)} hint="Đơn đã thanh toán, tính theo ngày thanh toán" />
        <Kpi icon={staffIcon.users} label="Người dùng mới" value={num(d.users.registered)} hint={`${num(d.users.verified)} người đã xác thực email`} />
        <Kpi
          icon={staffIcon.chart}
          label="Học viên mới chuyển sang trả phí"
          value={c.paidRatePercent == null ? '—' : `${Number(c.paidRatePercent).toLocaleString('vi-VN')}%`}
          hint={c.cohortSize === 0 ? 'Chưa có học viên mới trong khoảng này' : `${num(c.paidUsers)}/${num(c.cohortSize)} học viên mới đã thanh toán`}
        />
        <Kpi icon={staffIcon.link} label="Nhận gói qua link kích hoạt" value={num(c.activationLinkUsers)} hint="Học viên mới chưa mua nhưng đã nhận gói miễn phí" />
        <Kpi
          icon={staffIcon.ai}
          label="Chi phí AI"
          value={ai.totalVnd != null ? formatVnd(ai.totalVnd) : usd(ai.totalUsd)}
          hint={ai.usdVndRate != null ? `${usd(ai.totalUsd)}, tỷ giá ${num(Number(ai.usdVndRate))} VND/USD` : 'Chưa khai báo tỷ giá nên hiện theo USD'}
        />
        <Kpi icon={staffIcon.list} label="Token AI đã dùng" value={num(ai.inputTokens + ai.outputTokens)} hint={`${num(ai.inputTokens)} vào, ${num(ai.outputTokens)} ra, ${num(ai.cacheReadTokens)} đọc bộ nhớ đệm`} />
      </dl>

      <div className="grid gap-4 xl:grid-cols-2">
        <Card>
          <DailyBarChart title="Người dùng mới theo ngày" unit="Người dùng mới" axisUnit="Người" format={num} data={fillDays(d.from, d.to, d.users.daily.map((x) => ({ date: x.date, value: x.registered })))} />
        </Card>
        <Card>
          <DailyBarChart title="Doanh thu theo ngày" unit="Doanh thu (VND)" axisUnit="VND" format={formatVnd} data={fillDays(d.from, d.to, d.revenue.daily.map((x) => ({ date: x.date, value: x.revenueVnd })))} />
        </Card>
      </div>

      <Card title="Doanh thu theo gói" flush>
        <DataTable
          bare
          caption="Doanh thu theo gói"
          rows={[...d.revenue.products].sort((a, b) => b.revenueVnd - a.revenueVnd)}
          rowKey={(p) => p.productId}
          empty={<p className="px-4 py-3 text-[13px] font-semibold text-ink-secondary">Chưa có đơn nào được thanh toán trong khoảng này.</p>}
          columns={[
            { key: 'name', header: 'Gói', render: (p) => <span className="font-bold">{p.name}</span> },
            { key: 'type', header: 'Loại', render: (p) => TYPE_LABEL[p.type] ?? p.type },
            { key: 'units', header: 'Số lượt bán', numeric: true, render: (p) => num(p.unitsSold) },
            { key: 'rev', header: 'Doanh thu (VND)', numeric: true, render: (p) => formatVnd(p.revenueVnd) },
          ]}
        />
      </Card>

      <Card title="Chi phí AI theo tác vụ" flush>
        <DataTable
          bare
          caption="Chi phí AI theo tác vụ"
          rows={[...ai.kinds].sort((a, b) => Number(b.costUsd) - Number(a.costUsd))}
          rowKey={(k) => k.kind}
          empty={<p className="px-4 py-3 text-[13px] font-semibold text-ink-secondary">Chưa có tác vụ AI nào trong khoảng này.</p>}
          columns={[
            { key: 'kind', header: 'Tác vụ', render: (k) => AI_KIND[k.kind] ?? k.kind },
            { key: 'jobs', header: 'Số lần chạy', numeric: true, render: (k) => num(k.jobs) },
            { key: 'usd', header: 'Chi phí (USD)', numeric: true, render: (k) => usd(k.costUsd) },
            { key: 'vnd', header: 'Chi phí (VND)', numeric: true, render: (k) => (k.costVnd == null ? '—' : formatVnd(k.costVnd)) },
          ]}
        />
      </Card>
    </>
  )
}
