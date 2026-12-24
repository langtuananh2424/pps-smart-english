import { createContext, useContext, useEffect, useState, type ReactNode } from 'react'
import { Icon } from '../../../components/Icon'
import { buttonClass, RowMenu, staffIcon, type RowMenuItem } from '../../../components/staff'
import { WriteError } from '../ui'
import { useMyPermissions } from '../api'
import { cmsWrites, useCmsWrite, type Kind, type Status } from './api'
import { DeleteConfirm } from './DeleteConfirm'
import { StatusPill } from './ui'

export const small = buttonClass('secondary')

// Mở/đóng từng nút do trang giữ, để "Thu gọn" / "Mở rộng" áp cho mọi dòng.
export const TreeOpen = createContext<{ isOpen: (key: string) => boolean; toggle: (key: string) => void }>({ isOpen: () => true, toggle: () => {} })

export type Depth = 'level' | 'topic' | 'lesson'
// Cột Nội dung | Loại | Bài tập | Trạng thái | ⋯ (dưới md chỉ còn Nội dung và ⋯).
export const GRID = 'grid grid-cols-[minmax(0,1fr)_auto] md:grid-cols-[minmax(0,1fr)_96px_72px_96px_32px]'
const ROW: Record<Depth, string> = {
  level: 'min-h-10 bg-muted',
  topic: 'min-h-10 border-t border-line',
  lesson: 'min-h-9',
}
const INDENT: Record<Depth, string> = { level: 'pl-3', topic: 'pl-11', lesson: 'pl-[64px]' }

interface Props {
  kind: Kind
  id: number
  depth: Depth
  lead?: ReactNode
  title: string
  meta?: string
  typeLabel?: string
  exercises?: number
  status: Status
  menu?: RowMenuItem[] // các mục riêng của dòng, đặt trước Xuất bản / Xóa
  editor?: (close: () => void) => ReactNode
  children?: ReactNode
}

// Một nút cây (level/topic/lesson): hàng 40/40/36px, thao tác nằm trong menu ⋯. Xóa hai bước; lỗi ghi hiện ngay dưới hàng.
export function NodeRow({ kind, id, depth, lead, title, meta, typeLabel, exercises, status, menu = [], editor, children }: Props) {
  const permissions = useMyPermissions().data
  const canManage = permissions?.has('cms.manage')
  const canEdit = kind === 'levels' ? canManage : permissions?.has('cms.content')
  const [editing, setEditing] = useState(false)
  const [confirming, setConfirming] = useState(false)
  const tree = useContext(TreeOpen)
  const key = `${kind}-${id}`
  const collapsible = depth !== 'lesson' && children != null
  const open = !collapsible || tree.isOpen(key)
  const publish = useCmsWrite((p: boolean) => cmsWrites.setPublished(kind, id, p))
  const remove = useCmsWrite(() => cmsWrites.remove(kind, id))
  const failed = publish.isError ? publish : remove
  // Trạng thái đổi từ nơi khác (popup sửa bài) thì lỗi xuất bản cũ không còn đúng.
  const { reset: resetPublish } = publish
  useEffect(() => resetPublish(), [status, resetPublish])
  const published = status === 'PUBLISHED'

  const canDelete = canEdit && (canManage || !published)
  const items: RowMenuItem[] = canEdit ? [
    ...(editor ? [{ label: 'Sửa', icon: staffIcon.edit, onSelect: () => setEditing((e) => !e) }] : []),
    ...menu,
    {
      label: published ? 'Hủy xuất bản' : 'Xuất bản',
      icon: published ? staffIcon.unpublish : staffIcon.check,
      disabled: publish.isPending,
      onSelect: () => !publish.isPending && publish.mutate(!published),
    },
    ...(canDelete ? [{ label: 'Xóa', icon: staffIcon.delete, danger: true, onSelect: () => setConfirming(true) }] : []),
  ] : []
  const textCls = depth === 'level' ? 'text-[14px] font-extrabold' : depth === 'topic' ? 'text-[13px] font-bold' : 'text-[13px]'

  return (
    <div className={depth === 'topic' ? 'mt-2 first:mt-0' : undefined}>
      <div className={`${GRID} items-center ${ROW[depth]} ${depth === 'lesson' ? 'relative' : ''}`}>
        {depth === 'lesson' && <span aria-hidden="true" className="absolute inset-y-0 left-[52px] w-0.5 bg-line" />}
        <div className={`flex min-w-0 items-center gap-2 py-1 pr-3 ${INDENT[depth]}`}>
          {collapsible && (
            <button
              type="button"
              aria-expanded={open}
              aria-label={`${open ? 'Thu gọn' : 'Mở rộng'} ${title}`}
              onClick={() => tree.toggle(key)}
              className="relative after:absolute after:-inset-2.5 after:content-[''] -ml-1 inline-flex size-6 shrink-0 items-center justify-center rounded-[6px] text-ink-secondary hover:bg-page focus-visible:outline-2 focus-visible:outline-brand"
            >
              <Icon src={open ? staffIcon.chevronDown : staffIcon.chevronRight} size={16} />
            </button>
          )}
          {lead}
          <span className="flex min-w-0 flex-wrap items-baseline gap-x-2">
            <span className={`break-words text-ink ${textCls}`}>{title}</span>
            {meta && <span className="text-xs text-ink-muted">{meta}</span>}
          </span>
          <span className="ml-auto shrink-0 md:hidden">
            <StatusPill status={status} />
          </span>
        </div>
        <span title={typeLabel} className="hidden truncate whitespace-nowrap px-3 text-[13px] text-ink-secondary md:block">{typeLabel}</span>
        <span className={`hidden px-3 text-right text-[13px] font-bold md:block ${exercises === 0 ? 'text-danger-fg' : 'text-ink'}`}>{exercises}</span>
        <span className="hidden px-3 md:block">
          <StatusPill status={status} />
        </span>
        <div className="pr-1">
          {items.length > 0 && <RowMenu label={`Thao tác ${title}`} items={items} />}
        </div>
      </div>
      {canDelete && confirming && (
        <DeleteConfirm kind={kind} id={id} title={title} published={published} pending={remove.isPending} className={`py-2 pr-3 ${INDENT[depth]}`}
          onConfirm={() => remove.mutate(undefined)} onCancel={() => setConfirming(false)} />
      )}
      {failed.isError && (
        <div className={`py-1 pr-3 ${INDENT[depth]}`}>
          <WriteError error={failed.error} onRetry={() => failed.reset()} />
        </div>
      )}
      {canEdit && editing && <div className={`py-2 pr-3 ${INDENT[depth]}`}>{editor?.(() => setEditing(false))}</div>}
      {open && children}
    </div>
  )
}
