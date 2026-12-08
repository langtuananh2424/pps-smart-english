import { useState } from 'react'
import { Button } from '../../../components/staff'

// Xóa hai bước như NodeRow: bấm "Xóa" rồi "Xác nhận xóa".
export function DeleteButton({ label, pending, onConfirm }: { label: string; pending?: boolean; onConfirm: () => void }) {
  const [confirming, setConfirming] = useState(false)
  return confirming ? (
    <Button
      variant="danger"
      aria-label={`Xác nhận xóa ${label}`}
      disabled={pending}
      onClick={() => {
        setConfirming(false)
        onConfirm()
      }}
    >
      Xác nhận xóa
    </Button>
  ) : (
    <Button aria-label={`Xóa ${label}`} onClick={() => setConfirming(true)}>
      Xóa
    </Button>
  )
}
