import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { createMemoryRouter, RouterProvider } from 'react-router'
import { Card, DataTable, KeyValue, Label, RowMenu, SubNav, Textarea } from '.'

const inRouter = (ui: React.ReactNode, path = '/') =>
  render(<RouterProvider router={createMemoryRouter([{ path: '*', element: ui }], { initialEntries: [path] })} />)

describe('RowMenu', () => {
  const setup = () => {
    const onEdit = vi.fn()
    const onDelete = vi.fn()
    inRouter(
      <>
        <button>ngoài</button>
        <RowMenu label="Thao tác đơn 1" items={[{ label: 'Sửa', onSelect: onEdit }, { label: 'Xem', to: '/x' }, { label: 'Xóa', danger: true, onSelect: onDelete }]} />
      </>,
    )
    return { onEdit, onDelete, trigger: screen.getByRole('button', { name: 'Thao tác đơn 1' }) }
  }

  test('mở bằng bàn phím, mũi tên di chuyển, Esc đóng và trả focus', async () => {
    const user = userEvent.setup()
    const { trigger } = setup()
    expect(trigger).toHaveAttribute('aria-haspopup', 'menu')
    expect(trigger).toHaveAttribute('aria-expanded', 'false')
    await user.click(trigger)
    expect(trigger).toHaveAttribute('aria-expanded', 'true')
    const items = screen.getAllByRole('menuitem')
    expect(items[0]).toHaveFocus()
    await user.keyboard('{ArrowDown}')
    expect(items[1]).toHaveFocus()
    await user.keyboard('{ArrowUp}{ArrowUp}')
    expect(items[2]).toHaveFocus() // vòng về cuối
    await user.keyboard('{Escape}')
    expect(screen.queryByRole('menu')).not.toBeInTheDocument()
    expect(trigger).toHaveFocus()
  })

  test('bấm ra ngoài thì đóng', async () => {
    const user = userEvent.setup()
    setup()
    await user.click(screen.getByRole('button', { name: 'Thao tác đơn 1' }))
    await user.click(screen.getByRole('button', { name: 'ngoài' }))
    expect(screen.queryByRole('menu')).not.toBeInTheDocument()
  })

  test('mục nguy hiểm tách bằng đường kẻ, màu danger, chọn thì gọi onSelect và đóng menu', async () => {
    const user = userEvent.setup()
    const { onDelete, onEdit } = setup()
    await user.click(screen.getByRole('button', { name: 'Thao tác đơn 1' }))
    expect(screen.getByRole('separator')).toBeInTheDocument()
    expect(screen.getByRole('menuitem', { name: 'Xóa' })).toHaveClass('text-danger-fg')
    expect(screen.getByRole('menuitem', { name: 'Xem' })).toHaveAttribute('href', '/x')
    await user.click(screen.getByRole('menuitem', { name: 'Xóa' }))
    expect(onDelete).toHaveBeenCalledTimes(1)
    expect(onEdit).not.toHaveBeenCalled()
    expect(screen.queryByRole('menu')).not.toBeInTheDocument()
  })
})

describe('DataTable', () => {
  type Row = { id: number; name: string; total: number }
  const rows: Row[] = [{ id: 1, name: 'Đơn A', total: 100 }]
  const columns = [
    { key: 'name', header: 'Tên', render: (r: Row) => r.name },
    { key: 'total', header: 'Tổng', numeric: true, render: (r: Row) => r.total },
  ]

  test('là table thật có caption, tiêu đề cột, ô, link ở ô đầu và cột thao tác', () => {
    inRouter(<DataTable caption="Danh sách đơn" columns={columns} rows={rows} rowKey={(r) => r.id} rowHref={(r) => `/d/${r.id}`} rowMenu={() => [{ label: 'Sửa' }]} />)
    expect(screen.getByRole('table', { name: 'Danh sách đơn' })).toBeInTheDocument()
    expect(screen.getAllByRole('columnheader').map((h) => h.textContent)).toEqual(['Tên', 'Tổng', 'Thao tác'])
    const row = screen.getAllByRole('row')[1]
    expect(within(row).getByRole('link', { name: 'Đơn A' })).toHaveAttribute('href', '/d/1')
    expect(within(row).getByRole('button', { name: 'Thao tác' })).toBeInTheDocument()
  })

  test('không có dòng thì hiện trạng thái rỗng thay bảng', () => {
    inRouter(<DataTable columns={columns} rows={[]} rowKey={(r) => r.id} empty={<p>Chưa có đơn</p>} />)
    expect(screen.getByText('Chưa có đơn')).toBeInTheDocument()
    expect(screen.queryByRole('table')).not.toBeInTheDocument()
  })
})

describe('DataTable mở rộng', () => {
  type Row = { id: number; name: string }
  const rows: Row[] = [{ id: 1, name: 'A' }, { id: 2, name: 'B' }]
  const columns = [{ key: 'name', header: 'Tên', render: (r: Row) => r.name }]

  test('rowMenu trả null thì dòng đó không có nút ⋯', () => {
    inRouter(<DataTable columns={columns} rows={rows} rowKey={(r) => r.id} rowMenu={(r) => (r.id === 1 ? [{ label: 'Sửa' }] : null)} />)
    const [, r1, r2] = screen.getAllByRole('row')
    expect(within(r1).getByRole('button', { name: 'Thao tác' })).toBeInTheDocument()
    expect(within(r2).queryByRole('button')).not.toBeInTheDocument()
  })

  test('selectedKey đánh dấu dòng đang chọn', () => {
    inRouter(<DataTable columns={columns} rows={rows} rowKey={(r) => r.id} selectedKey={2} />)
    const [, r1, r2] = screen.getAllByRole('row')
    expect(r2).toHaveAttribute('aria-selected', 'true')
    expect(r2).toHaveClass('bg-brand-soft')
    expect(r1).toHaveAttribute('aria-selected', 'false')
  })

  test('bare trong Card flush không vẽ viền kép', () => {
    inRouter(
      <Card title="T" flush>
        <DataTable bare caption="B" columns={columns} rows={rows} rowKey={(r) => r.id} />
      </Card>,
    )
    const wrap = screen.getByRole('table').parentElement!.parentElement!
    expect(wrap).not.toHaveClass('border')
    expect(wrap.parentElement).not.toHaveClass('p-4')
  })
})

describe('Field bổ sung', () => {
  test('Textarea và Label; KeyValue cố định số cột', () => {
    const { container } = inRouter(
      <>
        <Label htmlFor="n">Ghi chú</Label>
        <Textarea id="n" />
        <KeyValue columns={1} items={[{ label: 'A', value: '1' }]} />
      </>,
    )
    expect(screen.getByLabelText('Ghi chú')).toHaveClass('min-h-16')
    expect(container.querySelector('dl')).toHaveClass('grid-cols-1')
    expect(container.querySelector('dl')).not.toHaveClass('lg:grid-cols-3')
  })
})

describe('SubNav', () => {
  const items = [
    { to: '/a', label: 'A', match: (p: string) => p === '/a' },
    { to: '/a/b', label: 'B' },
  ]
  test('đánh dấu tab đang mở bằng aria-current', () => {
    inRouter(<SubNav label="Nhóm" items={items} />, '/a/b/1')
    const nav = screen.getByRole('navigation', { name: 'Nhóm' })
    expect(within(nav).getByRole('link', { name: 'B' })).toHaveAttribute('aria-current', 'page')
    expect(within(nav).getByRole('link', { name: 'A' })).not.toHaveAttribute('aria-current')
  })
})
