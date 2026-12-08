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

  test('câu cần kiểm tra: một nút — chưa trả lời là Bỏ qua, trả lời rồi là Kiểm tra (khóa khi đang chấm)', async () => {
    const onCheck = vi.fn()
    const onGo = vi.fn()
    const { rerender } = render(<BottomBar {...base} onGo={onGo} index={0} check={{ onCheck, disabled: true, ready: false }} />)
    expect(screen.queryByRole('button', { name: 'Kiểm tra' })).not.toBeInTheDocument()
    await userEvent.click(screen.getByRole('button', { name: 'Bỏ qua' }))
    expect(onGo).toHaveBeenCalledWith(1)
    rerender(<BottomBar {...base} index={0} check={{ onCheck, disabled: true, ready: true }} />)
    expect(screen.getByRole('button', { name: 'Kiểm tra' })).toBeDisabled()
    expect(screen.queryByRole('button', { name: 'Bỏ qua' })).not.toBeInTheDocument()
    rerender(<BottomBar {...base} index={0} check={{ onCheck, disabled: false, ready: true }} />)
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
