// Khối nội dung và lưới nhãn-giá trị.
//   <Card title="Thông tin" action={<Button/>}>…</Card>   (bỏ title thì không có hàng đầu)
//   <Card flush>…</Card>                                   (không đệm thân; dùng với <DataTable bare>)
//   <KeyValue items={[{ label: 'Mã', value: 'A1' }]} />   (mặc định 1/2/3 cột theo bề rộng; columns={1|2|3} cố định)
import type { ReactNode } from 'react'

export function Card({ title, action, children, className = '', flush }: { title?: ReactNode; action?: ReactNode; children: ReactNode; className?: string; flush?: boolean }) {
  return (
    <section className={`rounded-[12px] border border-line bg-surface ${className}`}>
      {(title || action) && (
        <header className="flex items-center justify-between gap-3 border-b border-line px-4 py-2.5">
          {title && <h2 className="text-[16px] font-bold text-ink">{title}</h2>}
          {action}
        </header>
      )}
      <div className={flush ? 'overflow-hidden rounded-b-[12px]' : 'p-4'}>{children}</div>
    </section>
  )
}

const COLS = { 1: 'grid-cols-1', 2: 'grid-cols-2', 3: 'grid-cols-3' } as const

export function KeyValue({ items, columns }: { items: { label: string; value: ReactNode }[]; columns?: 1 | 2 | 3 }) {
  return (
    <dl className={`grid gap-x-6 gap-y-3 ${columns ? COLS[columns] : 'grid-cols-1 sm:grid-cols-2 lg:grid-cols-3'}`}>
      {items.map((i) => (
        <div key={i.label}>
          <dt className="text-[13px] font-semibold text-ink-muted">{i.label}</dt>
          <dd className="mt-0.5 text-[14px] font-bold text-ink md:text-[15px]">{i.value}</dd>
        </div>
      ))}
    </dl>
  )
}
