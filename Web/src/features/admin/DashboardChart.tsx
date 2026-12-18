import { useState } from 'react'

export interface DayValue {
  date: string
  value: number
}

const W = 640
const H = 180
const PAD = { top: 24, right: 8, bottom: 28, left: 52 }
const compact = new Intl.NumberFormat('vi-VN', { notation: 'compact', maximumFractionDigits: 1 })

export const fmtDay = (iso: string) => `${iso.slice(8, 10)}/${iso.slice(5, 7)}`

// Lấp ngày trống bằng 0 để trục ngày liên tục (API chỉ trả ngày có số liệu).
export function fillDays(from: string, to: string, rows: DayValue[]): DayValue[] {
  const byDate = new Map(rows.map((r) => [r.date, r.value]))
  const out: DayValue[] = []
  for (let t = Date.parse(`${from}T00:00:00Z`); t <= Date.parse(`${to}T00:00:00Z`); t += 86_400_000) {
    const date = new Date(t).toISOString().slice(0, 10)
    out.push({ date, value: byDate.get(date) ?? 0 })
  }
  return out
}

// Biểu đồ cột một chuỗi theo ngày (QT-RPT-04): một trục, nhãn số bằng chữ, di chuột/chạm để xem từng ngày, kèm bảng thay thế.
export function DailyBarChart({ title, data, format, unit, axisUnit }: { title: string; data: DayValue[]; format: (n: number) => string; unit: string; axisUnit: string }) {
  const [active, setActive] = useState<number | null>(null)
  const max = Math.max(1, ...data.map((d) => d.value))
  const innerW = W - PAD.left - PAD.right
  const innerH = H - PAD.top - PAD.bottom
  const slot = innerW / Math.max(1, data.length)
  const bar = Math.max(1, Math.min(24, slot - 2))
  const y = (v: number) => PAD.top + innerH - (v / max) * innerH
  const ticks = data.length <= 1 ? [0] : [0, Math.floor((data.length - 1) / 2), data.length - 1]
  const total = data.reduce((s, d) => s + d.value, 0)
  const shown = active == null ? null : data[active]

  return (
    <figure className="flex flex-col gap-2">
      <figcaption className="flex flex-wrap items-baseline justify-between gap-2">
        <span className="text-[18px] font-extrabold text-ink">{title}</span>
        <span className="rounded-full bg-subtle px-2.5 py-1 text-[13px] font-bold text-ink-secondary" aria-live="polite">
          {shown ? `${fmtDay(shown.date)}: ${format(shown.value)}` : `Cao nhất: ${format(total === 0 ? 0 : max)}`}
        </span>
      </figcaption>
      {total === 0 ? (
        <p className="flex h-44 items-center justify-center rounded-[8px] border border-dashed border-line px-4 text-center text-[14px] font-semibold text-ink-secondary">Chưa có dữ liệu trong khoảng thời gian này</p>
      ) : (
        <svg viewBox={`0 0 ${W} ${H}`} className="h-44 w-full" role="img" aria-label={`${title}, tổng ${format(total)}. Xem bảng số liệu bên dưới.`} onMouseLeave={() => setActive(null)}>
          <text x={0} y={11} className="fill-ink-secondary text-[13px]">
            {axisUnit}
          </text>
          {[0, 0.5, 1].map((f) => (
            <g key={f}>
              <line x1={PAD.left} x2={W - PAD.right} y1={PAD.top + innerH * (1 - f)} y2={PAD.top + innerH * (1 - f)} className="stroke-line" strokeWidth={1} strokeDasharray={f === 0 ? undefined : '3 4'} />
              {/* nhãn trục dọc rút gọn (1,5 Tr); số đầy đủ ở ô đọc số và bảng bên dưới */}
              <text x={PAD.left - 6} y={PAD.top + innerH * (1 - f) + 4} textAnchor="end" className="fill-ink-secondary text-[13px]">
                {compact.format(max * f)}
              </text>
            </g>
          ))}
          {data.map((d, i) => {
            const x = PAD.left + i * slot + (slot - bar) / 2
            const top = y(d.value)
            const h = PAD.top + innerH - top
            return (
              <g key={d.date} onMouseEnter={() => setActive(i)} onTouchStart={() => setActive(i)}>
                {/* vùng bắt chuột rộng hơn cột để dễ trỏ vào ngày có giá trị nhỏ */}
                <rect x={PAD.left + i * slot} y={PAD.top} width={slot} height={innerH} fill="transparent" />
                {d.value > 0 && <rect x={x} y={top} width={bar} height={Math.max(2, h)} rx={Math.min(4, bar / 2)} className={active === i ? 'fill-brand-strong' : 'fill-brand-strong opacity-80'} />}
              </g>
            )
          })}
          {ticks.map((i) => (
            <text key={i} x={PAD.left + i * slot + slot / 2} y={H - 8} textAnchor={i === 0 ? 'start' : i === data.length - 1 ? 'end' : 'middle'} className="fill-ink-secondary text-[13px]">
              {data[i] ? fmtDay(data[i].date) : ''}
            </text>
          ))}
        </svg>
      )}
      <details className="text-[13px]">
        <summary className="min-h-11 cursor-pointer font-bold text-brand-strong md:min-h-0">Xem dạng bảng</summary>
        <div className="mt-2 max-h-64 overflow-y-auto rounded-[8px] border border-line">
          <table className="w-full text-left">
            <caption className="sr-only">{title}</caption>
            <thead className="sticky top-0 bg-muted">
              <tr>
                <th scope="col" className="px-3 py-1.5 text-xs font-bold text-ink-secondary">
                  Ngày
                </th>
                <th scope="col" className="px-3 py-1.5 text-right text-xs font-bold text-ink-secondary">
                  {unit}
                </th>
              </tr>
            </thead>
            <tbody>
              {data.map((d) => (
                <tr key={d.date} className="border-t border-line">
                  <td className="px-3 py-1">{fmtDay(d.date)}</td>
                  <td className="px-3 py-1 text-right font-bold">{format(d.value)}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      </details>
    </figure>
  )
}
