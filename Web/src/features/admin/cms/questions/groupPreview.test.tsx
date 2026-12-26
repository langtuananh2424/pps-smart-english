import { QueryClientProvider } from '@tanstack/react-query'
import { render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { createMemoryRouter, RouterProvider } from 'react-router'
import { setAccessToken } from '../../../../lib/api'
import { makeQueryClient } from '../../../../lib/queryClient'
import { auth, json, mockApi, renderAt as renderApp } from '../../../../testUtils'
import { bankRoutes } from './routes'

// D-215 (1): xem cả bài từ nội dung đã lưu. TipTap có test riêng nên thay bằng ô chữ.
vi.mock('./RichText', () => ({
  RichText: ({ label, value, onChange }: { label: string; value: string; onChange: (v: string) => void }) => (
    <textarea aria-label={label} defaultValue={value} onChange={(e) => onChange(e.target.value)} />
  ),
}))

const C = '/api/admin/cms'
const bank = { id: 5, topicId: 2, lessonId: null, title: 'Bộ A', isTrial: false, status: 'DRAFT', questionCount: 6, timeLimitSec: null, mode: 'PRACTICE', purpose: 'COURSE', playbackMode: 'FREE', playLimit: null }
const choice = (id: number, label: string, text: string, ok: boolean) => ({ id, label, content: text, contentHtml: null, isCorrect: ok, explanation: null })
const q = (id: number, sortOrder: number, groupId: number | null, extra: object = {}) => ({
  id, bankId: 5, type: 'CHOICE_ONE', prompt: `Đề ${id}`, payload: null, answerKey: null, choices: [], explanation: null, sortOrder,
  grammarElementCodes: [], answerVersion: 1, regradeRequired: false, skill: null, instruction: null, media: [], groupId, promptHtml: null, transcriptExcerpt: null, ...extra,
})
const group = (id: number, sortOrder: number, extra: object = {}) => ({
  id, bankId: 5, sortOrder, title: `Nhóm ${id}`, instruction: null, passageHtml: null, audioAssetId: null, audioDurationMs: null, transcriptHtml: null, videoAssetId: null, videoYoutubeId: null, layout: null, partId: null, ...extra,
})
const groups = [
  group(1, 0, { title: 'Đọc hiểu', instruction: 'Đọc bài\nvà trả lời', passageHtml: '<p>Bài đọc về mèo</p>' }),
  group(2, 1, { title: 'Nghe địa điểm', audioAssetId: 9, layout: { kind: 'MAP', title: 'Bản đồ trường', points: [{ id: 'A', x: 10, y: 10 }, { id: 'B', x: 50, y: 50 }] } }),
  group(3, 2, { title: 'Điền chỗ trống', layout: { kind: 'TEXT', html: '<p>Tôi sống ở {s1} và {s2}</p>' } }),
  group(4, 3, { title: 'Nhóm trống' }),
]
const questions = [
  q(11, 0, 1, { choices: [choice(1, 'A', 'mèo', false), choice(2, 'B', 'chó', true)], explanation: 'Vì chó đúng' }),
  q(12, 1, 1, { type: 'FIX_ERROR', prompt: 'Sửa lỗi', payload: { tokens: ['He', 'go', 'home'] }, answerKey: { position: 1, corrections: ['goes'] } }),
  q(13, 2, 1, { type: 'GAP_FILL', prompt: 'Điền', payload: { text: 'I {1} here', gaps: [{ id: '1', mode: 'TYPE' }] }, answerKey: { gaps: { '1': { accepted: ['live'] } } } }),
  q(21, 3, 2, { type: 'MATCH', prompt: 'Thư viện ở đâu', payload: { item: 'Thư viện' }, answerKey: { option: 'B' } }),
  q(31, 4, 3, { type: 'GAP_FILL', prompt: 'ô 1', payload: { slot: 's1', mode: 'TYPE' }, answerKey: { accepted: ['Hà Nội'] } }),
  q(32, 5, 3, { type: 'GAP_FILL', prompt: 'ô 2', payload: { slot: 's2', mode: 'TYPE' }, answerKey: { accepted: ['Huế'] } }),
]
const detail = { bank, questions, groups }
const audioItem = (id: number, url: string) => ({ id, code: `M${id}`, kind: 'AUDIO', mime: 'audio/mpeg', originalName: 'a.mp3', sizeBytes: 1, width: null, height: null, durationMs: 1000, youtubeId: null, sourceUrl: null, createdAt: '2026-01-01', url })

function renderEditor(over: Record<string, () => Response> = {}) {
  const calls = mockApi({
    [`${C}/banks/5`]: () => json(200, detail),
    [`${C}/grammar-elements`]: () => json(200, []),
    [`${C}/media?q=M9&kind=AUDIO`]: () => json(200, { data: [audioItem(90, 'http://x/wrong.mp3'), audioItem(9, 'http://x/right.mp3')], nextCursor: null }),
    ...over,
  })
  const router = createMemoryRouter(bankRoutes.map((r) => ({ ...r, path: `/${r.path}` })), { initialEntries: ['/ngan-hang/5'] })
  render(
    <QueryClientProvider client={makeQueryClient()}>
      <RouterProvider router={router} />
    </QueryClientProvider>,
  )
  return calls
}
const openGroup = async (title: string) => {
  await userEvent.click(await screen.findByRole('button', { name: `Xem cả bài ${title}` }))
  return screen.findByRole('dialog', { name: title })
}
const switchReveal = (d: HTMLElement) => userEvent.click(within(d).getByRole('switch', { name: 'Hiện đáp án' }))

beforeEach(() => setAccessToken(null))
afterEach(() => vi.unstubAllGlobals())
vi.spyOn(window, 'confirm').mockReturnValue(true)

describe('xem cả bài', () => {
  test('nhóm không có câu thì không có nút', async () => {
    renderEditor()
    await screen.findByRole('button', { name: 'Xem cả bài Đọc hiểu' })
    expect(screen.queryByRole('button', { name: 'Xem cả bài Nhóm trống' })).toBeNull()
  })

  test('Ex. 3A và 3B mở chung một bài Ex. 3, đi trước/sau tính là một', async () => {
    const gs = [group(1, 0, { title: 'Ex. 2' }), group(2, 1, { title: 'Ex. 3A: Cấu trúc', instruction: 'Khoanh đáp án' }), group(3, 2, { title: 'Ex. 3B: Sửa lỗi', instruction: 'Tìm lỗi sai' }), group(4, 3, { title: 'Ex. 4' })]
    const qs = [q(11, 0, 1), q(21, 1, 2), q(22, 2, 2), q(31, 3, 3), q(41, 4, 4)]
    renderEditor({ [`${C}/banks/5`]: () => json(200, { bank, questions: qs, groups: gs }) })
    await userEvent.click(await screen.findByRole('button', { name: 'Xem cả bài Ex. 3B: Sửa lỗi' }))
    const d = await screen.findByRole('dialog', { name: 'Ex. 3' })
    const a = within(d).getByRole('region', { name: 'Ex. 3A: Cấu trúc' })
    const b = within(d).getByRole('region', { name: 'Ex. 3B: Sửa lỗi' })
    expect(within(a).getAllByRole('article')).toHaveLength(2)
    expect(within(a).getByText('Khoanh đáp án')).toBeInTheDocument()
    expect(within(b).getByRole('article', { name: 'Câu 1' })).toBeInTheDocument()
    await userEvent.click(within(d).getByRole('button', { name: 'Ex. sau' }))
    await userEvent.click(within(await screen.findByRole('dialog', { name: 'Ex. 4' })).getByRole('button', { name: 'Ex. trước' }))
    await userEvent.click(within(await screen.findByRole('dialog', { name: 'Ex. 3' })).getByRole('button', { name: 'Ex. trước' }))
    expect(await screen.findByRole('dialog', { name: 'Ex. 2' })).toBeInTheDocument()
  })

  test('mở thấy hướng dẫn, bài đọc và đủ mọi câu, 2 cột', async () => {
    renderEditor()
    const d = await openGroup('Đọc hiểu')
    expect(within(d).getByText('Hiển thị nội dung đã lưu')).toBeInTheDocument()
    expect(within(d).getByText(/Đọc bài/)).toHaveClass('whitespace-pre-line')
    expect(within(d).getByText('Bài đọc về mèo')).toBeInTheDocument()
    for (const n of [1, 2, 3]) expect(within(d).getByRole('article', { name: `Câu ${n}` })).toBeInTheDocument()
    expect(within(d).queryByRole('article', { name: 'Câu 4' })).toBeNull()
    expect(within(d).getByText('Bài đọc về mèo').closest('.md\\:grid-cols-2')).not.toBeNull()
  })

  test('đáp án tắt mặc định, bật thì đúng cho CHOICE_ONE, FIX_ERROR, GAP_FILL', async () => {
    renderEditor()
    const d = await openGroup('Đọc hiểu')
    expect(within(d).queryByText(/Đáp án đúng/)).toBeNull()
    expect(within(d).queryByText(/goes/)).toBeNull()
    expect(within(d).queryByText(/live/)).toBeNull()
    await switchReveal(d)
    expect(within(within(d).getByRole('article', { name: 'Câu 1' })).getByText(/B\. chó/)).toBeInTheDocument()
    expect(within(d).getByText('Vì chó đúng')).toBeInTheDocument()
    expect(within(within(d).getByRole('article', { name: 'Câu 2' })).getByText(/go → goes/)).toBeInTheDocument()
    expect(within(within(d).getByRole('article', { name: 'Câu 3' })).getByText(/live/)).toBeInTheDocument()
    await switchReveal(d)
    expect(within(d).queryByText(/Đáp án đúng/)).toBeNull()
  })

  test('FIX_ERROR tắt đáp án: từ sai không được tô', async () => {
    renderEditor()
    const d = await openGroup('Đọc hiểu')
    expect(d.querySelector('.bg-danger-bg')).toBeNull()
  })

  test('MATCH bản đồ: audio đúng mục theo id, đáp án hiện đúng điểm B', async () => {
    renderEditor()
    const d = await openGroup('Nghe địa điểm')
    await waitFor(() => expect(d.querySelector('audio')).toHaveAttribute('src', 'http://x/right.mp3'))
    expect(d.querySelector('audio')).toHaveAttribute('preload', 'none')
    expect(within(d).getByRole('region', { name: 'Bản đồ trường' })).toBeInTheDocument()
    expect(within(d).queryByText(/Đáp án đúng/)).toBeNull()
    await switchReveal(d)
    expect(within(d).getByText(/Đáp án đúng:/).parentElement).toHaveTextContent('Đáp án đúng: B')
  })

  test('lỗi audio hiện nút thử lại, phần còn lại vẫn dùng được', async () => {
    let fail = true
    renderEditor({ [`${C}/media?q=M9&kind=AUDIO`]: () => (fail ? json(500, { error: { code: 'X', message: 'lỗi' } }) : json(200, { data: [audioItem(9, 'http://x/ok.mp3')], nextCursor: null })) })
    const d = await openGroup('Nghe địa điểm')
    expect(await within(d).findByText('Không tải được audio.')).toBeInTheDocument()
    expect(within(d).getByRole('article', { name: 'Câu 4' })).toBeInTheDocument()
    fail = false
    await userEvent.click(within(d).getByRole('button', { name: 'Thử lại' }))
    await waitFor(() => expect(d.querySelector('audio')).toHaveAttribute('src', 'http://x/ok.mp3'))
  })

  test('bố cục TEXT chỉ vẽ một lần với mọi ô', async () => {
    renderEditor()
    const d = await openGroup('Điền chỗ trống')
    expect(within(d).getAllByText(/Tôi sống ở/)).toHaveLength(1)
    expect(within(d).getAllByRole('textbox')).toHaveLength(2)
    expect(within(d).getByRole('button', { name: 'Sửa câu 5' })).toBeInTheDocument()
    expect(within(d).getByRole('button', { name: 'Sửa câu 6' })).toBeInTheDocument()
    for (const t of within(d).getAllByRole('textbox')) expect(t).toBeDisabled()
    await switchReveal(d)
    expect(within(d).getByText(/Hà Nội/)).toBeInTheDocument()
    expect(within(d).getByText(/Huế/)).toBeInTheDocument()
  })

  test('Ex. trước/sau chuyển nhóm có câu, khóa hai đầu, giữ công tắc đáp án', async () => {
    renderEditor()
    let d = await openGroup('Đọc hiểu')
    expect(within(d).getByRole('button', { name: 'Ex. trước' })).toBeDisabled()
    await switchReveal(d)
    await userEvent.click(within(d).getByRole('button', { name: 'Ex. sau' }))
    d = screen.getByRole('dialog', { name: 'Nghe địa điểm' })
    expect(within(d).getByRole('switch', { name: 'Hiện đáp án' })).toHaveAttribute('aria-checked', 'true')
    await userEvent.click(within(d).getByRole('button', { name: 'Ex. sau' }))
    d = screen.getByRole('dialog', { name: 'Điền chỗ trống' })
    expect(within(d).getByRole('button', { name: 'Ex. sau' })).toBeDisabled() // nhóm trống bị bỏ qua
    await userEvent.click(within(d).getByRole('button', { name: 'Ex. trước' }))
    expect(screen.getByRole('dialog', { name: 'Nghe địa điểm' })).toBeInTheDocument()
  })

  test('Phần: dùng bài đọc của Phần, câu trực tiếp rồi từng nhóm con', async () => {
    const part = group(7, 0, { title: 'Phần 1', passageHtml: '<p>Bài đọc của Phần</p>', instruction: 'Chỉ dẫn Phần' })
    const kid = group(8, 1, { title: 'Nhóm con', instruction: 'Chỉ dẫn con', partId: 7 })
    renderEditor({ [`${C}/banks/5`]: () => json(200, { bank, groups: [part, kid], questions: [q(41, 0, 7), q(42, 1, 8)] }) })
    const d = await openGroup('Phần 1')
    expect(within(d).getByText('Bài đọc của Phần')).toBeInTheDocument()
    expect(within(d).getByText('Chỉ dẫn con')).toBeInTheDocument()
    expect(within(d).getByRole('article', { name: 'Câu 1' })).toBeInTheDocument()
    expect(within(d).getByRole('article', { name: 'Câu 2' })).toBeInTheDocument()
    await userEvent.click(within(d).getByRole('button', { name: 'Đóng hộp thoại' }))
    // Nhóm con mở riêng vẫn thấy bài đọc của Phần
    const d2 = await openGroup('Nhóm con')
    expect(within(d2).getByText('Bài đọc của Phần')).toBeInTheDocument()
    expect(within(d2).getByRole('article', { name: 'Câu 2' })).toBeInTheDocument() // đếm nối tiếp trong Phần
  })

  test('nhóm tên theo sách: số câu ở cửa sổ và danh sách khớp nhau, Ex. 2 đếm lại từ 1, Questions 11–17 từ 11', async () => {
    const gs = [group(1, 0, { title: 'Ex. 1' }), group(2, 1, { title: 'Ex. 2' }), group(3, 2, { title: 'Questions 11–17' })]
    renderEditor({ [`${C}/banks/5`]: () => json(200, { bank, groups: gs, questions: [q(51, 0, 1), q(52, 1, 2), q(53, 2, 2), q(54, 3, 3)] }) })
    const d = await openGroup('Ex. 2')
    expect(within(d).getAllByRole('article').map((a) => a.getAttribute('aria-label'))).toEqual(['Câu 1', 'Câu 2'])
    await userEvent.click(within(d).getByRole('button', { name: 'Ex. sau' }))
    expect(screen.getByRole('article', { name: 'Câu 11' })).toBeInTheDocument()
    await userEvent.click(screen.getByRole('button', { name: 'Đóng hộp thoại' }))
    const nav = screen.getByRole('navigation', { name: 'Danh sách câu' })
    expect(within(nav).getAllByRole('button', { name: /^\d+\. / }).map((b) => b.textContent!.split(' ')[0])).toEqual(['1.', '1.', '2.', '11.'])
    expect(within(nav).getByRole('button', { name: 'Đưa Ex. 2 câu 2 lên' })).toBeEnabled()
  })

  test('Sửa câu n đóng cửa sổ và chọn đúng câu trong form', async () => {
    renderEditor()
    const d = await openGroup('Đọc hiểu')
    await userEvent.click(within(d).getByRole('button', { name: 'Sửa câu 2' }))
    expect(screen.queryByRole('dialog', { name: 'Đọc hiểu' })).toBeNull()
    expect(screen.getByRole('button', { name: /^2\. Sửa lỗi/ })).toHaveAttribute('aria-current', 'true')
  })

  test('Esc đóng cửa sổ xem', async () => {
    renderEditor()
    await openGroup('Đọc hiểu')
    await userEvent.keyboard('{Escape}')
    expect(screen.queryByRole('dialog', { name: 'Đọc hiểu' })).toBeNull()
  })
})

describe('trong popup soạn câu', () => {
  const view = { ...bank, id: 55, lessonId: 30, questionCount: 1 }
  const lesson = { id: 30, topicId: 20, type: 'VOCABULARY', title: 'Bài 1', durationSec: 120, sortOrder: 0, status: 'DRAFT', videoSource: 'YOUTUBE', videoRef: 'abc', banks: [{ id: 55, title: 'Bộ 55', status: 'DRAFT', mode: 'PRACTICE' }] }
  const tree = {
    course: { id: 7, slug: 'ielts', title: 'IELTS cơ bản', description: null, targetType: null, status: 'DRAFT', sequential: true, lessonCompletePercent: 80, examUnlockPercent: 70, examRetakes: 2, deliveryMode: 'SELF_PACED' },
    levels: [{ level: { id: 10, courseId: 7, code: 'A1', title: 'Sơ cấp', sortOrder: 0, status: 'DRAFT' }, topics: [{ topic: { id: 20, levelId: 10, title: 'Chào hỏi', sortOrder: 0, isFreeTrial: false, skill: 'READING', status: 'DRAFT' }, lessons: [lesson] }] }],
  }

  test('Esc chỉ đóng cửa sổ xem trước, popup soạn câu còn nguyên', async () => {
    mockApi({
      '/api/auth/refresh': () => json(200, auth),
      '/api/me/permissions': () => json(200, { permissions: ['cms.content', 'cms.manage'] }),
      [`${C}/courses/7`]: () => json(200, tree),
      [`${C}/lessons/30/glossary`]: () => json(200, []),
      [`${C}/topics/20/banks`]: () => json(200, [view]),
      [`${C}/banks/55`]: () => json(200, { bank: view, questions: [q(11, 0, 1, { bankId: 55, choices: [choice(1, 'A', 'mèo', true)] })], groups: [group(1, 0, { title: 'Đọc hiểu' })], topicLessons: [] }),
      [`${C}/grammar-elements`]: () => json(200, []),
    })
    renderApp('/quan-tri/cms/khoa-hoc/7')
    await screen.findByText('Bài 1')
    await userEvent.click(screen.getByRole('button', { name: 'Thao tác Bài 1' }))
    await userEvent.click(screen.getByRole('menuitem', { name: 'Sửa' }))
    await userEvent.click(await screen.findByRole('button', { name: 'Soạn câu' }))
    const editor = await screen.findByRole('dialog', { name: 'Soạn câu hỏi' })
    await userEvent.click(await within(editor).findByRole('button', { name: 'Xem cả bài Đọc hiểu' }))
    expect(await screen.findByRole('dialog', { name: 'Đọc hiểu' })).toBeInTheDocument()
    await userEvent.keyboard('{Escape}')
    expect(screen.queryByRole('dialog', { name: 'Đọc hiểu' })).toBeNull()
    expect(screen.getByRole('dialog', { name: 'Soạn câu hỏi' })).toBeInTheDocument()
    expect(screen.queryByRole('alertdialog')).toBeNull()
  })
})
