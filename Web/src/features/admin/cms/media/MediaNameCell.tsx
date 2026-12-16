import { useState } from 'react'
import { IconButton, staffIcon } from '../../../../components/staff'
import { ApiError } from '../../../../lib/api'
import { btnOutline, btnPrimary, inputCls } from '../staffForm'
import { renameMedia, useMediaWrite, type LibraryItem } from './api'

const MAX = 200

// FR-ADM-02: ô "Tên và mã" có đổi tên tại chỗ. Enter/Lưu ghi, Esc/Hủy bỏ; lỗi hiện ngay dưới ô.
export function MediaNameCell({ m }: { m: LibraryItem }) {
  const [draft, setDraft] = useState<string | null>(null)
  const [err, setErr] = useState('')
  const save = useMediaWrite((name: string) => renameMedia(m.id, name))

  const close = () => {
    setDraft(null)
    setErr('')
  }
  const commit = () => {
    const name = (draft ?? '').trim()
    if (!name || name.length > MAX) return setErr(`Nhập tên từ 1 đến ${MAX} ký tự.`)
    if (name === m.originalName) return close()
    setErr('')
    save.mutate(name, {
      onSuccess: close,
      onError: (e) => setErr(e instanceof ApiError && e.status !== 403 ? e.message : e instanceof ApiError ? 'Bạn không có quyền đổi tên.' : 'Không đổi được tên, thử lại sau.'),
    })
  }

  if (draft === null) {
    return (
      <span className="flex min-w-0 items-start gap-1">
        <span className="min-w-0 break-words">
          {m.originalName ?? 'Chưa có tên'}
          <span className="block text-xs font-bold text-ink-secondary">{m.code}</span>
        </span>
        <IconButton aria-label={`Đổi tên ${m.code}`} icon={staffIcon.edit} onClick={() => setDraft(m.originalName ?? '')} />
      </span>
    )
  }
  return (
    <span className="flex min-w-0 flex-col gap-1.5">
      <input
        autoFocus
        aria-label={`Tên ${m.code}`}
        value={draft}
        maxLength={MAX}
        disabled={save.isPending}
        onChange={(e) => setDraft(e.target.value)}
        onKeyDown={(e) => {
          if (e.key === 'Enter') commit()
          if (e.key === 'Escape') close()
        }}
        className={inputCls}
      />
      <span className="flex gap-2">
        <button type="button" className={btnPrimary} disabled={save.isPending} onClick={commit}>
          {save.isPending ? 'Đang lưu...' : 'Lưu'}
        </button>
        <button type="button" className={btnOutline} disabled={save.isPending} onClick={close}>
          Hủy
        </button>
      </span>
      {err && (
        <span role="alert" className="text-sm font-bold text-danger-fg">
          {err}
        </span>
      )}
    </span>
  )
}
