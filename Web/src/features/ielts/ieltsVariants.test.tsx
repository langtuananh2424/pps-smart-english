import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { GroupAudio } from '../practice/listening/GroupAudio'
import { GroupPassage, splitLettered } from '../practice/GroupPassage'
import type { BankGroup } from '../practice/types'

const group = (over: Partial<BankGroup>): BankGroup => ({ id: 1, title: 'T', instruction: null, passageHtml: null, sortOrder: 0, hasAudio: false, audioDurationMs: null, ...over })

describe('GroupPassage variant ielts', () => {
  test('tách chữ cái đoạn khi A, B liên tiếp, giữ nguyên nội dung và thẻ', () => {
    const b = splitLettered('<p><strong>A · </strong>Một <em>hai</em></p><p>B. Ba</p>')
    expect(b).toEqual([{ letter: 'A', html: 'Một <em>hai</em>' }, { letter: 'B', html: 'Ba' }])
  })
  test('không nhận ra thì giữ nguyên HTML', () => {
    expect(splitLettered('<p>A. Một</p><p>Hai</p>')).toBeNull()
    expect(splitLettered('<p>Chỉ một đoạn</p>')).toBeNull()
  })
  test('mặc định giữ giao diện cũ; ielts có nhãn, tiêu đề và cột chữ cái', () => {
    const g = group({ title: 'Cool', passageHtml: '<p>A. Một</p><p>B. Hai</p>' })
    const { rerender } = render(<GroupPassage group={g} />)
    expect(screen.getByText('A. Một')).toBeInTheDocument()
    rerender(<GroupPassage group={g} variant="ielts" label="Reading Passage 1" />)
    expect(screen.getByText('Reading Passage 1')).toBeInTheDocument()
    expect(screen.getByRole('heading', { name: 'Cool' })).toBeInTheDocument()
    expect(screen.getByText('A')).toBeInTheDocument()
    expect(screen.getByText('Một')).toBeInTheDocument()
  })
})

describe('GroupAudio có Part', () => {
  test('thanh ngang: Part, thời gian, tua ở FREE, nút Âm lượng điều khiển được', async () => {
    render(<GroupAudio attemptId={1} group={group({ title: 'Part 1', hasAudio: true, audioDurationMs: 410_000 })} mode="FREE" partNo={1} />)
    expect(screen.getByText(/Part 1 · 00:00 \/ 06:50/)).toBeInTheDocument()
    expect(screen.getByLabelText('Tua audio')).toBeInTheDocument()
    const vol = screen.getByRole('button', { name: 'Âm lượng' })
    expect(vol).toHaveAttribute('aria-expanded', 'false')
    await userEvent.click(vol)
    expect(screen.getByLabelText('Mức âm lượng')).toBeInTheDocument()
    await userEvent.keyboard('{Escape}')
    expect(screen.queryByLabelText('Mức âm lượng')).not.toBeInTheDocument()
  })
  test('EXAM không có thanh tua', () => {
    render(<GroupAudio attemptId={1} group={group({ hasAudio: true })} mode="LOCKED" />)
    expect(screen.queryByLabelText('Tua audio')).not.toBeInTheDocument()
    expect(screen.getByRole('progressbar', { name: 'Tiến độ audio' })).toBeInTheDocument()
  })
})

describe('Bài đọc và chọn đáp án trong khung thi', () => {
  it('tên chỉ là số thứ tự thì không in lại dưới nhãn', () => {
    render(<GroupPassage group={{ title: 'Passage 1', passageHtml: '<h3>The Light</h3><p>a</p><p>b</p>' }} variant="ielts" label="Reading Passage 1" />)
    expect(screen.queryByRole('heading', { name: 'Passage 1' })).not.toBeInTheDocument()
    expect(screen.getByRole('heading', { name: 'The Light' })).toBeInTheDocument()
  })
})
