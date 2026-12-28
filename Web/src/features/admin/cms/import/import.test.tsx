import { QueryClientProvider } from '@tanstack/react-query'
import { render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { createMemoryRouter, RouterProvider } from 'react-router'
import { setAccessToken } from '../../../../lib/api'
import { makeQueryClient } from '../../../../lib/queryClient'
import { json } from '../../../../testUtils'
import { importRoutes } from './routes'

const BASE = '/api/admin/cms/banks/5'
const q = { type: 'CHOICE_ONE', prompt: 'x' }
const row = (line: number, ok: boolean, extra = {}) => ({
  sheet: 'Trắc nghiệm một đáp án', line, type: 'CHOICE_ONE', prompt: `Câu ${line}`, valid: ok,
  errors: ok ? [] : [{ field: 'Đáp án đúng', message: 'Thiếu đáp án đúng.' }], duplicates: [], question: q, kind: 'QUESTION', key: null, action: 'CREATE', ref: String(line), ...extra,
})
const preview = {
  source: 'PASTE', total: 3, valid: 2, invalid: 1, warnings: [], created: 2, updated: 0, skipped: 0, pkg: null,
  rows: [row(1, true, { duplicates: [{ scope: 'BANK', questionId: 9, bankId: 5, bankTitle: 'B', line: null }] }), row(4, false), row(7, true)],
}

// Giả backend: ghi lại lời gọi ghi (method + body) để test kiểm tra.
function stub(history: unknown[] = []) {
  const writes: { url: string; body: unknown }[] = []
  vi.stubGlobal('fetch', async (url: string, init: RequestInit = {}) => {
    const method = init.method ?? 'GET'
    if (method !== 'GET') writes.push({ url, body: init.body instanceof FormData ? init.body : init.body && JSON.parse(String(init.body)) })
    if (url === BASE && method === 'GET') return json(200, { bank: { id: 5, title: 'Bộ Unit 1' }, questions: [], groups: [], topicLessons: [] })
    if (url === `${BASE}/imports` && method === 'GET') return json(200, history)
    if (url === `${BASE}/imports/preview`) return json(200, preview)
    if (url === `${BASE}/imports`) return json(201, { batchId: 3, imported: 1, created: 1, updated: 0, unchanged: 0, skipped: [{ line: 4, ref: null, errors: [{ field: null, message: 'Lỗi X' }] }] })
    if (url === '/api/admin/cms/imports/2/undo') return json(200, { batchId: 2, deleted: 4, archived: 1, restored: 3, keptUpdated: 2 })
    if (url === '/api/admin/cms/import/guide') return new Response('# Đổi đề Word sang Excel')
    return json(404)
  })
  return writes
}

function mount() {
  const router = createMemoryRouter([{ path: '/quan-tri/cms', children: importRoutes }], { initialEntries: ['/quan-tri/cms/ngan-hang/5/nhap-hang-loat'] })
  render(
    <QueryClientProvider client={makeQueryClient()}>
      <RouterProvider router={router} />
    </QueryClientProvider>,
  )
}

beforeEach(() => setAccessToken(null))
afterEach(() => vi.unstubAllGlobals())

async function previewPasted() {
  await userEvent.click(await screen.findByRole('button', { name: 'Chèn ví dụ' }))
  await userEvent.click(screen.getByRole('button', { name: 'Kiểm tra dữ liệu' }))
  await screen.findByText('2 tạo, 0 cập nhật, 1 lỗi')
}

describe('nhập hàng loạt', () => {
  test('breadcrumb: Bộ câu hỏi, tên bộ, Nhập hàng loạt', async () => {
    stub()
    mount()
    const nav = await screen.findByRole('navigation', { name: /breadcrumb|đường dẫn/i })
    expect(await within(nav).findByRole('link', { name: 'Bộ Unit 1' })).toHaveAttribute('href', '/quan-tri/cms/ngan-hang/5')
    expect(within(nav).getByRole('link', { name: 'Bộ câu hỏi' })).toHaveAttribute('href', '/quan-tri/cms/ngan-hang')
    expect(within(nav).getByText('Nhập hàng loạt')).toBeInTheDocument()
  })

  test('xem hướng dẫn từ backend', async () => {
    stub()
    mount()
    await userEvent.click(await screen.findByRole('button', { name: 'Xem hướng dẫn' }))
    expect(await screen.findByText('# Đổi đề Word sang Excel')).toBeInTheDocument()
  })

  test('preview có lỗi và trùng: lọc dòng lỗi, ALL_OR_NOTHING bị chặn tới khi bỏ dòng lỗi', async () => {
    const writes = stub()
    mount()
    await previewPasted()
    expect(writes[0].body).toBeInstanceOf(FormData)
    expect((writes[0].body as FormData).get('text')).toContain('# Trắc nghiệm một đáp án')
    expect(screen.getByText('Cảnh báo: Trùng câu #9 trong bộ này')).toBeInTheDocument()
    expect(screen.getByText('Đáp án đúng: Thiếu đáp án đúng.')).toBeInTheDocument()

    await userEvent.click(screen.getByLabelText('Chỉ dòng lỗi'))
    expect(screen.queryByText('Câu 1')).not.toBeInTheDocument()
    expect(screen.getByText('Câu 4')).toBeInTheDocument()

    const go = screen.getByRole('button', { name: 'Nhập 2 mục' })
    expect(go).toBeDisabled()
    await userEvent.click(screen.getByRole('button', { name: 'Bỏ dòng 4' }))
    expect(screen.getByText('2 tạo, 0 cập nhật, 0 lỗi')).toBeInTheDocument()
    expect(go).toBeEnabled()
  })

  test('SKIP_INVALID gửi chỉ dòng hợp lệ chưa bỏ rồi hiện kết quả và dòng bị bỏ', async () => {
    const writes = stub()
    mount()
    await previewPasted()
    await userEvent.click(screen.getByRole('button', { name: 'Bỏ dòng 7' }))
    await userEvent.click(screen.getByLabelText('Bỏ qua dòng lỗi'))
    await userEvent.click(screen.getByRole('button', { name: 'Nhập 1 mục' }))

    expect(await screen.findByText('Đã tạo 1 câu, cập nhật 0 câu.')).toBeInTheDocument()
    expect(screen.getByText('Dòng 4: Lỗi X')).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Mở bộ câu hỏi' })).toHaveAttribute('href', '/quan-tri/cms/ngan-hang/5')
    const confirm = writes.find((w) => w.url === `${BASE}/imports`)!
    expect(confirm.body).toEqual({ source: 'PASTE', mode: 'SKIP_INVALID', rows: [{ line: 1, question: q }] })
  })

  test('chọn cả thư mục: tự nhận file Excel, chỉ tải lên media Excel nhắc tới rồi kiểm tra lại kèm mã', async () => {
    const uploads: string[] = []
    const maps: unknown[] = []
    vi.stubGlobal('fetch', async (url: string, init: RequestInit = {}) => {
      if (url === BASE) return json(200, { bank: { id: 5, title: 'Đầu vào', purpose: 'PLACEMENT' }, questions: [], groups: [], topicLessons: [] })
      if (url === `${BASE}/imports`) return json(200, [])
      if (url === '/api/admin/cms/media/audio') {
        uploads.push(JSON.parse(String(init.body)).fileName)
        return json(201, { assetId: 42, url: 'http://storage/up', fields: {}, maxBytes: 1000 })
      }
      if (url === 'http://storage/up') return new Response(null, { status: 204 })
      if (url === '/api/admin/cms/media/42/complete-audio') return json(200, { id: 42 })
      if (url === `${BASE}/imports/preview`) {
        const map = (init.body as FormData).get('media') as Blob | null
        // Response của Node không đọc được Blob của jsdom
        maps.push(map && (await new Promise((done) => { const r = new FileReader(); r.onload = () => done(r.result); r.readAsText(map) })))
        return json(200, { ...preview, source: 'EXCEL', pkg: {}, mediaFiles: map ? [] : ['audio/part1.mp3'] })
      }
      return json(404)
    })
    mount()
    expect(await screen.findByRole('link', { name: 'Đầu vào' })).toHaveAttribute('href', '/quan-tri/cms/de-thi/5')
    await userEvent.click(screen.getByRole('button', { name: 'Excel / Word' }))
    const inDir = (path: string) => Object.defineProperty(new File(['x'], path.split('/').pop()!), 'webkitRelativePath', { value: path })
    await userEvent.upload(screen.getByLabelText('Chọn thư mục'), [inDir('De/de.xlsx'), inDir('De/~$de.xlsx'), inDir('De/audio/part1.mp3'), inDir('De/audio/thua.mp3')])
    expect(screen.getByText('de.xlsx')).toBeInTheDocument()
    expect(screen.getByText('2 file media')).toBeInTheDocument()
    await userEvent.click(screen.getByRole('button', { name: 'Kiểm tra dữ liệu' }))
    await screen.findByText('2 tạo, 0 cập nhật, 1 lỗi')
    expect(uploads).toEqual(['part1.mp3'])
    expect(maps[0]).toBeNull()
    expect(JSON.parse(String(maps[1]))).toEqual({ 'audio/part1.mp3': 42 })
  })

  test('hoàn tác lô trong lịch sử báo số xóa và ẩn', async () => {
    stub([{ id: 2, bankId: 5, userId: 1, source: 'WORD', status: 'DONE', questionCount: 5, updatedCount: 2, createdAt: '2026-11-20T01:00:00Z', undoneAt: null }])
    mount()
    await userEvent.click(await screen.findByRole('button', { name: 'Hoàn tác lần nhập 2' }))
    await waitFor(() => expect(screen.getByText(/xóa 4 câu, ẩn 1 câu.*khôi phục 3 câu/)).toBeInTheDocument())
    expect(screen.getByText(/2 câu đã có học viên làm nên giữ bản đã nhập/)).toBeInTheDocument()
    expect(screen.getByText(/Word · 3 tạo, 2 cập nhật/)).toBeInTheDocument()
  })

  test('tab JSON: chọn file .json, bảng hiện Loại, Khóa, Hành động và banner tạo/cập nhật/lỗi', async () => {
    const writes = stubJson()
    mount()
    await userEvent.click(await screen.findByRole('button', { name: 'JSON' }))
    await userEvent.upload(screen.getByLabelText('Chọn file'), new File(['{}'], 'bo.json', { type: 'application/json' }))
    await userEvent.click(screen.getByRole('button', { name: 'Kiểm tra dữ liệu' }))
    await screen.findByText('1 tạo, 1 cập nhật, 1 lỗi, 1 không đổi')
    expect(((writes[0].body as FormData).get('file') as File).name).toBe('bo.json')
    expect(screen.getByText('Phần')).toBeInTheDocument()
    expect(screen.getByText('P1')).toBeInTheDocument()
    expect(screen.getByText('Cập nhật')).toBeInTheDocument()
    expect(screen.getByText('Bỏ qua')).toBeInTheDocument()
    expect(screen.getByText('key: Đã có học viên làm: sửa trong CMS')).toBeInTheDocument()
  })

  test('tab JSON từ chối file không phải .json', async () => {
    stubJson()
    mount()
    await userEvent.click(await screen.findByRole('button', { name: 'JSON' }))
    await userEvent.upload(screen.getByLabelText('Chọn file'), new File(['x'], 'bo.xlsx'), { applyAccept: false })
    expect(await screen.findByRole('alert')).toHaveTextContent('Chỉ nhận file .json.')
  })

  test('JSON xác nhận gửi lại gói và ref các mục đã bỏ, không gửi rows', async () => {
    const writes = stubJson()
    mount()
    await userEvent.click(await screen.findByRole('button', { name: 'JSON' }))
    await userEvent.upload(screen.getByLabelText('Chọn file'), new File(['{}'], 'bo.json', { type: 'application/json' }))
    await userEvent.click(screen.getByRole('button', { name: 'Kiểm tra dữ liệu' }))
    await screen.findByText(/1 tạo, 1 cập nhật, 1 lỗi/)
    await userEvent.click(screen.getByRole('button', { name: 'Bỏ dòng 3' }))
    await userEvent.click(screen.getByLabelText('Bỏ qua dòng lỗi'))
    await userEvent.click(screen.getByRole('button', { name: 'Nhập 2 mục' }))
    expect(await screen.findByText('Đã tạo 1 câu, cập nhật 1 câu.')).toBeInTheDocument()
    expect(writes.find((w) => w.url === `${BASE}/imports`)!.body).toEqual({
      source: 'JSON', mode: 'SKIP_INVALID', pkg: jsonPkg, skip: ['questions[2]'],
    })
  })

  test.each([['EXCEL', 'bo.xlsx'], ['WORD', 'bo.docx']])('%s tải lên và xác nhận theo gói', async (source, filename) => {
    const writes = stubJson({ ...jsonPreview, source, rows: jsonPreview.rows.map((r) => ({ ...r, sheet: 'Nhóm' })) })
    mount()
    await userEvent.click(await screen.findByRole('button', { name: 'Excel / Word' }))
    expect(screen.getByText('Chưa chọn file')).toBeInTheDocument()
    await userEvent.upload(screen.getByLabelText('Chọn file .xlsx hoặc .docx'), new File(['x'], filename))
    expect(screen.getByText(filename)).toBeInTheDocument()
    await userEvent.click(screen.getByRole('button', { name: 'Kiểm tra dữ liệu' }))
    await screen.findByText(/1 tạo, 1 cập nhật, 1 lỗi/)
    expect(((writes[0].body as FormData).get('file') as File).name).toBe(filename)
    await userEvent.click(screen.getByRole('button', { name: 'Bỏ dòng 3' }))
    await userEvent.click(screen.getByRole('button', { name: 'Nhập 2 mục' }))
    await screen.findByText('Đã tạo 1 câu, cập nhật 1 câu.')
    expect(writes.find((w) => w.url === `${BASE}/imports`)!.body).toEqual({
      source, mode: 'ALL_OR_NOTHING', pkg: jsonPkg, skip: ['questions[2]'],
    })
  })

  test('tải mẫu Word cạnh mẫu Excel', async () => {
    const gets: string[] = []
    stubJson(jsonPreview, gets)
    const save = vi.fn(() => 'blob:x')
    vi.stubGlobal('URL', Object.assign(URL, { createObjectURL: save, revokeObjectURL: vi.fn() }))
    mount()
    await userEvent.click(await screen.findByRole('button', { name: 'Excel / Word' }))
    expect(screen.getByRole('button', { name: 'Tải mẫu Excel' })).toBeInTheDocument()
    await userEvent.click(screen.getByRole('button', { name: 'Tải mẫu Word' }))
    await waitFor(() => expect(save).toHaveBeenCalled())
    expect(gets).toContain('/api/admin/cms/import/templates.docx')
  })

  test('nút xuất bộ tải file Excel của bộ', async () => {
    const gets: string[] = []
    stubJson(jsonPreview, gets)
    const save = vi.fn(() => 'blob:x')
    vi.stubGlobal('URL', Object.assign(URL, { createObjectURL: save, revokeObjectURL: vi.fn() }))
    mount()
    await userEvent.click(await screen.findByRole('button', { name: 'Excel / Word' }))
    await userEvent.click(screen.getByRole('button', { name: 'Xuất bộ ra Excel' }))
    await waitFor(() => expect(save).toHaveBeenCalled())
    expect(gets).toContain(`${BASE}/export.xlsx`)
  })
})

const jsonPkg = { format: 'pps-bank/1', parts: [{ key: 'P1' }], groups: [], questions: [{ key: 'Q1' }, { key: 'Q2' }, { key: 'Q3' }] }
const jsonPreview = {
  source: 'JSON', total: 4, valid: 3, invalid: 1, warnings: [], created: 1, updated: 1, skipped: 1, pkg: jsonPkg,
  rows: [
    row(1, true, { kind: 'PART', key: 'P1', type: null, prompt: 'Part 1', ref: 'parts[0]', sheet: 'parts', question: null }),
    row(1, true, { key: 'Q1', action: 'UPDATE', ref: 'questions[0]', sheet: 'questions', question: null }),
    row(2, true, { key: 'Q2', action: 'SKIP', ref: 'questions[1]', sheet: 'questions', question: null }),
    row(3, false, { key: 'Q3', ref: 'questions[2]', sheet: 'questions', question: null, errors: [{ field: 'key', message: 'Đã có học viên làm: sửa trong CMS' }] }),
  ],
}

function stubJson(result: unknown = jsonPreview, gets: string[] = []) {
  const writes: { url: string; body: unknown }[] = []
  vi.stubGlobal('fetch', async (url: string, init: RequestInit = {}) => {
    const method = init.method ?? 'GET'
    if (method !== 'GET') writes.push({ url, body: init.body instanceof FormData ? init.body : init.body && JSON.parse(String(init.body)) })
    else gets.push(url)
    if (url === `${BASE}/imports` && method === 'GET') return json(200, [])
    if (url === `${BASE}/export.xlsx`) return new Response(new Blob(['xlsx']))
    if (url === '/api/admin/cms/import/templates.docx') return new Response(new Blob(['docx']))
    if (url === `${BASE}/imports/preview`) return json(200, result)
    if (url === `${BASE}/imports`) return json(201, { batchId: 4, imported: 2, created: 1, updated: 1, unchanged: 1, skipped: [] })
    return json(404)
  })
  return writes
}
