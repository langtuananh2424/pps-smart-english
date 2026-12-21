import { useLocation, useNavigate, useSearchParams } from 'react-router'

export type DialogName = 'sua' | 'phan-cong' | 'kem' | 'lich-su'
const NAMES: DialogName[] = ['sua', 'phan-cong', 'kem', 'lich-su']

// Hộp thoại của trang chi tiết lớp nằm trong URL (?mo=...&hv=...): nút Back đóng hộp thoại, liên kết chia sẻ được.
export function useDialogParam() {
  const [sp, setSp] = useSearchParams()
  const nav = useNavigate()
  const fromApp = (useLocation().state as { dlg?: boolean } | null)?.dlg
  const raw = sp.get('mo')
  const name = NAMES.find((n) => n === raw) ?? null
  const hv = Number(sp.get('hv'))
  const userId = Number.isInteger(hv) && hv > 0 ? hv : 0
  const open = (n: DialogName, hv?: number) => {
    const next = new URLSearchParams(sp)
    next.set('mo', n)
    if (hv) next.set('hv', String(hv))
    else next.delete('hv')
    setSp(next, { state: { dlg: true } })
  }
  const close = () => {
    if (fromApp) return nav(-1) // mở từ trang này: lùi lại để không để thừa mục lịch sử
    const next = new URLSearchParams(sp)
    next.delete('mo')
    next.delete('hv')
    setSp(next, { replace: true })
  }
  return { name, userId, open, close }
}
