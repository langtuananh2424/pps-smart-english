import { screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { setAccessToken } from '../../../lib/api'
import { auth, json, renderAt } from '../../../testUtils'
import { uploadVideo } from './questions/upload'

vi.mock('./questions/upload', () => ({ uploadAudio: vi.fn(), uploadImage: vi.fn(), uploadVideo: vi.fn() }))

const err = (status: number, code: string, message: string, details?: unknown) => json(status, { error: { code, message, details } })
const course = { id: 7, slug: 'ielts', title: 'IELTS', description: null, targetType: null, status: 'DRAFT', sequential: true, ielts: false, lessonCompletePercent: 80, examUnlockPercent: 70, examRetakes: 2, deliveryMode: 'SELF_PACED' }
const lesson = { id: 30, topicId: 20, type: 'VOCABULARY', title: 'Bài 1', durationSec: 120, sortOrder: 0, status: 'DRAFT', videoSource: 'YOUTUBE', videoRef: 'abc', subtitles: [{ lang: 'en', cueCount: 12, updatedAt: 'x' }] }
const tree = (l = lesson) => ({
  course,
  levels: [{ level: { id: 10, courseId: 7, code: 'A1', title: 'Sơ cấp', sortOrder: 0, status: 'DRAFT' }, topics: [{ topic: { id: 20, levelId: 10, title: 'Chào hỏi', sortOrder: 0, isFreeTrial: false, skill: 'LISTENING', status: 'DRAFT' }, lessons: [l] }] }],
})

interface Call { url: string; method: string; body: unknown }
function mock(handlers: Record<string, (body: unknown) => Response> = {}) {
  const calls: Call[] = []
  vi.stubGlobal('fetch', async (url: string, init?: RequestInit) => {
    const method = init?.method ?? 'GET'
    if (url === '/api/auth/refresh') return json(200, auth)
    if (url === '/api/me/permissions') return json(200, { permissions: ['cms.content', 'cms.manage'] })
    const body = init?.body instanceof FormData ? init.body : init?.body ? JSON.parse(String(init.body)) : undefined
    calls.push({ url, method, body })
    return (handlers[`${method} ${url}`] ?? (() => json(404)))(body)
  })
  return calls
}
const base = { 'GET /api/admin/cms/courses/7': () => json(200, tree()), 'GET /api/admin/cms/lessons/30/glossary': () => json(200, []) }
const open = () => renderAt('/quan-tri/cms/khoa-hoc/7/bai-giang/30')
const vtt = new File(['WEBVTT'], 'a.vtt', { type: 'text/vtt' })

beforeEach(() => setAccessToken(null))
afterEach(() => vi.unstubAllGlobals())

describe('CMS bài giảng: video và phụ đề', () => {
  test('tải phụ đề tiếng Anh gửi PUT multipart, dòng Việt chưa có thì không hiện số câu', async () => {
    const calls = mock({ ...base, 'PUT /api/admin/cms/lessons/30/subtitles/en': () => json(200, { lang: 'en', cueCount: 3, updatedAt: 'x' }) })
    open()
    expect(await screen.findByText('12 câu phụ đề')).toBeInTheDocument()
    expect(screen.getAllByText(/câu phụ đề/)).toHaveLength(1)
    await userEvent.upload(screen.getByLabelText('Tiếng Anh'), vtt)
    await waitFor(() => expect(calls.some((c) => c.method === 'PUT' && c.body instanceof FormData && (c.body.get('file') as File).name === 'a.vtt')).toBe(true))
  })

  test('lỗi 400 của tệp hiện dưới ô', async () => {
    mock({ ...base, 'PUT /api/admin/cms/lessons/30/subtitles/vi': () => err(400, 'validation', 'Dữ liệu không hợp lệ', { file: 'Phụ đề quá 5000 câu' }) })
    open()
    await userEvent.upload(await screen.findByLabelText('Tiếng Việt'), vtt)
    expect(await screen.findByText('Phụ đề quá 5000 câu')).toBeInTheDocument()
  })

  test('xóa phụ đề cần xác nhận', async () => {
    const calls = mock({ ...base, 'DELETE /api/admin/cms/lessons/30/subtitles/en': () => json(204) })
    open()
    await userEvent.click(await screen.findByRole('button', { name: 'Xóa phụ đề Tiếng Anh' }))
    expect(calls.some((c) => c.method === 'DELETE')).toBe(false)
    await userEvent.click(screen.getByRole('button', { name: 'Xác nhận xóa phụ đề Tiếng Anh' }))
    await waitFor(() => expect(calls.some((c) => c.method === 'DELETE')).toBe(true))
  })

  test('tải video lên rồi PATCH videoSource STORAGE kèm videoMediaId', async () => {
    vi.mocked(uploadVideo).mockImplementation(async (_f, onProgress) => (onProgress(50), { id: 77 }))
    const calls = mock({ ...base, 'PATCH /api/admin/cms/lessons/30': () => json(200, lesson) })
    open()
    await userEvent.click(await screen.findByLabelText('Tải video lên'))
    await userEvent.upload(screen.getByLabelText('Chọn tệp video (mp4)'), new File(['x'], 'v.mp4', { type: 'video/mp4' }))
    await waitFor(() => expect(calls.find((c) => c.method === 'PATCH')?.body).toEqual({ videoSource: 'STORAGE', videoMediaId: 77 }))
    expect(vi.mocked(uploadVideo).mock.calls[0][2]).toBe('/admin/cms/media/lesson-video')
  })

  test('bài STORAGE hiện "Video đã tải lên" và xem thử', async () => {
    mock({ ...base, 'GET /api/admin/cms/courses/7': () => json(200, tree({ ...lesson, videoSource: 'STORAGE', videoRef: 'k', videoUrl: 'https://s/v.mp4' } as never)) })
    open()
    expect(await screen.findByText(/Video đã tải lên/)).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Xem thử' })).toHaveAttribute('href', 'https://s/v.mp4')
  })
})

describe('CMS bài giảng: từ nối và giải nghĩa', () => {
  const item = { id: 5, phrase: 'however', partOfSpeech: 'adv', meaningVi: 'tuy nhiên', example: null, source: 'WIKTIONARY' }

  test('liệt kê mục, hiện nhãn Wiktionary và thu gọn form thêm mặc định', async () => {
    mock({ ...base, 'GET /api/admin/cms/lessons/30/glossary': () => json(200, [item]) })
    open()
    expect(await screen.findByText('tuy nhiên')).toBeInTheDocument()
    expect(screen.getByText('Wiktionary')).toBeInTheDocument()
    expect(screen.queryByLabelText('Từ hoặc cụm từ')).toBeNull()
    expect(screen.getByRole('button', { name: 'Thêm từ vựng' })).toBeInTheDocument()
  })

  test('gợi ý nghĩa điền sẵn và gửi source WIKTIONARY', async () => {
    const calls = mock({
      ...base,
      'GET /api/admin/cms/dictionary?q=environment': () => json(200, [{ word: 'environment', partOfSpeech: 'noun', meaningVi: 'môi trường', example: 'Protect it.' }]),
      'POST /api/admin/cms/lessons/30/glossary': () => json(201, { ...item, id: 6 }),
    })
    open()
    await userEvent.click(await screen.findByRole('button', { name: 'Thêm từ vựng' }))
    await userEvent.type(screen.getByLabelText('Từ hoặc cụm từ'), 'environment')
    await userEvent.click(screen.getByRole('button', { name: 'Gợi ý nghĩa' }))
    await userEvent.click(await screen.findByRole('button', { name: /môi trường/ }))
    expect(screen.getByLabelText('Nghĩa tiếng Việt')).toHaveValue('môi trường')
    await userEvent.click(screen.getByRole('button', { name: 'Thêm mục' }))
    await waitFor(() => expect(calls.find((c) => c.method === 'POST')?.body).toEqual({ phrase: 'environment', partOfSpeech: 'noun', meaningVi: 'môi trường', example: 'Protect it.', source: 'WIKTIONARY' }))
  })

  test('tự gõ nghĩa gửi MANUAL; 409 hiện thông điệp', async () => {
    const calls = mock({ ...base, 'POST /api/admin/cms/lessons/30/glossary': () => err(409, 'glossary_duplicate', 'Cụm từ đã có trong bài') })
    open()
    await userEvent.click(await screen.findByRole('button', { name: 'Thêm từ vựng' }))
    await userEvent.type(screen.getByLabelText('Từ hoặc cụm từ'), 'so')
    await userEvent.type(screen.getByLabelText('Nghĩa tiếng Việt'), 'vì vậy')
    await userEvent.click(screen.getByRole('button', { name: 'Thêm mục' }))
    expect(await screen.findByText('Cụm từ đã có trong bài')).toBeInTheDocument()
    expect((calls.find((c) => c.method === 'POST')?.body as { source: string }).source).toBe('MANUAL')
  })
})

// FR-AI-05, D-242: chuỗi âm chấm điểm (token IPA espeak) của mục giải nghĩa; D-241: kèm IPA học viên thấy.
describe('CMS bài giảng: phiên âm', () => {
  const item = { id: 5, phrase: 'however', partOfSpeech: 'adv', meaningVi: 'tuy nhiên', example: null, source: 'MANUAL', phones: 'h aʊ ɛ v ɚ', stressedPhones: 'HH AW2 EH1 V ER0' }

  test('hiện phiên âm trong danh sách; mục chưa có phiên âm thì báo', async () => {
    mock({ ...base, 'GET /api/admin/cms/lessons/30/glossary': () => json(200, [item, { ...item, id: 6, phrase: 'so', meaningVi: 'vì vậy', phones: null }]) })
    open()
    expect(await screen.findByText('Phiên âm: /ˌhaʊˈɛvɚ/ · Âm chấm điểm: h aʊ ɛ v ɚ')).toBeInTheDocument()
    expect(screen.getByText('Chưa có phiên âm, học viên chưa luyện phát âm được từ này')).toBeInTheDocument()
  })

  test('thêm mục: chuỗi âm gộp khoảng trắng, giữ chữ thường IPA; để trống thì không gửi', async () => {
    const calls = mock({ ...base, 'POST /api/admin/cms/lessons/30/glossary': () => json(201, { ...item, id: 7 }) })
    open()
    await userEvent.click(await screen.findByRole('button', { name: 'Thêm từ vựng' }))
    expect(screen.getByText(/Để trống để tự lấy từ từ điển\. .*Ví dụ: k æ t, h ə l oʊ\./)).toBeInTheDocument()
    expect(screen.getByText('Để trống: máy chủ tự lấy chuỗi âm từ từ điển khi lưu')).toBeInTheDocument()
    await userEvent.type(screen.getByLabelText('Từ hoặc cụm từ'), 'cat')
    await userEvent.type(screen.getByLabelText('Nghĩa tiếng Việt'), 'con mèo')
    await userEvent.type(screen.getByLabelText('Chuỗi âm chấm điểm (IPA)'), ' k  æ t ')
    expect(screen.getByText('Âm chấm điểm: k · æ · t')).toBeInTheDocument()
    await userEvent.click(screen.getByRole('button', { name: 'Thêm mục' }))
    await waitFor(() => expect((calls.find((c) => c.method === 'POST')?.body as { phones?: string }).phones).toBe('k æ t'))
  })

  test('sửa mục: không đổi phiên âm thì không gửi, xóa trắng gửi "" để máy chủ tính lại', async () => {
    const calls = mock({
      ...base,
      'GET /api/admin/cms/lessons/30/glossary': () => json(200, [item]),
      'PATCH /api/admin/cms/glossary/5': () => json(200, item),
    })
    open()
    await userEvent.click(await screen.findByRole('button', { name: 'Sửa however' }))
    expect(screen.getByLabelText('Chuỗi âm chấm điểm (IPA)')).toHaveValue('h aʊ ɛ v ɚ')
    expect(screen.getByText('IPA học viên thấy: /ˌhaʊˈɛvɚ/')).toBeInTheDocument() // D-241: chưa sửa thì dùng bản có dấu nhấn đã lưu
    await userEvent.click(screen.getByRole('button', { name: 'Lưu mục' }))
    await waitFor(() => expect(calls.filter((c) => c.method === 'PATCH')).toHaveLength(1))
    expect(calls.find((c) => c.method === 'PATCH')?.body).not.toHaveProperty('phones')

    await userEvent.click(await screen.findByRole('button', { name: 'Sửa however' }))
    await userEvent.clear(screen.getByLabelText('Chuỗi âm chấm điểm (IPA)'))
    await userEvent.click(screen.getByRole('button', { name: 'Lưu mục' }))
    await waitFor(() => expect(calls.filter((c) => c.method === 'PATCH')).toHaveLength(2))
    expect((calls.filter((c) => c.method === 'PATCH')[1].body as { phones?: string }).phones).toBe('')
  })

  test('phiên âm sai: hiện thông điệp 400 của máy chủ', async () => {
    mock({
      ...base,
      'GET /api/admin/cms/lessons/30/glossary': () => json(200, [item]),
      'PATCH /api/admin/cms/glossary/5': () => err(400, 'glossary_phones_invalid', 'Chuỗi âm không hợp lệ'),
    })
    open()
    await userEvent.click(await screen.findByRole('button', { name: 'Sửa however' }))
    await userEvent.clear(screen.getByLabelText('Chuỗi âm chấm điểm (IPA)'))
    await userEvent.type(screen.getByLabelText('Chuỗi âm chấm điểm (IPA)'), 'h QQ')
    expect(screen.getByText('Âm không có trong bộ âm của mô hình: QQ')).toBeInTheDocument()
    await userEvent.click(screen.getByRole('button', { name: 'Lưu mục' }))
    expect(await screen.findByText('Chuỗi âm không hợp lệ')).toBeInTheDocument()
  })
})
