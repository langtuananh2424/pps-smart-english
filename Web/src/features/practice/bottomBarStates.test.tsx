import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { BottomBar } from './BottomBar'

// D-190: một nút chính Kiểm tra → Câu tiếp → Nộp bài; không cho Nộp bài khi submitDisabled/disabled.
const base = { count: 3, answered: [true, true, false], onGo: vi.fn(), onSubmit: vi.fn() }

describe('BottomBar trạng thái nút chính', () => {
  test('câu cuối đã kiểm tra xong (không còn check): Nộp bài là nút chính, bấm gọi onSubmit', async () => {
    const onSubmit = vi.fn()
    render(<BottomBar {...base} onSubmit={onSubmit} index={2} />)
    expect(screen.queryByRole('button', { name: 'Kiểm tra' })).not.toBeInTheDocument()
    await userEvent.click(screen.getByRole('button', { name: 'Nộp bài' }))
    expect(onSubmit).toHaveBeenCalledOnce()
  })

  test('submitDisabled (đang tải bản ghi lên): Nộp bài khóa kể cả khi có Gửi chấm', async () => {
    const onSubmit = vi.fn()
    render(<BottomBar {...base} onSubmit={onSubmit} index={2} submitDisabled send={{ enabled: true, run: vi.fn() }} />)
    const btn = screen.getByRole('button', { name: 'Nộp bài' })
    expect(btn).toBeDisabled()
    await userEvent.click(btn)
    expect(onSubmit).not.toHaveBeenCalled()
  })

  test('disabled (tạm dừng/đang gửi): mọi nút khóa, kể cả ô số câu', () => {
    render(<BottomBar {...base} index={1} disabled check={{ onCheck: vi.fn(), disabled: false }} />)
    for (const b of screen.getAllByRole('button')) expect(b).toBeDisabled()
  })

  test('câu không phải cuối, đã khóa kiểm tra: Câu tiếp đi tới câu kế', async () => {
    const onGo = vi.fn()
    render(<BottomBar {...base} onGo={onGo} index={0} />)
    await userEvent.click(screen.getByRole('button', { name: 'Câu tiếp' }))
    expect(onGo).toHaveBeenCalledWith(1)
  })

  test('câu cuối bỏ trống cần kiểm tra (Kiểm tra bị khóa vì chưa trả lời): vẫn phải có cách nộp bài', () => {
    // Nộp bài khi còn câu trống là hợp lệ (ConfirmDialog liệt kê câu chưa làm); thanh dưới không được chặn đường nộp.
    render(<BottomBar {...base} index={2} check={{ onCheck: vi.fn(), disabled: true }} />)
    expect(screen.getByRole('button', { name: 'Nộp bài' })).toBeEnabled()
  })
})
