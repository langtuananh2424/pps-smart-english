import type { CardStyle, GroupLayout } from '../types'

// Màu cố định theo vật thật (giấy vàng, tin nhắn, biển báo) để chữ vẫn đọc được ở theme tối.
const FRAME: Record<CardStyle, string> = {
  AD: 'relative -rotate-[1.2deg] bg-[#ffe36e] px-5 pb-5 pt-8 text-center font-bold text-[#1b2430] shadow-md',
  MESSAGE: 'rounded-[28px] bg-[#23303d] px-3 pb-4 pt-3 text-white',
  SIGN: 'rounded-[12px] bg-[#1d6f4f] px-7 py-7 text-center font-extrabold text-white [background-image:radial-gradient(circle_at_14px_14px,#fff_4px,#0000_5px),radial-gradient(circle_at_calc(100%-14px)_14px,#fff_4px,#0000_5px),radial-gradient(circle_at_14px_calc(100%-14px),#fff_4px,#0000_5px),radial-gradient(circle_at_calc(100%-14px)_calc(100%-14px),#fff_4px,#0000_5px)]',
  PLAIN: 'rounded-[12px] border-[1.5px] border-line bg-surface px-5 py-4 font-semibold text-ink',
}
const body = 'break-words text-base leading-7 [&_img]:h-auto [&_img]:max-w-full [&_p]:my-1 [&_ul]:list-disc [&_ul]:pl-5'
const bubble = 'mr-6 rounded-[18px] rounded-bl-[4px] bg-white px-4 py-2.5 font-semibold text-[#1b2430]'

// D-261: đoạn ngắn; html đã được máy chủ làm sạch.
export function CardView({ layout }: { layout: Extract<GroupLayout, { kind: 'CARD' }> }) {
  const message = layout.style === 'MESSAGE'
  return (
    <section aria-label={layout.title ?? 'Đoạn ngắn'} data-card-style={layout.style} className={FRAME[layout.style] ?? FRAME.PLAIN}>
      {layout.style === 'AD' && <span aria-hidden className="absolute left-1/2 top-2 size-[18px] -translate-x-1/2 rounded-full bg-[radial-gradient(circle_at_35%_30%,#ff9d8f,#c9281a_60%)]" />}
      {layout.title && <h3 className={message ? 'mb-3 text-center text-base font-black' : 'mb-1.5 text-2xl font-black leading-tight'}>{layout.title}</h3>}
      <div className={message ? `${body} ${bubble}` : body} dangerouslySetInnerHTML={{ __html: layout.html }} />
    </section>
  )
}
