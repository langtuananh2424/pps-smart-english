import { act, fireEvent, render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { setAccessToken } from '../../lib/api'
import { json, mockApi, renderAt } from '../../testUtils'
import type { BankGroup } from '../practice/types'
import { ATT, attempt, err, guest, live, paper, PATH, step } from './liveFixtures'
import { SessionAudio } from './SessionAudio'

// D-265: ca thi nghe theo số lần, tạm dừng được, không tua.
const URL = `${ATT}/listening/4`
const group: BankGroup = { id: 4, title: 'Part 1', instruction: null, passageHtml: null, sortOrder: 1, hasAudio: true, audioDurationMs: 60_000 }
let media: HTMLAudioElement
let plays = 0

beforeEach(() => {
  setAccessToken(null)
  localStorage.clear()
  sessionStorage.clear()
  plays = 0
  let paused = true
  vi.spyOn(HTMLMediaElement.prototype, 'paused', 'get').mockImplementation(() => paused)
  vi.spyOn(HTMLMediaElement.prototype, 'play').mockImplementation(function (this: HTMLMediaElement) {
    media = this as HTMLAudioElement
    paused = false
    plays++
    fireEvent.play(this)
    return Promise.resolve()
  })
  vi.spyOn(HTMLMediaElement.prototype, 'pause').mockImplementation(function (this: HTMLMediaElement) {
    if (paused) return
    paused = true
    fireEvent.pause(this)
  })
})
afterEach(() => { vi.restoreAllMocks(); vi.unstubAllGlobals() })

const at = (sec: number) => act(() => { media.currentTime = sec; fireEvent.timeUpdate(media) })
const show = () => render(<SessionAudio attempt={{ attemptId: 7, guestToken: 'tok' }} group={group} />)

test('một lần nghe: tạm dừng rồi nghe tiếp không tốn lượt, không có nút tua, hết là khóa', async () => {
  const u = userEvent.setup()
  const grants = vi.fn(() => json(200, { url: 'u.mp3', limit: 1, remaining: 0, positionMs: 0 }))
  const sent: unknown[] = []
  mockApi({
    [URL]: () => json(200, { limit: 1, remaining: 1, used: 0, positionMs: 0, active: false }),
    [`${URL}/play`]: grants,
    [`${URL}/progress`]: (body) => { sent.push(body); return json(200, { limit: 1, remaining: 0, used: 1, positionMs: 0, active: false }) },
  })
  show()
  expect(await screen.findByRole('button', { name: 'Tạm dừng' })).toBeInTheDocument() // tự phát
  expect(screen.queryByRole('slider')).not.toBeInTheDocument()
  expect(screen.queryByRole('button', { name: 'Tốc độ phát' })).not.toBeInTheDocument()
  expect(await screen.findByText('Lần nghe cuối')).toBeInTheDocument()
  at(12)
  await u.click(screen.getByRole('button', { name: 'Tạm dừng' }))
  await waitFor(() => expect(sent).toEqual([{ positionMs: 12_000, ended: false }]))
  await u.click(screen.getByRole('button', { name: 'Tiếp tục' }))
  expect(plays).toBe(2)
  expect(grants).toHaveBeenCalledTimes(1)
  at(60)
  fireEvent.ended(media)
  expect(await screen.findByText('Hết lượt nghe')).toBeInTheDocument()
  expect(screen.getByRole('button', { name: 'Nghe lại' })).toBeDisabled()
  expect(sent.at(-1)).toEqual({ positionMs: 60_000, ended: true })
})

test('tải lại trang: nghe tiếp từ chỗ dở; tua bằng phím media bị kéo về', async () => {
  const u = userEvent.setup()
  mockApi({
    [URL]: () => json(200, { limit: 1, remaining: 0, used: 1, positionMs: 25_000, active: true }),
    [`${URL}/play`]: () => json(200, { url: 'u.mp3', limit: 1, remaining: 0, positionMs: 25_000 }),
    [`${URL}/progress`]: () => json(200, { limit: 1, remaining: 0, used: 1, positionMs: 25_000, active: true }),
  })
  show()
  await u.click(await screen.findByRole('button', { name: 'Tiếp tục' }))
  await screen.findByRole('button', { name: 'Tạm dừng' })
  expect(media.currentTime).toBe(25)
  media.currentTime = 5
  fireEvent.seeking(media)
  expect(media.currentTime).toBe(25)
  media.playbackRate = 2
  fireEvent(media, new Event('ratechange'))
  expect(media.playbackRate).toBe(1)
})

test('máy chủ báo hết lượt thì khóa nút, không hiện lỗi', async () => {
  mockApi({ [URL]: () => json(200, { limit: 1, remaining: 1, used: 0, positionMs: 0, active: false }), [`${URL}/play`]: () => err(403, 'play_limit_reached') })
  show()
  expect(await screen.findByText('Hết lượt nghe')).toBeInTheDocument()
  expect(screen.queryByRole('alert')).not.toBeInTheDocument()
})

test('trình duyệt chặn tự phát: báo bấm để nghe, bấm là phát, không tính thêm lượt', async () => {
  const u = userEvent.setup()
  const grants = vi.fn(() => json(200, { url: 'u.mp3', limit: 1, remaining: 0, positionMs: 0 }))
  mockApi({ [URL]: () => json(200, { limit: 1, remaining: 1, used: 0, positionMs: 0, active: false }), [`${URL}/play`]: grants, [`${URL}/progress`]: () => json(200, { limit: 1, remaining: 0, used: 1, positionMs: 0, active: true }) })
  vi.mocked(HTMLMediaElement.prototype.play).mockImplementationOnce(() => Promise.reject(new DOMException('x', 'NotAllowedError')))
  show()
  expect(await screen.findByText('Trình duyệt chặn tự phát, bấm để nghe.')).toBeInTheDocument()
  await u.click(screen.getByRole('button', { name: 'Tiếp tục' }))
  expect(await screen.findByRole('button', { name: 'Tạm dừng' })).toBeInTheDocument()
  expect(screen.queryByText('Trình duyệt chặn tự phát, bấm để nghe.')).not.toBeInTheDocument()
  expect(grants).toHaveBeenCalledTimes(1)
})

// Hai Part, mỗi Part một câu; máy chủ giả nhớ từng đoạn đã nghe.
async function twoParts(u: ReturnType<typeof userEvent.setup>) {
  guest()
  const q = (id: number, groupId: number) => ({ id, groupId, skill: 'LISTENING', type: 'CHOICE_ONE', prompt: `Câu hỏi ${id}`, payload: null, choices: [{ id: id * 10, label: 'A', content: 'Alpha' }] })
  const used: Record<number, number> = { 4: 0, 5: 0 }
  const parts = Object.fromEntries([4, 5].flatMap((id) => {
    const url = `${ATT}/listening/${id}`
    const view = (active: boolean) => json(200, { limit: 1, remaining: 1 - used[id], used: used[id], positionMs: 0, active })
    return [[url, () => view(false)], [`${url}/play`, () => { used[id] = 1; return json(200, { url: `${id}.mp3`, limit: 1, remaining: 0, positionMs: 0 }) }], [`${url}/progress`, () => view(false)]]
  }))
  mockApi({
    [ATT]: () => json(200, attempt(live('READY', 'LISTENING', ['SPEAKING'], { listenLimit: 1 }))),
    [`${step('LISTENING')}/start`]: paper('LISTENING', { listenLimit: 1, groups: [group, { ...group, id: 5, title: 'Part 2', sortOrder: 2 }], questions: [q(11, 4), q(12, 5)] }),
    [`${step('LISTENING')}/draft`]: () => json(200, { remainingSec: 1700 }),
    ...parts,
  })
  renderAt(PATH)
  expect(await screen.findByText('Mỗi đoạn nghe 1 lần. Audio tự phát, tạm dừng được, không tua được.')).toBeInTheDocument()
  await u.click(screen.getByRole('button', { name: 'Bắt đầu' }))
  expect(await screen.findByRole('button', { name: 'Tạm dừng' })).toBeInTheDocument()
}

test('nghe hết, đủ câu: tự sang Part sau và phát tiếp; Part cuối thì mở bảng xem lại', async () => {
  const u = userEvent.setup()
  await twoParts(u)
  await u.click(screen.getByRole('radio', { name: /Alpha/ }))
  fireEvent.ended(media)
  expect(await screen.findByRole('heading', { name: 'Listening Part 2' })).toBeInTheDocument()
  await waitFor(() => expect(media.src).toContain('5.mp3'))
  expect(await screen.findByRole('button', { name: 'Tạm dừng' })).toBeInTheDocument()
  await u.click(screen.getByRole('radio', { name: /Alpha/ }))
  fireEvent.ended(media)
  expect(await screen.findByRole('heading', { name: 'Bạn đã làm hết 2 câu' })).toBeInTheDocument() // không tự nộp
})

test('nghe hết, còn câu trống: popup cho xem lại hoặc sang Part sau', async () => {
  const u = userEvent.setup()
  await twoParts(u)
  fireEvent.ended(media)
  const dialog = await screen.findByRole('alertdialog', { name: 'Còn 1 câu chưa làm' })
  expect(dialog).toHaveTextContent('Listening Part 1 đã phát xong.')
  await u.click(screen.getByRole('button', { name: 'Xem lại' }))
  expect(screen.queryByRole('alertdialog')).not.toBeInTheDocument()
  expect(screen.getByRole('heading', { name: 'Listening Part 1' })).toBeInTheDocument()
  await u.click(screen.getByRole('button', { name: 'Sang Listening Part 2' }))
  expect(await screen.findByRole('heading', { name: 'Listening Part 2' })).toBeInTheDocument()
  await waitFor(() => expect(media.src).toContain('5.mp3'))
  await screen.findByRole('button', { name: 'Tạm dừng' })
  await u.click(screen.getByRole('button', { name: /^Listening 1/ })) // quay lại Part đã nghe: không phát lại
  expect(await screen.findByText('Hết lượt nghe')).toBeInTheDocument()
})
