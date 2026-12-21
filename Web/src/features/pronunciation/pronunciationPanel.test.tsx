import { QueryClientProvider } from '@tanstack/react-query'
import { render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { setAccessToken } from '../../lib/api'
import { makeQueryClient } from '../../lib/queryClient'
import { json, mockApi } from '../../testUtils'
import type { GlossaryEntry } from '../lectures/api'
import { GlossaryDialog } from '../lectures/GlossaryDialog'
import type { PronunciationDeps } from './context'
import { PronunciationProvider } from './context'
import type { PronunciationEngine } from './engine'
import { EngineError, type WordResult } from './protocol'
import { RecorderError, type Recorder, type Recording } from './recorder'

const cat: GlossaryEntry = { id: 5, phrase: 'cat', partOfSpeech: 'noun', meaningVi: 'con mèo', example: null, source: 'MANUAL', phones: 'K AE T' }
const result: WordResult = {
  wordScore: 82,
  deviation: 0.1,
  phones: [
    { phone: 'K', gop: -0.05, score: 95, heardAs: null },
    { phone: 'AE', gop: -0.9, score: 41, heardAs: 'EH' },
    { phone: 'T', gop: -0.02, score: 98, heardAs: null },
  ],
}

function fakeEngine(over: Partial<PronunciationEngine> = {}) {
  return { warmup: vi.fn(async () => {}), score: vi.fn(async (_a: Float32Array, _p: string) => result), ...over }
}

// Micro giả: mỗi lượt thu chờ đến khi bấm Dừng (hoặc hết giờ ở bản thật).
function fakeRecorder(fail?: RecorderError) {
  const recordings: Recording[] = []
  const start = vi.fn(async (_maxMs: number) => {
    if (fail) throw fail
    let finish: (a: Float32Array) => void = () => {}
    const r = {
      result: new Promise<Float32Array>((res) => (finish = res)),
      stop: vi.fn(() => finish(new Float32Array(16000))),
      cancel: vi.fn(),
    }
    recordings.push(r)
    return r
  })
  const recorder: Recorder = { start }
  return { recorder, start, recordings }
}

function setup(opts: { entry?: GlossaryEntry; engine?: ReturnType<typeof fakeEngine>; recorder?: Recorder; supported?: boolean } = {}) {
  const engine = opts.engine ?? fakeEngine()
  const deps: PronunciationDeps = {
    supported: () => opts.supported ?? true,
    engine: () => engine,
    recorder: () => opts.recorder ?? fakeRecorder().recorder,
  }
  const view = render(
    <QueryClientProvider client={makeQueryClient()}>
      <PronunciationProvider value={deps}>
        <GlossaryDialog entry={opts.entry ?? cat} onClose={() => {}} />
      </PronunciationProvider>
    </QueryClientProvider>,
  )
  return { engine, view }
}

const progress = (body: object) => () => json(200, { glossaryId: 5, practiced: false, bestScore: null, attempts: 0, ...body })

beforeEach(() => setAccessToken(null))
afterEach(() => vi.unstubAllGlobals())

describe('luyện phát âm trong popup giải nghĩa (FR-AI-05)', () => {
  test('D-241: popup hiện phiên âm IPA có dấu nhấn dưới cụm từ, ô từng âm theo IPA', async () => {
    mockApi({
      '/api/me/pronunciation/words/7': progress({ glossaryId: 7 }),
      '/api/me/pronunciation/attempts': () => json(200, { glossaryId: 7, bestScore: 70, attempts: 1, xp: 1 }),
    })
    const hello: GlossaryEntry = { ...cat, id: 7, phrase: 'hello', phones: 'HH AH L OW', stressedPhones: 'HH AH0 L OW1' }
    const helloResult: WordResult = {
      wordScore: 70,
      deviation: 0.1,
      phones: ['HH', 'AH', 'L', 'OW'].map((phone) => ({ phone, gop: -0.1, score: 70, heardAs: phone === 'AH' ? 'AA' : null })),
    }
    const mic = fakeRecorder()
    setup({ entry: hello, recorder: mic.recorder, engine: fakeEngine({ score: vi.fn(async () => helloResult) }) })
    expect(screen.getByRole('dialog')).toHaveTextContent('/həˈloʊ/')
    expect(screen.queryByText(/HH AH L OW/)).not.toBeInTheDocument()
    await userEvent.click(screen.getByRole('button', { name: 'Luyện phát âm' }))
    await userEvent.click(await screen.findByRole('button', { name: 'Dừng' }))
    const chips = within(await screen.findByRole('list', { name: 'Điểm từng âm' })).getAllByRole('listitem')
    expect(chips.map((c) => c.textContent)).toEqual(['h70', 'ə70nghe như ɑ', 'l70', 'oʊ70'])
  })

  test('D-241: mục cũ chưa có dấu nhấn vẫn hiện IPA, không có ˈ', () => {
    mockApi({})
    setup({ entry: { ...cat, phones: null } })
    expect(screen.getByRole('dialog')).not.toHaveTextContent('/')
    setup({ entry: { ...cat, id: 8, phrase: 'about', phones: 'AH B AW T' } })
    expect(screen.getAllByRole('dialog')[1]).toHaveTextContent('/əbaʊt/')
  })

  test('mục không có phiên âm thì không có nút luyện, không tải mô hình', () => {
    mockApi({})
    const { engine } = setup({ entry: { ...cat, phones: null } })
    expect(screen.getByRole('dialog')).toHaveTextContent('con mèo')
    expect(screen.queryByRole('button', { name: 'Luyện phát âm' })).not.toBeInTheDocument()
    expect(engine.warmup).not.toHaveBeenCalled()
  })

  test('trình duyệt không đủ micro/Worker thì ẩn phần luyện', () => {
    mockApi({})
    setup({ supported: false })
    expect(screen.queryByRole('button', { name: 'Luyện phát âm' })).not.toBeInTheDocument()
  })

  test('mở popup thì làm nóng mô hình và hiện điểm cao nhất nếu đã luyện', async () => {
    mockApi({ '/api/me/pronunciation/words/5': progress({ practiced: true, bestScore: 70, attempts: 3 }) })
    const { engine } = setup()
    expect(screen.getByRole('button', { name: 'Luyện phát âm' })).toBeInTheDocument()
    expect(engine.warmup).toHaveBeenCalled()
    expect(await screen.findByText(/Điểm cao nhất/)).toHaveTextContent('Điểm cao nhất: 70')
  })

  test('thu → chấm → kết quả: điểm, màu từng âm, "nghe như", +XP, lưu điểm và thử lại', async () => {
    const posts: unknown[] = []
    mockApi({
      '/api/me/pronunciation/words/5': progress({}),
      '/api/me/pronunciation/attempts': (body) => (posts.push(body), json(200, { glossaryId: 5, bestScore: 82, attempts: 1, xp: 1 })),
    })
    const mic = fakeRecorder()
    const { engine } = setup({ recorder: mic.recorder })
    await userEvent.click(screen.getByRole('button', { name: 'Luyện phát âm' }))
    expect(await screen.findByText('Đang thu…')).toBeInTheDocument()
    expect(mic.start).toHaveBeenCalledWith(3000)
    const stop = screen.getByRole('button', { name: 'Dừng' })
    await waitFor(() => expect(stop).toHaveFocus())

    await userEvent.click(stop)
    expect(await screen.findByLabelText('Điểm phát âm 82 trên 100')).toBeInTheDocument()
    expect(engine.score).toHaveBeenCalledWith(expect.any(Float32Array), 'K AE T')
    const chips = within(screen.getByRole('list', { name: 'Điểm từng âm' })).getAllByRole('listitem')
    expect(chips.map((c) => c.textContent)).toEqual(['k95', 'æ41nghe như ɛ', 't98'])
    expect(chips[1].className).toContain('bg-danger-bg')
    expect(chips[0].className).toContain('bg-success-bg')
    expect(await screen.findByText('+1 XP')).toBeInTheDocument()
    expect(posts).toEqual([{ glossaryId: 5, score: 82 }])
    expect(screen.getByText(/Điểm cao nhất/)).toHaveTextContent('Điểm cao nhất: 82')

    await userEvent.click(screen.getByRole('button', { name: 'Thử lại' }))
    expect(await screen.findByText('Đang thu…')).toBeInTheDocument()
    expect(mic.start).toHaveBeenCalledTimes(2)
  })

  test('chưa cho phép micro thì báo lỗi, không chấm', async () => {
    mockApi({ '/api/me/pronunciation/words/5': progress({}) })
    const { engine } = setup({ recorder: fakeRecorder(new RecorderError('mic_denied')).recorder })
    await userEvent.click(screen.getByRole('button', { name: 'Luyện phát âm' }))
    expect(await screen.findByRole('alert')).toHaveTextContent('Bạn chưa cho phép dùng micro')
    expect(engine.score).not.toHaveBeenCalled()
    expect(screen.getByRole('button', { name: 'Luyện phát âm' })).toBeInTheDocument()
  })

  test('đọc quá ngắn hoặc không rõ: "Chưa nghe rõ, đọc lại nhé", không lưu điểm', async () => {
    const calls = mockApi({ '/api/me/pronunciation/words/5': progress({}) })
    const mic = fakeRecorder()
    setup({ recorder: mic.recorder, engine: fakeEngine({ score: vi.fn(async () => Promise.reject(new EngineError('too_short'))) }) })
    await userEvent.click(screen.getByRole('button', { name: 'Luyện phát âm' }))
    await userEvent.click(await screen.findByRole('button', { name: 'Dừng' }))
    expect(await screen.findByRole('alert')).toHaveTextContent('Chưa nghe rõ, đọc lại nhé')
    expect(calls).not.toContain('/api/me/pronunciation/attempts')
  })

  test('chưa có mô hình: thử tải lại trước khi thu, lỗi thì báo và không mở micro', async () => {
    mockApi({ '/api/me/pronunciation/words/5': progress({}) })
    const mic = fakeRecorder()
    const engine = fakeEngine({ warmup: vi.fn(async () => Promise.reject(new EngineError('model_unavailable'))) })
    setup({ recorder: mic.recorder, engine })
    await waitFor(() => expect(engine.warmup).toHaveBeenCalledTimes(1))
    await userEvent.click(screen.getByRole('button', { name: 'Luyện phát âm' }))
    expect(await screen.findByRole('alert')).toHaveTextContent('Chưa có mô hình chấm phát âm, thử lại sau')
    expect(engine.warmup).toHaveBeenCalledTimes(2)
    expect(mic.start).not.toHaveBeenCalled()
  })

  test('lưu điểm lỗi mạng: vẫn hiện điểm và báo chưa lưu', async () => {
    mockApi({
      '/api/me/pronunciation/words/5': progress({}),
      '/api/me/pronunciation/attempts': () => json(500, { error: { code: 'internal', message: 'Lỗi' } }),
    })
    setup()
    await userEvent.click(screen.getByRole('button', { name: 'Luyện phát âm' }))
    await userEvent.click(await screen.findByRole('button', { name: 'Dừng' }))
    expect(await screen.findByLabelText('Điểm phát âm 82 trên 100')).toBeInTheDocument()
    expect(await screen.findByRole('alert')).toHaveTextContent('Chưa lưu được kết quả. Điểm vẫn hiện ở đây.')
    expect(screen.queryByText(/XP/)).not.toBeInTheDocument()
  })

  test('đóng popup khi đang thu thì hủy lượt thu (tắt micro)', async () => {
    mockApi({ '/api/me/pronunciation/words/5': progress({}) })
    const mic = fakeRecorder()
    const { view } = setup({ recorder: mic.recorder })
    await userEvent.click(screen.getByRole('button', { name: 'Luyện phát âm' }))
    await screen.findByText('Đang thu…')
    await waitFor(() => expect(mic.recordings).toHaveLength(1))
    view.unmount()
    expect(mic.recordings[0].cancel).toHaveBeenCalled()
  })
})
