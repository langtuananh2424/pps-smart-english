import { fireEvent, render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { createMemoryRouter, RouterProvider } from 'react-router'
import { Breadcrumb } from './PageHeader'
import { useListParams } from './listParams'
import { Pager } from './Pager'
import { setPageSize } from './pageSize'
import { pageWindow } from './pageWindow'

test('pageWindow: trang đầu, cuối, lân cận; thiếu một trang thì hiện luôn, thiếu nhiều thì dấu …', () => {
  expect(pageWindow(1, 1)).toEqual([1])
  expect(pageWindow(1, 12)).toEqual([1, 2, null, 12])
  expect(pageWindow(4, 12)).toEqual([1, 2, 3, 4, 5, null, 12])
  expect(pageWindow(6, 12)).toEqual([1, null, 5, 6, 7, null, 12])
  expect(pageWindow(12, 12)).toEqual([1, null, 11, 12])
})

test('Pager: trang vượt trang cuối thì lùi về, nhưng không lùi khi tổng còn là số cũ', () => {
  const onPage = vi.fn()
  const { rerender } = render(<Pager page={3} total={40} busy onPage={onPage} />)
  expect(onPage).not.toHaveBeenCalled()
  rerender(<Pager page={3} total={40} onPage={onPage} />)
  expect(onPage).toHaveBeenCalledWith(2, true)
})

afterEach(() => {
  setPageSize(20)
  localStorage.clear()
})

function List() {
  const f = useListParams({ q: '', status: 'OPEN' })
  return (
    <>
      <input aria-label="q" value={f.text} onChange={(e) => f.setText(e.target.value)} />
      <button onClick={() => f.set('status', 'CLOSED')}>đóng</button>
      <button onClick={() => f.set('status', 'OPEN')}>mở</button>
      <Pager page={f.page} total={100} onPage={f.setPage} />
    </>
  )
}
const setup = (at: string) => {
  const router = createMemoryRouter([{ path: '/ds', element: <List /> }, { path: '/ct', element: <Breadcrumb items={[{ label: 'Danh sách', to: '/ds' }]} /> }], { initialEntries: [at] })
  render(<RouterProvider router={router} />)
  return router
}

test('trang và bộ lọc nằm trên URL; đổi điều kiện về trang 1; breadcrumb quay lại đúng chỗ', async () => {
  const router = setup('/ds?trang=3')
  expect(screen.getByText('Hiện 41–60 trong 100')).toBeInTheDocument()
  await userEvent.click(screen.getByRole('button', { name: 'đóng' }))
  await waitFor(() => expect(router.state.location.search).toBe('?status=CLOSED'))
  await userEvent.click(screen.getByRole('button', { name: 'Trang 2' }))
  await waitFor(() => expect(router.state.location.search).toBe('?status=CLOSED&trang=2'))
  await router.navigate('/ct')
  expect(await screen.findByRole('link', { name: 'Danh sách' })).toHaveAttribute('href', '/ds?status=CLOSED&trang=2')
})

test('đổi số dòng mỗi trang: vẫn ở trang chứa dòng đang xem và được nhớ lại', async () => {
  const router = setup('/ds?trang=3') // dòng 41–60
  const size = screen.getByLabelText('Số dòng mỗi trang')
  await userEvent.selectOptions(size, '15')
  expect(await screen.findByText('Hiện 31–45 trong 100')).toBeInTheDocument()
  expect(localStorage.getItem('pps.staff.page-size')).toBe('15')
  await userEvent.selectOptions(size, '100')
  expect(await screen.findByText('Tổng 100 dòng')).toBeInTheDocument() // một trang vẫn còn ô chọn để đổi lại
  await waitFor(() => expect(router.state.location.search).toBe(''))
  expect(size).toBeInTheDocument()
})

test('gõ tìm rồi đổi bộ lọc ngay thì không mất bộ lọc; bấm lại menu thì ô tìm trống', async () => {
  const router = setup('/ds')
  fireEvent.change(screen.getByLabelText('q'), { target: { value: ' lan ' } })
  await userEvent.click(screen.getByRole('button', { name: 'đóng' }))
  await waitFor(() => expect(router.state.location.search).toBe('?status=CLOSED&q=lan'))
  expect(screen.getByLabelText('q')).toHaveValue(' lan ')
  await router.navigate('/ds')
  await waitFor(() => expect(screen.getByLabelText('q')).toHaveValue(''))
})
