import { QueryClientProvider } from '@tanstack/react-query'
import { fireEvent, render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { setAccessToken } from '../../../../../lib/api'
import { makeQueryClient } from '../../../../../lib/queryClient'
import { apiError, json, mockApi } from '../../../../../testUtils'
import { GroupForm } from '../GroupForm'
import type { GroupView } from '../types'
import { uploadImage } from '../upload'
import { formatLabels, layoutSlots, parseLabels, toLayoutBody } from './layoutModel'

vi.mock('../RichText', () => ({
  RichText: ({ label, value, onChange }: { label: string; value: string; onChange: (v: string) => void }) => (
    <textarea aria-label={label} defaultValue={value} onChange={(e) => onChange(e.target.value)} />
  ),
}))
vi.mock('../upload', () => ({ uploadAudio: vi.fn(), uploadVideo: vi.fn(), uploadImage: vi.fn() }))
vi.spyOn(window, 'confirm').mockReturnValue(true)

const view = (over: Partial<GroupView> = {}): GroupView => ({
  id: 3, bankId: 5, sortOrder: 0, title: null, instruction: null, passageHtml: null, audioAssetId: null, audioDurationMs: null,
  transcriptHtml: null, videoAssetId: null, videoYoutubeId: null, ...over,
})

function setup(group: GroupView | null, fail?: Record<string, string>) {
  const sent: { body?: Record<string, unknown> } = {}
  mockApi({
    '/api/admin/cms/banks/5/groups': (_u, init) => {
      sent.body = JSON.parse(String(init?.body))
      return fail ? apiError(400, 'Dữ liệu không hợp lệ', fail) : json(201, view())
    },
    '/api/admin/cms/groups/3': (_u, init) => { sent.body = JSON.parse(String(init?.body)); return json(200, view()) },
  })
  render(
    <QueryClientProvider client={makeQueryClient()}>
      <GroupForm bankId={5} group={group} nextSortOrder={0} onSaved={() => {}} onDeleted={() => {}} />
    </QueryClientProvider>,
  )
  return sent
}
// Tích mục bố cục rồi mới có ô chọn kiểu.
const pickKind = async (kind: string) => {
  const tick = screen.getByRole('checkbox', { name: 'Hộp từ, bảng, sơ đồ' })
  if (!(tick as HTMLInputElement).checked) await userEvent.click(tick)
  await userEvent.selectOptions(screen.getByLabelText('Kiểu'), kind)
}
const save = () => userEvent.click(screen.getByRole('button', { name: 'Lưu bài' }))

beforeEach(() => setAccessToken(null))

describe('trình soạn layout của nhóm', () => {
  test('TABLE: thêm cột, thêm hàng, xóa hàng tạo đúng header/rows', async () => {
    const sent = setup(null)
    await pickKind('TABLE')
    await userEvent.click(screen.getByRole('button', { name: 'Thêm cột' }))
    await userEvent.type(screen.getByLabelText('Tiêu đề cột 1'), 'Day')
    await userEvent.type(screen.getByLabelText('Tiêu đề cột 2'), 'Event')
    await userEvent.type(screen.getByLabelText('Tiêu đề cột 3'), 'Cost')
    await userEvent.type(screen.getByLabelText('Ô hàng 1 cột 2'), 'Tour')
    await userEvent.click(screen.getByRole('button', { name: 'Thêm hàng' }))
    await userEvent.click(screen.getByRole('button', { name: 'Thêm hàng' }))
    await userEvent.click(screen.getByRole('button', { name: 'Xóa hàng 3' }))
    fireEvent.change(screen.getByLabelText('Ô hàng 2 cột 3'), { target: { value: '{c1}' } })
    await save()
    await waitFor(() => expect(sent.body?.layout).toEqual({ kind: 'TABLE', header: ['Day', 'Event', 'Cost'], rows: [['', 'Tour', ''], ['', '', '{c1}']] }))
  })

  test('TABLE: ô nhiều dòng giữ nguyên ký tự xuống dòng', async () => {
    const sent = setup(null)
    await pickKind('TABLE')
    await userEvent.type(screen.getByLabelText('Tiêu đề cột 1'), 'Day')
    await userEvent.type(screen.getByLabelText('Tiêu đề cột 2'), 'Note')
    await userEvent.type(screen.getByLabelText('Ô hàng 1 cột 2'), '- a{enter}- b')
    expect(screen.getByText('Đầu dòng gõ - để tạo gạch đầu dòng')).toBeInTheDocument()
    await save()
    await waitFor(() => expect((sent.body?.layout as { rows: string[][] }).rows).toEqual([['', '- a\n- b']]))
  })

  test('CARD: mặc định kiểu Thường, đổi kiểu và nhập nội dung', async () => {
    const sent = setup(null)
    await pickKind('CARD')
    expect(screen.getByLabelText('Kiểu khung')).toHaveValue('PLAIN')
    await userEvent.selectOptions(screen.getByLabelText('Kiểu khung'), 'SIGN')
    await userEvent.type(screen.getByLabelText('Nội dung đoạn'), 'Quiet')
    await save()
    await waitFor(() => expect(sent.body?.layout).toEqual({ kind: 'CARD', style: 'SIGN', html: 'Quiet' }))
  })

  test('DIAGRAM: tải ảnh, bấm lên ảnh đặt điểm theo %, bỏ image khi gửi', async () => {
    vi.mocked(uploadImage).mockResolvedValue({ id: 9, url: 'http://x/i.png', width: 400, height: 200 })
    const sent = setup(null)
    await pickKind('DIAGRAM')
    await userEvent.upload(screen.getByLabelText('Tệp ảnh bố cục'), new File(['x'], 'i.png', { type: 'image/png' }))
    const canvas = await screen.findByTestId('points-canvas')
    canvas.getBoundingClientRect = () => ({ left: 100, top: 50, width: 200, height: 100, right: 300, bottom: 150, x: 100, y: 50, toJSON: () => ({}) })
    await userEvent.click(screen.getByRole('button', { name: 'Thêm điểm' }))
    fireEvent.click(canvas, { clientX: 150, clientY: 100 })
    await save()
    await waitFor(() => expect(sent.body?.layout).toEqual({ kind: 'DIAGRAM', assetId: 9, points: [{ slot: 'p1', x: 25, y: 50 }] }))
  })

  test('MAP ảnh in sẵn chữ (D-218): chỉ khai A–I, gửi điểm không có tọa độ', async () => {
    const sent = setup(null)
    await pickKind('MAP')
    expect(screen.queryByRole('button', { name: 'Thêm điểm' })).toBeNull()
    fireEvent.change(screen.getByLabelText(/Các chữ trên ảnh/), { target: { value: 'A-I' } })
    await save()
    await waitFor(() => expect((sent.body?.layout as { points: unknown }).points).toEqual([...'ABCDEFGHI'].map((id) => ({ id }))))
  })

  test('MAP cũ có tọa độ: giữ cách đặt điểm; đổi sang in sẵn rồi đổi lại không mất vị trí', async () => {
    const points = [{ id: 'A', x: 1, y: 2 }, { id: 'B', x: 3, y: 4 }]
    const sent = setup(view({ layout: { kind: 'MAP', assetId: 9, points } }))
    await userEvent.click(screen.getByRole('radio', { name: /đã in sẵn/ }))
    expect(screen.getByLabelText(/Các chữ trên ảnh/)).toHaveValue('A, B')
    await userEvent.click(screen.getByRole('radio', { name: /tự đặt chữ/ }))
    await userEvent.click(screen.getByRole('button', { name: 'Thêm điểm' }))
    expect(screen.getByLabelText('Nhãn điểm 3')).toHaveValue('C')
    await save()
    await waitFor(() => expect((sent.body?.layout as { points: unknown }).points).toEqual([...points, { id: 'C', x: 50, y: 50 }]))
  })

  test('parseLabels, formatLabels', () => {
    expect(parseLabels('a – d')).toEqual(['A', 'B', 'C', 'D'])
    expect(parseLabels('1-3')).toEqual(['1', '2', '3'])
    expect(parseLabels('A, B B; D')).toEqual(['A', 'B', 'D'])
    expect(formatLabels(['A', 'B', 'C'])).toBe('A–C')
    expect(formatLabels(['A', 'C', 'D'])).toBe('A, C, D')
  })

  test('FORM: dòng chỗ trống và dòng điền sẵn', async () => {
    const sent = setup(null)
    await pickKind('FORM')
    await userEvent.type(screen.getByLabelText('Nhãn dòng 1'), 'Name')
    await userEvent.selectOptions(screen.getByLabelText('Kiểu dòng 1'), 'slot')
    await userEvent.type(screen.getByLabelText('Tên chỗ trống dòng 1'), 'q1')
    await userEvent.click(screen.getByRole('button', { name: 'Thêm dòng' }))
    await userEvent.type(screen.getByLabelText('Nhãn dòng 2'), 'Phone')
    await userEvent.selectOptions(screen.getByLabelText('Kiểu dòng 2'), 'value')
    await userEvent.type(screen.getByLabelText('Giá trị dòng 2'), '0123')
    await save()
    await waitFor(() => expect(sent.body?.layout).toEqual({ kind: 'FORM', rows: [{ label: 'Name', slot: 'q1' }, { label: 'Phone', value: '0123' }] }))
  })

  test('OPTIONS: sửa nhóm có layout giữ nguyên rồi gửi lại; gỡ bố cục gửi null', async () => {
    const layout = { kind: 'OPTIONS', title: 'Headings', options: [{ id: 'i', text: 'One' }, { id: 'ii', text: 'Two' }], reuse: true }
    const sent = setup(view({ layout }))
    await save()
    await waitFor(() => expect(sent.body?.layout).toEqual(layout))
    await pickKind('')
    await save()
    await waitFor(() => expect(sent.body?.layout).toBeNull())
  })

  test('hiện lỗi 400 đúng trường layout', async () => {
    setup(null, { 'layout.rows[0]': 'Dòng có chỗ trống thì không có value', 'layout.title': 'Tiêu đề quá dài' })
    await pickKind('FORM')
    await save()
    expect(await screen.findByText('Dòng có chỗ trống thì không có value')).toBeInTheDocument()
    expect(screen.getByText('Tiêu đề quá dài')).toBeInTheDocument()
  })
})

describe('layoutModel', () => {
  test('layoutSlots đọc {slot} theo từng kiểu như backend', () => {
    expect(layoutSlots({ kind: 'NOTE', lines: [{ html: '<p>a {n1} b</p>' }, { html: '{n2} {n1}' }] })).toEqual(['n1', 'n2'])
    expect(layoutSlots({ kind: 'FORM', rows: [{ label: 'a', slot: 'f1' }, { label: 'b', value: 'v {f2} {f3}' }] })).toEqual(['f1', 'f2', 'f3'])
    expect(layoutSlots({ kind: 'FLOW', steps: ['x {s1}', 'y'] })).toEqual(['s1'])
    expect(layoutSlots({ kind: 'OPTIONS', options: [] })).toEqual([])
  })

  test('toLayoutBody bỏ image, title rỗng và src ảnh ký sẵn', () => {
    expect(toLayoutBody({ kind: 'TEXT', title: ' ', html: '<img src="http://s/x?sig=1" data-asset-id="4">' })).toEqual({ kind: 'TEXT', html: '<img data-asset-id="4">' })
    expect(toLayoutBody({ kind: 'MAP', assetId: 1, image: { url: 'u' }, points: [] })).toEqual({ kind: 'MAP', assetId: 1, points: [] })
  })
})
