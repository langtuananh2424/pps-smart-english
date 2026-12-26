import { screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { setAccessToken } from '../../../../lib/api'
import { auth, json, renderAt } from '../../../../testUtils'
import { uploadAudio, uploadImage, uploadVideo } from '../questions/upload'

vi.mock('../questions/upload', () => ({ uploadAudio: vi.fn(), uploadImage: vi.fn(), uploadVideo: vi.fn() }))

const item = (id: number, over: object = {}) => ({
  id, code: `M${id}`, kind: 'IMAGE', mime: 'image/webp', originalName: `anh-${id}.png`, sizeBytes: 2048, width: 800, height: 600,
  durationMs: null, youtubeId: null, sourceUrl: null, createdAt: '2026-12-12T00:00:00Z', url: `http://cdn/${id}.webp`, ...over,
})

interface Call { url: string; method: string; body: unknown }
function mock(list: (url: URL) => Response, post: Record<string, (body: unknown) => Response> = {}, perms = ['cms.content', 'cms.manage']) {
  const calls: Call[] = []
  vi.stubGlobal('fetch', async (url: string, init?: RequestInit) => {
    const method = init?.method ?? 'GET'
    if (url === '/api/auth/refresh') return json(200, auth)
    if (url === '/api/me/permissions') return json(200, { permissions: perms })
    const body = init?.body ? JSON.parse(String(init.body)) : undefined
    calls.push({ url, method, body })
    if (method === 'GET' && url.startsWith('/api/admin/cms/media?')) return list(new URL(url, 'http://x'))
    return (post[`${method} ${url}`] ?? (() => json(404)))(body)
  })
  return calls
}
const open = () => renderAt('/quan-tri/cms/thu-vien-media')
const table = async () => within(await screen.findByRole('table', { name: 'Thư viện media' }))

beforeEach(() => setAccessToken(null))
afterEach(() => {
  vi.unstubAllGlobals()
  vi.mocked(uploadImage).mockReset()
  vi.mocked(uploadAudio).mockReset()
  vi.mocked(uploadVideo).mockReset()
})

describe('CMS: thư viện media (bulk-import-spec mục 5)', () => {
  test('liệt kê tên file gốc, mã M{id}, loại và sang trang 2', async () => {
    const calls = mock((u) =>
      u.searchParams.get('page') === '2'
        ? json(200, { data: [item(1, { kind: 'AUDIO', originalName: 'nghe.mp3', durationMs: 65000, width: null, height: null })], nextCursor: null, total: 22 })
        : json(200, { data: [item(3, { kind: 'YOUTUBE', youtubeId: 'dQw4w9WgXcQ', url: null, originalName: 'Bài giảng', mime: null, sizeBytes: null, width: null, height: null }), item(2)], nextCursor: null, total: 22 }),
    )
    open()
    const t = await table()
    expect(t.getByText('Bài giảng')).toBeInTheDocument()
    expect(t.getByText('M3')).toBeInTheDocument()
    expect(t.getByText('anh-2.png')).toBeInTheDocument()
    expect(t.getByText('800×600 · 2 KB')).toBeInTheDocument()
    expect(calls[0].url).toBe('/api/admin/cms/media?limit=20&page=1')
    await userEvent.click(screen.getByRole('button', { name: 'Trang 2' }))
    expect(await screen.findByText('nghe.mp3')).toBeInTheDocument()
    expect(screen.getByText('1:05 · 2 KB')).toBeInTheDocument()
  })

  test('tìm theo tên và lọc theo loại gửi q, kind lên máy chủ', async () => {
    const calls = mock(() => json(200, { data: [], nextCursor: null }))
    open()
    expect(await screen.findByText('Chưa có media phù hợp.')).toBeInTheDocument()
    await userEvent.selectOptions(screen.getByLabelText('Loại media'), 'AUDIO')
    await userEvent.type(screen.getByLabelText('Tìm media'), 'M12')
    await waitFor(() => expect(calls.some((c) => c.url === '/api/admin/cms/media?kind=AUDIO&q=M12&limit=20&page=1')).toBe(true))
  })

  test('chép mã M{id} vào clipboard', async () => {
    mock(() => json(200, { data: [item(5)], nextCursor: null }))
    const user = userEvent.setup()
    const write = vi.spyOn(navigator.clipboard, 'writeText').mockResolvedValue()
    open()
    await user.click(await screen.findByRole('button', { name: 'Chép mã M5' }))
    expect(write).toHaveBeenCalledWith('M5')
    expect(await screen.findByText('Đã chép mã M5.')).toBeInTheDocument()
  })

  test('đổi tên tại chỗ: Enter lưu, Esc hủy, lỗi hiện ngay dưới ô', async () => {
    let fail = false
    const calls = mock(() => json(200, { data: [item(5), item(6, { originalName: null })], nextCursor: null }), {
      'PATCH /api/admin/cms/media/5': (b) => (fail ? json(400, { error: { code: 'validation_failed', message: 'Tên không hợp lệ' } }) : json(200, item(5, { originalName: (b as { name: string }).name }))),
    })
    const user = userEvent.setup()
    open()
    expect(await screen.findByText('Chưa có tên')).toBeInTheDocument()
    await user.click(await screen.findByRole('button', { name: 'Đổi tên M5' }))
    await user.keyboard('{Escape}')
    expect(screen.queryByLabelText('Tên M5')).not.toBeInTheDocument()
    expect(calls.some((c) => c.method === 'PATCH')).toBe(false)

    await user.click(screen.getByRole('button', { name: 'Đổi tên M5' }))
    const box = screen.getByLabelText('Tên M5')
    expect(box).toHaveValue('anh-5.png')
    await user.clear(box)
    await user.click(screen.getByRole('button', { name: 'Lưu' }))
    expect(await screen.findByRole('alert')).toHaveTextContent('Nhập tên từ 1 đến 200 ký tự.')
    await user.type(box, '  Ảnh bìa  {Enter}')
    await waitFor(() => expect(screen.queryByLabelText('Tên M5')).not.toBeInTheDocument())
    expect(calls.find((c) => c.method === 'PATCH')?.body).toEqual({ name: 'Ảnh bìa' })

    fail = true
    await user.click(screen.getByRole('button', { name: 'Đổi tên M5' }))
    await user.type(screen.getByLabelText('Tên M5'), 'Mới{Enter}')
    expect(await screen.findByRole('alert')).toHaveTextContent('Tên không hợp lệ')
    expect(screen.getByLabelText('Tên M5')).toBeInTheDocument()
  })

  test('xem trước ảnh, audio và YouTube', async () => {
    mock(() =>
      json(200, {
        data: [item(7), item(8, { kind: 'AUDIO', url: 'http://cdn/8.mp3', width: null, height: null }), item(9, { kind: 'YOUTUBE', youtubeId: 'dQw4w9WgXcQ', url: null })],
        nextCursor: null,
      }),
    )
    open()
    await userEvent.click(await screen.findByRole('button', { name: 'Xem trước M7' }))
    expect(within(screen.getByRole('region', { name: 'Xem trước M7' })).getByRole('img')).toHaveAttribute('src', 'http://cdn/7.webp')
    await userEvent.click(screen.getByRole('button', { name: 'Xem trước M8' }))
    expect(document.querySelector('audio')).toHaveAttribute('src', 'http://cdn/8.mp3')
    await userEvent.click(screen.getByRole('button', { name: 'Xem trước M9' }))
    expect(screen.getByRole('link', { name: /Mở trên YouTube/ })).toHaveAttribute('href', 'https://www.youtube.com/watch?v=dQw4w9WgXcQ')
    await userEvent.click(screen.getByRole('button', { name: 'Đóng' }))
    expect(screen.queryByRole('region', { name: 'Xem trước M9' })).not.toBeInTheDocument()
  })

  test('tải lên chọn đúng luồng theo loại tệp rồi làm mới danh sách', async () => {
    const calls = mock(() => json(200, { data: [], nextCursor: null }))
    vi.mocked(uploadImage).mockResolvedValue({ id: 21, url: 'u', width: 1, height: 1 })
    vi.mocked(uploadAudio).mockResolvedValue({ id: 22, durationMs: 1000 })
    vi.mocked(uploadVideo).mockResolvedValue({ id: 23 })
    open()
    await screen.findByText('Chưa có media phù hợp.')
    const files = [new File(['a'], 'a.png', { type: 'image/png' }), new File(['b'], 'b.mp3', { type: 'audio/mpeg' }), new File(['c'], 'c.mp4', { type: 'video/mp4' })]
    await userEvent.upload(screen.getByLabelText('Chọn tệp media'), files)
    expect(await screen.findByText('Đã tải lên M21, M22, M23.')).toBeInTheDocument()
    expect(uploadImage).toHaveBeenCalledWith(files[0])
    expect(uploadAudio).toHaveBeenCalledWith(files[1])
    expect(vi.mocked(uploadVideo).mock.calls[0][0]).toBe(files[2])
    await waitFor(() => expect(calls.filter((c) => c.url.startsWith('/api/admin/cms/media?')).length).toBeGreaterThan(1))
  })

  test('tệp không hỗ trợ báo lỗi, không gọi API tải lên', async () => {
    mock(() => json(200, { data: [], nextCursor: null }))
    open()
    await screen.findByText('Chưa có media phù hợp.')
    await userEvent.setup({ applyAccept: false }).upload(screen.getByLabelText('Chọn tệp media'), new File(['x'], 'x.mov', { type: 'video/quicktime' }))
    expect(await screen.findByText(/Không hỗ trợ tệp x.mov/)).toBeInTheDocument()
    expect(uploadVideo).not.toHaveBeenCalled()
  })

  test('dán link YouTube gửi độ dài; link ảnh không có ô độ dài; lỗi máy chủ hiện ra', async () => {
    const calls = mock(() => json(200, { data: [], nextCursor: null }), {
      'POST /api/admin/cms/media/external': (b) =>
        (b as { url: string }).url.includes('youtu')
          ? json(201, item(30, { kind: 'YOUTUBE', youtubeId: 'dQw4w9WgXcQ', url: null }))
          : json(400, { error: { code: 'external_url_blocked', message: 'Không được tải từ địa chỉ nội bộ hoặc dành riêng' } }),
    })
    open()
    await userEvent.click(await screen.findByRole('button', { name: 'Thêm từ link' }))
    await userEvent.type(screen.getByLabelText('Link'), 'https://youtu.be/dQw4w9WgXcQ')
    await userEvent.type(screen.getByLabelText('Độ dài (giây)'), '212')
    await userEvent.click(screen.getByRole('button', { name: 'Thêm vào thư viện' }))
    expect(await screen.findByText('Đã thêm M30.')).toBeInTheDocument()
    expect(calls.find((c) => c.method === 'POST')?.body).toEqual({ url: 'https://youtu.be/dQw4w9WgXcQ', durationSec: 212 })

    await userEvent.click(screen.getByRole('button', { name: 'Thêm từ link' }))
    await userEvent.type(screen.getByLabelText('Link'), 'http://10.0.0.1/a.png')
    expect(screen.queryByLabelText('Độ dài (giây)')).not.toBeInTheDocument()
    await userEvent.type(screen.getByLabelText('Tên hiển thị (không bắt buộc)'), 'Ảnh bìa')
    await userEvent.click(screen.getByRole('button', { name: 'Thêm vào thư viện' }))
    expect(await screen.findByText('Không được tải từ địa chỉ nội bộ hoặc dành riêng')).toBeInTheDocument()
    expect(calls.filter((c) => c.method === 'POST')[1].body).toEqual({ url: 'http://10.0.0.1/a.png', name: 'Ảnh bìa' })
  })

  test('không có quyền cms.content thì không vào được', async () => {
    const calls = mock(() => json(200, { data: [], nextCursor: null }), {}, ['order.view'])
    open()
    expect(await screen.findByRole('heading', { name: 'Không có quyền truy cập' })).toBeInTheDocument()
    expect(calls.some((c) => c.url.startsWith('/api/admin/cms/media'))).toBe(false)
  })
})
