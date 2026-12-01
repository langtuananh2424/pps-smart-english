import type { ReactNode } from 'react'
import { Link } from 'react-router'
import { pillNeutral, pillPrimary } from '../practice/questions/ui'
import type { SupportInfo } from './api'

export { pillNeutral, pillPrimary }
export const pageTitle = 'text-[28px] font-black leading-9 text-ink lg:text-4xl lg:leading-[49px]'
export const card = 'flex flex-col gap-3 rounded-[22px] border border-line bg-surface p-4 lg:p-6'

export const Header = ({ title, sub }: { title: string; sub: string }) => (
  <header>
    <h1 className={pageTitle}>{title}</h1>
    <p className="font-semibold text-ink-secondary">{sub}</p>
  </header>
)

// Admin nhập link và số; chỉ nhận https và chữ số để không chèn scheme lạ vào href.
const safeUrl = (u: string | null) => (u && /^https:\/\//i.test(u) ? u : null)
const safeTel = (h: string | null) => (h && /^[\d+\s().-]+$/.test(h) ? 'tel:' + h.replace(/[^\d+]/g, '') : null)

export function ContactLinks({ info }: { info: Pick<SupportInfo, 'zaloUrl' | 'hotline'> }) {
  const zalo = safeUrl(info.zaloUrl)
  const tel = safeTel(info.hotline)
  if (!zalo && !tel) return null
  return (
    <div className="flex flex-wrap gap-2">
      {zalo && <a href={zalo} target="_blank" rel="noopener noreferrer" className={`${pillPrimary} !h-11 !text-base`}>Mở Zalo</a>}
      {tel && <a href={tel} className={`${pillNeutral} !h-11 !text-base`}>Gọi hotline</a>}
    </div>
  )
}

// Thẻ giờ làm việc (D-128): trong giờ báo ngắn, ngoài giờ hiện thẻ vàng kèm thời gian phản hồi dự kiến.
export function InfoCard({ info }: { info: SupportInfo }) {
  return (
    <section aria-label="Giờ hỗ trợ" className={`flex flex-col gap-3 rounded-[22px] border p-4 ${info.inHours ? 'border-line-brand bg-subtle' : 'border-reward-star/40 bg-reward-bg'}`}>
      <h2 className="text-lg font-black text-ink">{info.inHours ? 'Nhân viên đang trực' : 'Hỗ trợ ngoài giờ'}</h2>
      <p className="font-semibold text-ink-secondary">
        {info.inHours ? 'Nhân viên sẽ trả lời sớm nhất có thể.' : 'Bạn vẫn có thể để lại yêu cầu để nhân viên tiếp nhận.'}
        {info.etaMessage && <> {info.etaMessage}</>}
      </p>
      <ContactLinks info={info} />
    </section>
  )
}

export const CenterCard = ({ badge, title, children }: { badge: string; title: string; children: ReactNode }) => (
  <section className="mx-auto flex max-w-lg flex-col items-center gap-3 rounded-lg border border-line-brand bg-subtle p-8 text-center">
    <span className="rounded-full bg-reward-bg px-3 py-1 text-sm font-bold text-reward-fg">{badge}</span>
    <h1 className="text-2xl font-black text-ink">{title}</h1>
    {children}
  </section>
)

export const BackLink = ({ to, children }: { to: string; children: ReactNode }) => (
  <Link to={to} className="inline-flex min-h-11 items-center font-extrabold text-brand-strong underline">{children}</Link>
)
