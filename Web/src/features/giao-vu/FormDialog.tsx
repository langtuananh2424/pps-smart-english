import { useCallback, useState, type ReactNode } from 'react'
import { AdminDialog } from '../admin/AdminDialog'
import { Confirm } from '../teaching/ui'

export interface FormState {
  dirty?: boolean
  busy?: boolean
}
interface Props {
  title: string
  subtitle?: ReactNode
  wide?: boolean
  onClose: () => void
  children: (ctl: { onState: (s: FormState) => void; cancel: () => void }) => ReactNode
}

// Hộp thoại chứa form: đóng khi form còn chỉnh sửa chưa lưu thì hỏi lại ngay trong hộp thoại (không dùng window.confirm).
export function FormDialog({ title, subtitle, wide = true, onClose, children }: Props) {
  const [state, setState] = useState<FormState>({})
  const [asking, setAsking] = useState(false)
  const onState = useCallback((s: FormState) => setState((p) => (p.dirty === s.dirty && p.busy === s.busy ? p : s)), [])
  const cancel = () => (state.dirty ? setAsking(true) : onClose())
  return (
    <AdminDialog title={title} subtitle={subtitle} wide={wide} busy={state.busy} onClose={cancel}>
      {children({ onState, cancel })}
      {asking && <Confirm title="Bỏ thông tin vừa nhập?" body="Những gì chưa lưu sẽ mất." busy={false} yes="Bỏ thay đổi" onNo={() => setAsking(false)} onYes={onClose} />}
    </AdminDialog>
  )
}
