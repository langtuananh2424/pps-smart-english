// Lớp mỏng nối các biểu mẫu soạn của CMS với kit khu vận hành (D-194): cùng tên cũ, giao diện mới.
import type { ComponentProps, ReactNode } from 'react'
import { buttonClass, Card, IconButton, staffIcon, labelClass } from '../../../components/staff'

export const btnPrimary = buttonClass('primary')
export const btnOutline = buttonClass('secondary')
export const inputCls =
  'min-h-11 w-full min-w-0 rounded-[8px] border border-line-input bg-surface px-3 text-[13px] text-ink placeholder:text-ink-muted focus-visible:outline-2 focus-visible:outline-offset-1 focus-visible:outline-brand md:min-h-9'
export const labelCls = labelClass

// Khối biểu mẫu: Card có tiêu đề, nút riêng ở đầu khối (action), nội dung xếp dọc.
export const Block = ({ title, action, children, className = '' }: { title?: string; action?: ReactNode; children: ReactNode; className?: string }) => (
  <Card title={title} action={action} className={className}>
    <div className="flex flex-col gap-3">{children}</div>
  </Card>
)

// Nút đổi thứ tự lên/xuống.
export const MoveButton = ({ dir, ...rest }: { dir: 'up' | 'down'; 'aria-label': string } & ComponentProps<'button'>) => (
  <IconButton icon={dir === 'up' ? staffIcon.chevronUp : staffIcon.chevronDown} {...rest} />
)
