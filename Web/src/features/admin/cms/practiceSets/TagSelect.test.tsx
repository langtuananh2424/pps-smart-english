import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { useState } from 'react'
import { TagSelect, type TagOption } from './TagSelect'

const OPTS: TagOption[] = [
  { value: 1, label: 'Chào hỏi', group: 'A › Sơ cấp' },
  { value: 2, label: 'Du lịch', group: 'A › Sơ cấp' },
  { value: 3, label: 'Công việc', group: 'B › Cao cấp' },
]
function Host({ init = [] }: { init?: number[] }) {
  const [v, setV] = useState(init)
  return <TagSelect options={OPTS} value={v} onChange={setV} ariaLabel="Chủ đề" placeholder="Chọn…" />
}
const box = () => screen.getByRole('combobox', { name: 'Chủ đề' })
const names = () => screen.queryAllByRole('option').map((o) => o.textContent)

describe('TagSelect', () => {
  test('mở dropdown có tiêu đề nhóm, lọc không phân biệt dấu', async () => {
    render(<Host />)
    await userEvent.click(box())
    expect(names()).toEqual(['Chào hỏi', 'Du lịch', 'Công việc'])
    expect(screen.getByText('B › Cao cấp')).toBeInTheDocument()
    await userEvent.type(box(), 'du li')
    expect(names()).toEqual(['Du lịch'])
    await userEvent.clear(box())
    await userEvent.type(box(), 'zzz')
    expect(screen.getByText('Không có lựa chọn phù hợp.')).toBeInTheDocument()
  })

  test('↑↓ di chuyển, Enter chọn, Esc đóng', async () => {
    render(<Host />)
    await userEvent.click(box())
    await userEvent.keyboard('{ArrowDown}{Enter}')
    expect(screen.getByRole('button', { name: 'Bỏ Du lịch' })).toBeInTheDocument()
    expect(names()).toEqual(['Chào hỏi', 'Công việc'])
    await userEvent.keyboard('{Escape}')
    expect(screen.queryByRole('listbox')).toBeNull()
    expect(box()).toHaveAttribute('aria-expanded', 'false')
  })

  test('Backspace khi ô trống bỏ tag cuối; nút × bỏ tag', async () => {
    render(<Host init={[1, 2, 3]} />)
    await userEvent.click(box())
    await userEvent.keyboard('{Backspace}')
    expect(screen.queryByRole('button', { name: 'Bỏ Công việc' })).toBeNull()
    await userEvent.click(screen.getByRole('button', { name: 'Bỏ Chào hỏi' }))
    expect(screen.queryByRole('button', { name: 'Bỏ Chào hỏi' })).toBeNull()
    expect(screen.getByRole('button', { name: 'Bỏ Du lịch' })).toBeInTheDocument()
  })

  test('click ra ngoài đóng dropdown', async () => {
    render(<><Host /><button>ngoài</button></>)
    await userEvent.click(box())
    expect(screen.getByRole('listbox')).toBeInTheDocument()
    await userEvent.click(screen.getByRole('button', { name: 'ngoài' }))
    expect(screen.queryByRole('listbox')).toBeNull()
  })
})
