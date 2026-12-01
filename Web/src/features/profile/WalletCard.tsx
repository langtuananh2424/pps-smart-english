import { Link } from 'react-router'
import { Skeleton, BlockError } from '../home/BlockState'
import { useQuota } from '../home/api'
import type { Quota } from '../home/types'

const btn = 'relative z-10 flex min-h-12 flex-1 items-center lg:flex-none justify-center rounded-sm border border-line bg-surface px-4 text-[15px] font-extrabold text-brand-strong'

// D-31: không có ví tổng; hiện lượt mua thêm và lượt định kỳ của khóa đầu danh sách (khóa gần nhất đang học).
function Balance({ q }: { q: Quota }) {
  const [first, ...others] = q.courses
  return (
    <div className="flex flex-col gap-1 text-base font-semibold text-ink-secondary">
      <p>
        Lượt mua thêm: <strong className="text-xl font-black text-brand-strong">{q.pool}</strong>
      </p>
      {first && (
        <p>
          Lượt định kỳ: còn {first.remaining}/{first.quota}
          {others.length > 0 && ` · +${others.length} khóa khác`}
        </p>
      )}
    </div>
  )
}

// FR-AI-04: lối vào ví lượt chấm. Cả thẻ dẫn /vi-luot (stretched link), hai nút nằm trên lớp phủ.
export function WalletCard() {
  const quota = useQuota()
  return (
    <section aria-labelledby="wallet-title" className="relative flex flex-col gap-2.5 rounded-[22px] border border-line bg-surface p-4 lg:rounded-lg lg:p-6">
      <h2 id="wallet-title" className="text-xl font-black leading-[27px] text-ink">
        <Link to="/vi-luot" className="after:absolute after:inset-0 after:rounded-[inherit]">Ví lượt chấm</Link>
      </h2>
      {quota.isPending ? (
        <Skeleton className="h-[27px] w-32" />
      ) : quota.isError ? (
        <BlockError onRetry={() => void quota.refetch()} className="relative z-10" />
      ) : (
        <Balance q={quota.data} />
      )}
      <div className="flex flex-col gap-2 lg:flex-row">
        <Link to="/vi-luot/mua-them" className={btn}>Mua thêm</Link>
        <Link to="/vi-luot/lich-su" className={btn}>Lịch sử</Link>
      </div>
    </section>
  )
}
