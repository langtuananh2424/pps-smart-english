import { useQuery } from '@tanstack/react-query'
import { api } from '../../../../lib/api'
import type { Page } from '../../api'
import type { LibraryItem } from '../media/api'

// Lấy URL ký của audio qua thư viện media: tìm theo mã M{id}, chọn đúng mục có id trùng (không lấy mục đầu).
// Chỉ gọi khi cửa sổ xem trước đang mở (component mới được dựng lúc đó).
async function audioUrl(id: number) {
  const page = await api<Page<LibraryItem>>(`/admin/cms/media?q=M${id}&kind=AUDIO`)
  const url = page.data.find((m) => m.id === id)?.url
  if (!url) throw new Error('not-found')
  return url
}

export function GroupAudio({ assetId }: { assetId: number }) {
  const q = useQuery({ queryKey: ['admin', 'cms', 'group-audio', assetId], queryFn: () => audioUrl(assetId), retry: false, staleTime: 60_000 })
  if (q.isPending) return <p role="status" className="text-sm font-semibold text-ink-secondary">Đang tải audio…</p>
  if (q.isError) {
    return (
      <div role="alert" className="flex flex-wrap items-center gap-3 rounded-md border border-line bg-surface p-3 text-sm font-bold text-danger-fg">
        Không tải được audio.
        <button type="button" onClick={() => q.refetch()} className="min-h-11 rounded-[8px] border border-line bg-surface px-3 text-ink md:min-h-9">
          Thử lại
        </button>
      </div>
    )
  }
  return <audio controls preload="none" src={q.data} aria-label="Audio của nhóm" className="w-full" />
}
