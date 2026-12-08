import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { createMemoryRouter, RouterProvider } from 'react-router'
import { DataTable, RowMenu, SubNav } from '.'

// #122 (D-194), NFR-USAB-02: hành vi bàn phím và ngữ nghĩa của bộ kit khu vận hành.
const inRouter = (ui: React.ReactNode, path = '/') => {
  const router = createMemoryRouter([{ path: '*', element: ui }], { initialEntries: [path] })
  render(<RouterProvider router={router} />)
  return router
}

describe('RowMenu', () => {
  const setup = (onA = vi.fn()) => {
    inRouter(
      <>
        <button>trước</button>
        <RowMenu label="Thao tác dòng 1" items={[{ label: 'A', onSelect: onA }, { label: 'B', to: '/b' }, { label: 'C', onSelect: () => {} }]} />
        <button>sau</button>
      </>,
    )
    return screen.getByRole('button', { name: 'Thao tác dòng 1' })
  }

  test('menu có role menu, tên trùng nút; Home/End nhảy đầu/cuối; mũi tên xuống ở cuối vòng về đầu', async () => {
    const user = userEvent.setup()
    const trigger = setup()
    await user.click(trigger)
    const menu = screen.getByRole('menu', { name: 'Thao tác dòng 1' })
    const items = within(menu).getAllByRole('menuitem')
    await user.keyboard('{End}')
    expect(items[2]).toHaveFocus()
    await user.keyboard('{ArrowDown}')
    expect(items[0]).toHaveFocus()
    await user.keyboard('{End}{Home}')
    expect(items[0]).toHaveFocus()
  })

  test('ArrowDown trên nút đang đóng thì mở menu và focus mục đầu', async () => {
    const user = userEvent.setup()
    const trigger = setup()
    trigger.focus()
    await user.keyboard('{ArrowDown}')
    expect(trigger).toHaveAttribute('aria-expanded', 'true')
    expect(screen.getAllByRole('menuitem')[0]).toHaveFocus()
  })

  test('Tab đóng menu', async () => {
    const user = userEvent.setup()
    setup()
    await user.click(screen.getByRole('button', { name: 'Thao tác dòng 1' }))
    await user.tab()
    expect(screen.queryByRole('menu')).not.toBeInTheDocument()
  })

  // Lỗi a11y: menu nằm trong portal cuối body nên Tab đẩy focus ra khỏi trang thay vì sang phần tử sau nút ⋯.
  test('Tab đóng menu và focus sang phần tử ngay sau nút ⋯', async () => {
    const user = userEvent.setup()
    setup()
    await user.click(screen.getByRole('button', { name: 'Thao tác dòng 1' }))
    await user.tab()
    expect(screen.getByRole('button', { name: 'sau' })).toHaveFocus()
  })

  // Lỗi a11y: chọn mục hành động (không điều hướng, không mở hộp thoại) làm mất focus về body.
  test('chọn mục hành động bằng Enter thì focus về lại nút ⋯', async () => {
    const user = userEvent.setup()
    const onA = vi.fn()
    const trigger = setup(onA)
    trigger.focus()
    await user.keyboard('{ArrowDown}{Enter}')
    expect(onA).toHaveBeenCalledTimes(1)
    expect(trigger).toHaveFocus()
  })

  test('mục có `to` là link thật: chọn thì điều hướng qua router (vẫn đi qua guard của route)', async () => {
    const user = userEvent.setup()
    const router = inRouter(<RowMenu label="Thao tác" items={[{ label: 'Xem', to: '/quan-tri/x' }]} />)
    await user.click(screen.getByRole('button', { name: 'Thao tác' }))
    await user.click(screen.getByRole('menuitem', { name: 'Xem' }))
    expect(router.state.location.pathname).toBe('/quan-tri/x')
  })
})

describe('DataTable', () => {
  type Row = { id: number; name: string; note: string }
  const rows: Row[] = [
    { id: 1, name: 'Lớp A1', note: 'x' },
    { id: 2, name: 'Lớp B2', note: 'y' },
  ]
  const columns = [
    { key: 'name', header: 'Lớp', render: (r: Row) => r.name },
    { key: 'note', header: 'Ghi chú', render: (r: Row) => r.note },
  ]

  test('rowHref: mỗi dòng đúng một link, tên link là nội dung ô đầu; dòng giữ role row/cell và data-label cho chế độ thẻ', () => {
    inRouter(<DataTable caption="Lớp học" rows={rows} rowKey={(r) => r.id} columns={columns} rowHref={(r) => `/lop/${r.id}`} />)
    const table = screen.getByRole('table', { name: 'Lớp học' })
    const body = within(table).getAllByRole('row').slice(1)
    expect(body).toHaveLength(2)
    body.forEach((tr, i) => {
      const links = within(tr).getAllByRole('link')
      expect(links).toHaveLength(1)
      expect(links[0]).toHaveAccessibleName(rows[i].name)
      expect(links[0]).toHaveAttribute('href', `/lop/${rows[i].id}`)
      expect(within(tr).getAllByRole('cell').map((c) => c.getAttribute('data-label'))).toEqual(['Lớp', 'Ghi chú'])
    })
    expect(within(table).getAllByRole('columnheader').map((h) => h.textContent)).toEqual(['Lớp', 'Ghi chú'])
  })

  test('rowMenuLabel đặt tên riêng cho nút ⋯ từng dòng; không có selectedKey thì không gắn aria-selected', () => {
    inRouter(
      <DataTable caption="Lớp học" rows={rows} rowKey={(r) => r.id} columns={columns} rowMenuLabel={(r) => `Thao tác ${r.name}`} rowMenu={() => [{ label: 'Xem', to: '/x' }]} />,
    )
    expect(screen.getByRole('button', { name: 'Thao tác Lớp A1' })).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Thao tác Lớp B2' })).toBeInTheDocument()
    screen.getAllByRole('row').forEach((r) => expect(r).not.toHaveAttribute('aria-selected'))
  })
})

describe('SubNav', () => {
  test('match riêng cho mục gốc: trang con không làm sáng mục gốc', () => {
    inRouter(
      <SubNav
        label="CMS"
        items={[
          { to: '/quan-tri/cms', label: 'Tổng quan', match: (p) => p === '/quan-tri/cms' },
          { to: '/quan-tri/cms/khoa-hoc', label: 'Khóa học' },
        ]}
      />,
      '/quan-tri/cms/khoa-hoc/7',
    )
    expect(screen.getByRole('link', { name: 'Tổng quan' })).not.toHaveAttribute('aria-current')
    expect(screen.getByRole('link', { name: 'Khóa học' })).toHaveAttribute('aria-current', 'page')
  })

  test('đường dẫn trùng tiền tố chữ không bị coi là cùng mục (/giao-vu/lop vs /giao-vu/lop-x)', () => {
    inRouter(<SubNav label="Giáo vụ" items={[{ to: '/giao-vu/lop', label: 'Lớp học' }]} />, '/giao-vu/lop-x')
    expect(screen.getByRole('link', { name: 'Lớp học' })).not.toHaveAttribute('aria-current')
  })
})
