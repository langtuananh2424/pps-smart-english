import { QueryClientProvider } from '@tanstack/react-query'
import { render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { createMemoryRouter, RouterProvider } from 'react-router'
import { setAccessToken } from '../../../../lib/api'
import { makeQueryClient } from '../../../../lib/queryClient'
import { apiError, json, mockApi } from '../../../../testUtils'
import { bankRoutes } from './routes'
import { uploadImage } from './upload'

// TipTap có test riêng; ở đây thay bằng ô chữ để kiểm biểu mẫu.
vi.mock('./RichText', () => ({
  RichText: ({ label, value, onChange }: { label: string; value: string; onChange: (v: string) => void }) => (
    <textarea aria-label={label} defaultValue={value} onChange={(e) => onChange(e.target.value)} />
  ),
}))

const C = '/api/admin/cms'
const bank = { id: 5, topicId: 2, lessonId: null, title: 'Bộ A', isTrial: false, status: 'DRAFT', questionCount: 2, timeLimitSec: null, mode: 'PRACTICE', purpose: 'COURSE', playbackMode: 'FREE', playLimit: null }
const choice = (id: number, label: string, ok: boolean) => ({ id, label, content: `nd ${label}`, contentHtml: null, isCorrect: ok, explanation: null })
const q = (id: number, sortOrder: number, extra: object = {}) => ({
  id, bankId: 5, type: 'CHOICE_ONE', prompt: `Đề ${id}`, payload: null, answerKey: null, choices: [choice(1, 'A', true), choice(2, 'B', false)],
  explanation: null, sortOrder, grammarElementCodes: [], answerVersion: 1, regradeRequired: false, skill: null, instruction: null, media: [], groupId: null,
  promptHtml: null, transcriptExcerpt: null, ...extra,
})
const detail = (over: object = {}, questions = [q(11, 0, { regradeRequired: true }), q(12, 1)]) => ({ bank: { ...bank, ...over }, questions, groups: [] })

function renderAt(path: string) {
  const router = createMemoryRouter(bankRoutes.map((r) => ({ ...r, path: `/${r.path}` })), { initialEntries: [path] })
  render(
    <QueryClientProvider client={makeQueryClient()}>
      <RouterProvider router={router} />
    </QueryClientProvider>,
  )
  return router
}

beforeEach(() => setAccessToken(null))
afterEach(() => vi.unstubAllGlobals())
vi.spyOn(window, 'confirm').mockReturnValue(true)

describe('nhóm dạng IELTS theo cờ khóa (D-161)', () => {
  const open = async (over: object) => {
    mockApi({ [`${C}/banks/5`]: () => json(200, detail(over)), [`${C}/grammar-elements`]: () => json(200, []) })
    renderAt('/ngan-hang/5')
    await userEvent.click(await screen.findByRole('button', { name: '+ Thêm câu' }))
    return screen.getByLabelText('Dạng câu')
  }
  // 2.2: nhóm không có dạng nào thì ẩn (danh mục hiện chưa có dạng IELTS riêng). Từ vựng có Đọc to từ (D-240) ở bộ luyện tập.
  test('nhóm rỗng bị ẩn kể cả với bộ khóa IELTS', async () => {
    const sel = await open({ ielts: true, skill: 'READING' })
    expect(within(sel).queryByRole('group', { name: 'IELTS' })).toBeNull()
    expect(within(sel).getByRole('group', { name: 'Ngữ pháp' })).toBeInTheDocument()
  })
  test('bộ thường ẩn nhóm IELTS; bộ luyện tập có nhóm Từ vựng với dạng Đọc to từ', async () => {
    const sel = await open({ ielts: false })
    expect(within(sel).queryByRole('group', { name: 'IELTS' })).toBeNull()
    expect(within(within(sel).getByRole('group', { name: 'Từ vựng' })).getByRole('option', { name: 'Đọc to từ' })).toBeInTheDocument()
  })
  // D-261: cùng luật với CmsQuestionService.requireIeltsBank.
  test('đề đầu vào chọn được biến thể có bố cục, không có Sentence và Short answer', async () => {
    const sel = await open({ purpose: 'PLACEMENT', placementKind: 'CEFR', ielts: false, mode: 'EXAM' })
    await userEvent.selectOptions(sel, 'GAP_FILL')
    const variants = within(screen.getByLabelText('Biến thể'))
    for (const name of ['Table completion', 'Note completion', 'Form completion']) expect(variants.getByRole('option', { name })).toBeInTheDocument()
    for (const name of ['Sentence completion', 'Short-answer questions']) expect(variants.queryByRole('option', { name })).toBeNull()
    await userEvent.selectOptions(sel, 'MATCH')
    expect(within(screen.getByLabelText('Biến thể')).getByRole('option', { name: 'Matching headings' })).toBeInTheDocument()
  })
  test('D-268: đề đầu vào CEFR có Viết, Nói; không có dạng phản xạ', async () => {
    const sel = await open({ purpose: 'PLACEMENT', placementKind: 'CEFR', ielts: false, mode: 'EXAM' })
    const values = within(sel).getAllByRole('option').map((o) => (o as HTMLOptionElement).value)
    expect(values).toEqual(expect.arrayContaining(['WRITING', 'SPEAKING']))
    expect(values).not.toContain('REFLEX_CLIP')
    expect(values).not.toContain('SPEAKING_REFLEX')
  })
  test('D-240: bộ chế độ thi không có dạng Đọc to từ nên nhóm Từ vựng rỗng bị ẩn', async () => {
    const sel = await open({ mode: 'EXAM' })
    expect(within(sel).queryByRole('group', { name: 'Từ vựng' })).toBeNull()
    expect(within(sel).queryByRole('option', { name: 'Đọc to từ' })).toBeNull()
  })
})

describe('màn soạn bộ câu hỏi', () => {
  test('hiện cảnh báo chấm lại, không hiện luật Luyện ép khi bộ không phải LOCKED', async () => {
    const calls = mockApi({ [`${C}/banks/5`]: () => json(200, detail()), [`${C}/grammar-elements`]: () => json(200, []) })
    renderAt('/ngan-hang/5')
    expect(await screen.findByText('Đã có học viên làm câu này. Đổi đáp án cần chấm lại.')).toBeInTheDocument()
    expect(screen.queryByLabelText('Cần chấm lại')).not.toBeInTheDocument() // có người làm nhưng đáp án chưa đổi
    expect(screen.getByRole('link', { name: 'Nhập hàng loạt' })).toHaveAttribute('href', '/quan-tri/cms/ngan-hang/5/nhap-hang-loat')
    expect(screen.queryByText('Luật Luyện ép')).not.toBeInTheDocument()
    expect(calls.some((c) => c.includes('forced-listening'))).toBe(false)
  })

  test('bộ LOCKED mở luật Luyện ép; lưu theo cả bài gửi passPctTotal và groupThresholds rỗng', async () => {
    let put: unknown
    mockApi({
      [`${C}/banks/5`]: () => json(200, detail({ playbackMode: 'LOCKED' })),
      [`${C}/grammar-elements`]: () => json(200, []),
      [`${C}/banks/5/forced-listening`]: (body) => {
        if (body) put = body
        return json(200, { ruleId: null, playLimit: 3, passPctTotal: 70, hintEveryN: 3, wrongThreshold: 3, groupThresholds: [], thresholdMode: 'TOTAL' })
      },
    })
    renderAt('/ngan-hang/5')
    const total = await screen.findByLabelText('Ngưỡng đạt cả bài (%)')
    await userEvent.clear(total)
    await userEvent.type(total, '80')
    await userEvent.click(screen.getByRole('button', { name: 'Lưu luật Luyện ép' }))
    // Bộ không có nhóm nào có audio (bài Đọc): ẩn ô số lần nghe và không gửi playLimit.
    expect(screen.queryByLabelText('Số lần nghe tối đa')).toBeNull()
    await waitFor(() => expect(put).toEqual({ hintEveryN: 3, wrongThreshold: 3, passPctTotal: 80, groupThresholds: [] }))
  })

  test('bộ LOCKED có nhóm audio thì hiện ô số lần nghe tối đa', async () => {
    const group = { id: 1, bankId: 5, sortOrder: 0, title: 'Part 1', audioAssetId: 9 }
    mockApi({
      [`${C}/banks/5`]: () => json(200, { ...detail({ playbackMode: 'LOCKED' }), groups: [group] }),
      [`${C}/grammar-elements`]: () => json(200, []),
      [`${C}/banks/5/forced-listening`]: () => json(200, { ruleId: null, playLimit: 3, passPctTotal: 70, hintEveryN: 3, wrongThreshold: 3, groupThresholds: [], thresholdMode: 'TOTAL' }),
    })
    renderAt('/ngan-hang/5')
    expect(await screen.findByLabelText('Số lần nghe tối đa')).toBeInTheDocument()
  })

  test('thêm câu: lỗi từ backend hiện ở ô, sửa xong gửi đúng body và chọn đáp án đúng', async () => {
    const bodies: Record<string, unknown>[] = []
    mockApi({
      [`${C}/banks/5`]: () => json(200, detail()),
      [`${C}/grammar-elements`]: () => json(200, []),
      [`${C}/banks/5/questions`]: (body) => {
        bodies.push(body as Record<string, unknown>)
        return bodies.length === 1 ? apiError(400, 'Dữ liệu không hợp lệ', { choices: 'Phải có đúng 1 lựa chọn đúng' }) : json(201, q(13, 2))
      },
    })
    renderAt('/ngan-hang/5')
    await userEvent.click(await screen.findByRole('button', { name: '+ Thêm câu' }))
    await userEvent.type(screen.getByLabelText('Đề bài'), 'She ___ tired')
    await userEvent.type(screen.getByLabelText('Nội dung lựa chọn 1'), 'is')
    await userEvent.type(screen.getByLabelText('Nội dung lựa chọn 2'), 'are')

    await userEvent.click(screen.getAllByRole('button', { name: 'Lưu câu hỏi' })[0])
    expect(await screen.findByText('Phải có đúng 1 lựa chọn đúng')).toBeInTheDocument()

    await userEvent.click(screen.getAllByRole('radio', { name: 'Đúng' })[1])
    await userEvent.click(screen.getAllByRole('button', { name: 'Lưu câu hỏi' })[0])
    await waitFor(() => expect(bodies).toHaveLength(2))
    expect(bodies[1]).toMatchObject({
      type: 'CHOICE_ONE',
      promptHtml: 'She ___ tired',
      sortOrder: 2,
      payload: null,
      answerKey: null,
      groupId: null,
      choices: [
        { label: 'A', contentHtml: 'is', isCorrect: false },
        { label: 'B', contentHtml: 'are', isCorrect: true },
      ],
    })
    expect(bodies[1]).not.toHaveProperty('skill')
  })

  test('đổi sang dạng điền từ: chỗ trống sinh ô đáp án và payload đúng dạng backend', async () => {
    let body: Record<string, unknown> = {}
    mockApi({
      [`${C}/banks/5`]: () => json(200, detail()),
      [`${C}/grammar-elements`]: () => json(200, []),
      [`${C}/banks/5/questions`]: (b) => {
        body = b as Record<string, unknown>
        return json(201, q(13, 2))
      },
    })
    renderAt('/ngan-hang/5')
    await userEvent.click(await screen.findByRole('button', { name: '+ Thêm câu' }))
    await userEvent.selectOptions(screen.getByLabelText('Dạng câu'), 'GAP_FILL')
    await userEvent.type(screen.getByLabelText('Đề bài'), 'Điền từ')
    await userEvent.type(screen.getByLabelText('Văn bản'), 'He stayed {{1} it rained')
    await userEvent.type(await screen.findByLabelText('Đáp án chấp nhận'), 'because{enter}since')
    await userEvent.click(screen.getAllByRole('button', { name: 'Lưu câu hỏi' })[0])
    await waitFor(() => expect(body.type).toBe('GAP_FILL'))
    expect(body).toMatchObject({
      payload: { text: 'He stayed {1} it rained', gaps: [{ id: '1', mode: 'TYPE' }] },
      answerKey: { gaps: { '1': { accepted: ['because', 'since'] } } },
      choices: [],
    })
  })

  test('ảnh thiếu mô tả: chặn lưu, không gọi API ghi', async () => {
    const withImg = q(11, 0, { media: [{ assetId: 9, url: 'http://img/9', width: 10, height: 10, role: 'INLINE', displaySize: 'MD', altText: '' }] })
    const calls = mockApi({ [`${C}/banks/5`]: () => json(200, detail({}, [withImg])), [`${C}/grammar-elements`]: () => json(200, []) })
    renderAt('/ngan-hang/5')
    await userEvent.click((await screen.findAllByRole('button', { name: 'Lưu câu hỏi' }))[0])
    expect(await screen.findByText('Cần mô tả (alt) cho mọi ảnh')).toBeInTheDocument()
    expect(calls.some((c) => c.includes('/questions/11'))).toBe(false)
  })

  test('ngưỡng đạt: gửi passPct, lỗi 400 hiện dưới ô', async () => {
    const bodies: unknown[] = []
    mockApi({
      [`${C}/banks/5`]: (body) => {
        if (!body) return json(200, detail({ passPct: 70 }))
        bodies.push(body)
        return bodies.length === 1 ? apiError(400, 'Dữ liệu không hợp lệ', { passPct: 'Ngưỡng đạt từ 1 đến 100' }) : json(200, { ...bank, passPct: 85 })
      },
      [`${C}/grammar-elements`]: () => json(200, []),
    })
    renderAt('/ngan-hang/5')
    await userEvent.click(await screen.findByRole('button', { name: 'Thuộc tính bộ' }))
    const input = screen.getByLabelText('Ngưỡng đạt (%)')
    expect(input).toHaveValue(70)
    await userEvent.clear(input)
    await userEvent.type(input, '85')
    await userEvent.click(screen.getByRole('button', { name: 'Lưu thuộc tính' }))
    expect(await screen.findByText('Ngưỡng đạt từ 1 đến 100')).toBeInTheDocument()
    await userEvent.click(screen.getByRole('button', { name: 'Lưu thuộc tính' }))
    await waitFor(() => expect(bodies).toHaveLength(2))
    expect(bodies[1]).toMatchObject({ passPct: 85 })
  })

  test('đổi thứ tự câu: PATCH sortOrder của hai câu hoán đổi cho nhau', async () => {
    const patches: Record<string, unknown> = {}
    mockApi({
      [`${C}/banks/5`]: () => json(200, detail()),
      [`${C}/grammar-elements`]: () => json(200, []),
      [`${C}/questions/11`]: (b, init) => ((patches[`${init?.method} 11`] = b), json(200, q(11, 1))),
      [`${C}/questions/12`]: (b, init) => ((patches[`${init?.method} 12`] = b), json(200, q(12, 0))),
    })
    renderAt('/ngan-hang/5')
    await userEvent.click(await screen.findByRole('button', { name: 'Đưa câu 2 lên' }))
    await waitFor(() => expect(patches).toEqual({ 'PATCH 12': { sortOrder: 0 }, 'PATCH 11': { sortOrder: 1 } }))
  })
})

describe('danh sách bộ câu hỏi', () => {
  const tree = { course: { id: 1, title: 'IELTS' }, levels: [{ level: { id: 1, title: 'Level 1' }, topics: [{ topic: { id: 2, title: 'Topic X' }, lessons: [{ id: 7, title: 'Bài 1' }] }] }] }

  test('chọn khóa và topic rồi tạo bộ; bỏ trống ngưỡng đạt thì không gửi', async () => {
    let created: Record<string, unknown> | undefined
    mockApi({
      '/api/me/permissions': () => json(200, { permissions: ['cms.content', 'cms.manage'] }),
      [`${C}/courses?limit=100`]: () => json(200, { data: [{ id: 1, title: 'IELTS' }], nextCursor: null }),
      [`${C}/courses/1`]: () => json(200, tree),
      [`${C}/banks?limit=20&page=1`]: () => json(200, { data: [], nextCursor: null }),
      [`${C}/banks?courseId=1&limit=20&page=1`]: () => json(200, { data: [], nextCursor: null }),
      [`${C}/banks?courseId=1&topicId=2&limit=20&page=1`]: () => json(200, { data: [{ ...bank, courseId: 1, courseTitle: 'IELTS', topicId: 2, topicTitle: 'Topic X', updatedAt: null }], nextCursor: null }),
      [`${C}/topics/2/banks`]: (b) => {
        created = b as Record<string, unknown>
        return json(201, bank)
      },
    })
    renderAt('/ngan-hang')
    await userEvent.click(await screen.findByRole('button', { name: /^IELTS/ }))
    await userEvent.click(await screen.findByRole('button', { name: /^Topic X/ }))
    expect(await screen.findByText('Bộ A')).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Bộ A' })).toHaveAttribute('href', '/quan-tri/cms/ngan-hang/5')

    await userEvent.click(screen.getByRole('button', { name: 'Tạo bộ' }))
    expect(screen.getByLabelText('Ngưỡng đạt (%)')).toHaveValue(null)
    await userEvent.click(screen.getByRole('button', { name: 'Tạo bộ' }))
    expect(await screen.findByText('Vui lòng nhập tên bộ câu hỏi')).toBeInTheDocument()
    await userEvent.type(screen.getByLabelText('Tên bộ câu hỏi'), 'Bộ mới')
    await userEvent.selectOptions(screen.getByLabelText('Bài giảng gắn kèm'), '7')
    await userEvent.click(screen.getByRole('button', { name: 'Tạo bộ' }))
    await waitFor(() => expect(created).toEqual({ title: 'Bộ mới', isTrial: false, mode: 'PRACTICE', playbackMode: 'FREE', lessonId: 7 }))
  })

  test('Thuộc tính bộ trong màn soạn chi tiết cho phép chọn và gỡ bài giảng (gửi clearLesson)', async () => {
    let patched: unknown
    mockApi({
      [`${C}/banks/5`]: (body, init) => {
        if (init?.method === 'PATCH') {
          patched = body
          return json(200, { ...bank, lessonId: null })
        }
        return json(200, { ...detail({ lessonId: 7 }), topicLessons: [{ id: 7, title: 'Bài 7' }, { id: 8, title: 'Bài 8' }] })
      },
      [`${C}/grammar-elements`]: () => json(200, []),
    })
    renderAt('/ngan-hang/5')
    await userEvent.click(await screen.findByRole('button', { name: 'Thuộc tính bộ' }))
    const lessonSelect = await screen.findByLabelText('Bài giảng gắn kèm')
    expect(lessonSelect).toHaveValue('7')
    await userEvent.selectOptions(lessonSelect, '')
    await userEvent.click(screen.getByRole('button', { name: 'Lưu thuộc tính' }))
    await waitFor(() => expect(patched).toMatchObject({ clearLesson: true }))
  })
})

describe('tải ảnh lên', () => {
  test('xin quyền, POST multipart với field file cuối cùng, rồi gọi complete', async () => {
    const seen: string[] = []
    let form: FormData | undefined
    vi.stubGlobal('fetch', async (url: string, init?: RequestInit) => {
      seen.push(`${init?.method} ${url}`)
      if (url === '/api/admin/cms/media/images') return json(201, { assetId: 8, url: 'https://minio/up', fields: { key: 'tmp/1', policy: 'p' }, maxBytes: 1024 })
      if (url === 'https://minio/up') {
        form = init?.body as FormData
        return json(204)
      }
      return json(200, { id: 8, url: 'https://img/8', width: 4, height: 3 })
    })
    const img = await uploadImage(new File(['x'], 'a.png', { type: 'image/png' }))
    expect(img.id).toBe(8)
    expect(seen).toEqual(['POST /api/admin/cms/media/images', 'POST https://minio/up', 'POST /api/admin/cms/media/8/complete'])
    expect([...form!.keys()]).toEqual(['key', 'policy', 'file'])
  })

  test('tệp quá cỡ thì không gửi lên kho', async () => {
    const seen: string[] = []
    vi.stubGlobal('fetch', async (url: string) => {
      seen.push(url)
      return json(201, { assetId: 8, url: 'https://minio/up', fields: {}, maxBytes: 1 })
    })
    await expect(uploadImage(new File(['xx'], 'a.png', { type: 'image/png' }))).rejects.toThrow('vượt quá')
    expect(seen).toEqual(['/api/admin/cms/media/images'])
  })
})
