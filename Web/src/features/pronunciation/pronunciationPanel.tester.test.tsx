import { QueryClientProvider } from '@tanstack/react-query'
import { act, fireEvent, render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { AuthProvider } from '../../auth/AuthContext'
import { setAccessToken } from '../../lib/api'
import { makeQueryClient } from '../../lib/queryClient'
import { json, mockApi } from '../../testUtils'
import type { GlossaryEntry } from '../lectures/api'
import { GlossaryDialog } from '../lectures/GlossaryDialog'
import { PronunciationProvider, type PronunciationDeps } from './context'
import type { PronunciationEngine } from './engine'
import type { WordResult } from './protocol'
import type { Recorder, Recording } from './recorder'

// Tester đợt FR-AI-05 (PR 199): bẫy focus của popup khi khung chấm không còn nút, tắt micro khi đóng popup lúc đang xin
// quyền, nội dung cụm từ hiển thị như chữ thường (không XSS), báo 429 khi lưu điểm, và khách chưa đăng nhập không gọi API /me.

const cat: GlossaryEntry = { id: 5, phrase: 'cat', partOfSpeech: 'noun', meaningVi: 'con mèo', example: null, source: 'MANUAL', phones: 'K AE T' }
const result: WordResult = { wordScore: 64, deviation: 0, phones: [{ phone: 'K', gop: -0.4, score: 64, heardAs: null }] }

const progress = () => json(200, { glossaryId: 5, practiced: false, bestScore: null, attempts: 0 })

function recording(): Recording & { finish: () => void } {
  let done: (a: Float32Array) => void = () => {}
  const result = new Promise<Float32Array>((res) => (done = res))
  return { result, stop: vi.fn(() => done(new Float32Array(16000))), cancel: vi.fn(), finish: () => done(new Float32Array(16000)) }
}

function setup(over: { engine?: PronunciationEngine; recorder?: Recorder; entry?: GlossaryEntry } = {}) {
  const engine: PronunciationEngine = over.engine ?? { warmup: vi.fn(async () => {}), score: vi.fn(async () => result) }
  const recorder: Recorder = over.recorder ?? { start: vi.fn(async () => recording()) }
  const deps: PronunciationDeps = { supported: () => true, engine: () => engine, recorder: () => recorder }
  const onClose = vi.fn()
  const view = render(
    <QueryClientProvider client={makeQueryClient()}>
      <PronunciationProvider value={deps}>
        <GlossaryDialog entry={over.entry ?? cat} onClose={onClose} />
      </PronunciationProvider>
    </QueryClientProvider>,
  )
  return { engine, recorder, view, onClose }
}

beforeEach(() => setAccessToken(null))
afterEach(() => vi.unstubAllGlobals())

describe('popup giải nghĩa + luyện phát âm: tester', () => {
  /**
   * Lúc "Đang chấm…"/"Đang tải mô hình…" khung chấm không còn nút nên focus về chính khung (tabIndex -1). Bẫy focus của
   * GlossaryDialog chỉ so với nút đầu/cuối, nên Shift+Tab từ khung không bị chặn và focus thoát ra trang phía sau popup.
   */
  test('Shift+Tab khi focus ở khung chấm (không còn nút) vẫn giữ focus trong popup', async () => {
    mockApi({ '/api/me/pronunciation/words/5': progress })
    setup({ engine: { warmup: vi.fn(async () => {}), score: vi.fn(() => new Promise<WordResult>(() => {})) } })
    await userEvent.click(screen.getByRole('button', { name: 'Luyện phát âm' }))
    await userEvent.click(await screen.findByRole('button', { name: 'Dừng' }))
    expect(await screen.findByText('Đang chấm…')).toBeInTheDocument()
    const dialog = screen.getByRole('dialog')
    // hiện tại focus về chính khung chấm (region, tabIndex -1)
    await waitFor(() => expect(document.activeElement !== document.body && dialog.contains(document.activeElement)).toBe(true))
    const focused = document.activeElement as HTMLElement
    const tabbables = Array.from(dialog.querySelectorAll<HTMLElement>('button, [href], input, select, textarea, [tabindex]:not([tabindex="-1"])'))
    const hasTabbableBefore = tabbables.indexOf(focused) > 0

    const notPrevented = fireEvent.keyDown(focused, { key: 'Tab', shiftKey: true })

    // trình duyệt chỉ tự giữ focus trong popup khi trước phần tử đang focus còn phần tử tab được trong popup
    if (notPrevented) {
      expect(hasTabbableBefore).toBe(true)
    } else {
      expect(dialog.contains(document.activeElement)).toBe(true)
      expect(document.activeElement?.tagName).toBe('BUTTON')
    }
  })

  test('đóng popup khi trình duyệt còn đang hỏi quyền micro: micro mở muộn vẫn bị tắt ngay, không chấm', async () => {
    mockApi({ '/api/me/pronunciation/words/5': progress })
    let grant: (r: Recording) => void = () => {}
    const start = vi.fn(() => new Promise<Recording>((res) => (grant = res)))
    const { engine, view } = setup({ recorder: { start } })
    await userEvent.click(screen.getByRole('button', { name: 'Luyện phát âm' }))
    await waitFor(() => expect(start).toHaveBeenCalled())
    view.unmount()

    const late = recording()
    grant(late)
    await waitFor(() => expect(late.cancel).toHaveBeenCalled())
    expect(engine.score).not.toHaveBeenCalled()
  })

  test('cụm từ chứa thẻ HTML hiện như chữ, không tạo phần tử', async () => {
    mockApi({ '/api/me/pronunciation/words/5': progress })
    const phrase = '<img src="x" onerror="alert(1)">'
    setup({ entry: { ...cat, phrase } })
    expect(screen.getByRole('heading', { name: phrase })).toBeInTheDocument()
    await userEvent.click(screen.getByRole('button', { name: 'Luyện phát âm' }))
    expect(await screen.findByText(`Đọc “${phrase}”, tự dừng sau 3 giây`)).toBeInTheDocument()
    expect(document.querySelector('img[src="x"]')).toBeNull()
  })

  test('lưu điểm bị giới hạn (429): vẫn hiện điểm, báo luyện hơi nhanh, không hiện +XP', async () => {
    mockApi({
      '/api/me/pronunciation/words/5': progress,
      '/api/me/pronunciation/attempts': () => json(429, { error: { code: 'rate_limited', message: 'Quá nhanh' } }),
    })
    setup()
    await userEvent.click(screen.getByRole('button', { name: 'Luyện phát âm' }))
    await userEvent.click(await screen.findByRole('button', { name: 'Dừng' }))
    expect(await screen.findByLabelText('Điểm phát âm 64 trên 100')).toBeInTheDocument()
    expect(await screen.findByRole('alert')).toHaveTextContent('Bạn luyện hơi nhanh, chờ một lát rồi thử lại nhé. Điểm lượt này chưa được lưu.')
    expect(screen.queryByText(/XP/)).not.toBeInTheDocument()
  })

  test('Esc khi đang thu: đóng popup và hủy lượt thu', async () => {
    mockApi({ '/api/me/pronunciation/words/5': progress })
    const rec = recording()
    const { onClose, view } = setup({ recorder: { start: vi.fn(async () => rec) } })
    await userEvent.click(screen.getByRole('button', { name: 'Luyện phát âm' }))
    await screen.findByRole('button', { name: 'Dừng' })
    await userEvent.keyboard('{Escape}')
    expect(onClose).toHaveBeenCalled()
    view.unmount() // trang cha gỡ popup khi onClose
    expect(rec.cancel).toHaveBeenCalled()
  })

  /**
   * Trang bài giảng công khai cho khách xem bài học thử (routes: /bai-giang/:lessonId) và LessonPage chặn mọi lời gọi /me khi
   * chưa đăng nhập. Popup giải nghĩa thì vẫn gắn khung luyện cho khách nên gọi GET /api/me/pronunciation/words/{id} → 401 →
   * refresh thất bại → onSessionLost() → queryClient.clear() xóa cả dữ liệu bài đang xem (và mô hình hàng trăm MB vẫn tải).
   */
  test('khách chưa đăng nhập mở popup giải nghĩa: không gọi API /me của phần luyện phát âm', async () => {
    const calls = mockApi({
      '/api/me/pronunciation/words/5': () => json(401, { error: { code: 'unauthorized', message: 'Chưa đăng nhập' } }),
    })
    const deps: PronunciationDeps = {
      supported: () => true,
      engine: () => ({ warmup: vi.fn(async () => {}), score: vi.fn(async () => result) }),
      recorder: () => ({ start: vi.fn(async () => recording()) }),
    }
    render(
      <QueryClientProvider client={makeQueryClient()}>
        <AuthProvider>
          <PronunciationProvider value={deps}>
            <GlossaryDialog entry={cat} onClose={() => {}} />
          </PronunciationProvider>
        </AuthProvider>
      </QueryClientProvider>,
    )
    expect(screen.getByRole('dialog')).toHaveTextContent('con mèo')
    await waitFor(() => expect(calls).toContain('/api/auth/refresh'))
    await act(async () => {
      await new Promise((r) => setTimeout(r, 30))
    })
    expect(calls).not.toContain('/api/me/pronunciation/words/5')
    expect(calls).not.toContain('/api/me/pronunciation/attempts')
  })
})
