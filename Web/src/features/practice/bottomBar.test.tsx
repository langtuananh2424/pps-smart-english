import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { BottomBar } from './BottomBar'

// D-190: thanh dưới có một nút chính theo trạng thái, không còn "Câu trước".
const base = { count: 3, answered: [false, false, false], onGo: vi.fn(), onSubmit: vi.fn() }

describe('BottomBar', () => {
  test('câu thường: Câu tiếp, câu cuối: Nộp bài', async () => {
    const onGo = vi.fn()
    const { rerender } = render(<BottomBar {...base} onGo={onGo} index={0} />)
    expect(screen.queryByRole('button', { name: 'Câu trước' })).not.toBeInTheDocument()
    await userEvent.click(screen.getByRole('button', { name: 'Câu tiếp' }))
    expect(onGo).toHaveBeenCalledWith(1)
    rerender(<BottomBar {...base} index={2} submitDisabled />)
    expect(screen.getByRole('button', { name: 'Nộp bài' })).toBeDisabled()
  })

  test('câu cần kiểm tra: nút chính là Kiểm tra, disabled theo điều kiện', async () => {
    const onCheck = vi.fn()
    const { rerender } = render(<BottomBar {...base} index={0} check={{ onCheck, disabled: true }} />)
    expect(screen.getByRole('button', { name: 'Kiểm tra' })).toBeDisabled()
    expect(screen.getByRole('button', { name: 'Câu tiếp' })).toBeEnabled() // chưa trả lời: vẫn bỏ qua được
    rerender(<BottomBar {...base} index={0} check={{ onCheck, disabled: false }} />)
    expect(screen.queryByRole('button', { name: 'Câu tiếp' })).not.toBeInTheDocument()
    await userEvent.click(screen.getByRole('button', { name: 'Kiểm tra' }))
    expect(onCheck).toHaveBeenCalledOnce()
  })

  test('câu Viết/Nói: Gửi chấm là nút chính, Câu tiếp/Nộp bài vẫn bấm được', async () => {
    const run = vi.fn()
    const onSubmit = vi.fn()
    render(<BottomBar {...base} onSubmit={onSubmit} index={2} send={{ enabled: true, run }} />)
    await userEvent.click(screen.getByRole('button', { name: 'Gửi chấm' }))
    expect(run).toHaveBeenCalledOnce()
    await userEvent.click(screen.getByRole('button', { name: 'Nộp bài' }))
    expect(onSubmit).toHaveBeenCalledOnce()
  })
})
