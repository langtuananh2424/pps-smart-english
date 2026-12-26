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
    [URL]: () => json(200, { limit: 1, remaining: 1, positionMs: 0, active: false }),
    [`${URL}/play`]: grants,
    [`${URL}/progress`]: (body) => { sent.push(body); return json(200, { limit: 1, remaining: 0, positionMs: 0, active: false }) },
  })
  show()
  expect(await screen.findByText('Còn 1 lần nghe')).toBeInTheDocument()
  expect(screen.queryByRole('slider')).not.toBeInTheDocument()
  expect(screen.queryByRole('button', { name: 'Tốc độ phát' })).not.toBeInTheDocument()
  await u.click(screen.getByRole('button', { name: 'Phát' }))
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
    [URL]: () => json(200, { limit: 1, remaining: 0, positionMs: 25_000, active: true }),
    [`${URL}/play`]: () => json(200, { url: 'u.mp3', limit: 1, remaining: 0, positionMs: 25_000 }),
    [`${URL}/progress`]: () => json(200, { limit: 1, remaining: 0, positionMs: 25_000, active: true }),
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
  const u = userEvent.setup()
  mockApi({ [URL]: () => json(200, { limit: 1, remaining: 1, positionMs: 0, active: false }), [`${URL}/play`]: () => err(403, 'play_limit_reached') })
  show()
  await screen.findByText('Còn 1 lần nghe')
  await u.click(screen.getByRole('button', { name: 'Phát' }))
  expect(await screen.findByText('Hết lượt nghe')).toBeInTheDocument()
  expect(screen.queryByRole('alert')).not.toBeInTheDocument()
})

test('ca có đặt số lần nghe: báo trước khi bắt đầu, vào phần Nghe dùng thanh nghe của ca', async () => {
  const u = userEvent.setup()
  guest()
  mockApi({
    [ATT]: () => json(200, attempt(live('READY', 'LISTENING', ['SPEAKING'], { listenLimit: 2 }))),
    [`${step('LISTENING')}/start`]: paper('LISTENING', { listenLimit: 2, groups: [group], questions: [{ id: 11, groupId: 4, skill: 'LISTENING', type: 'CHOICE_ONE', prompt: 'Câu 1', payload: null, choices: [{ id: 110, label: 'A', content: 'Alpha' }] }] }),
    [URL]: () => json(200, { limit: 2, remaining: 2, positionMs: 0, active: false }),
  })
  renderAt(PATH)
  expect(await screen.findByText('Mỗi đoạn nghe 2 lần. Tạm dừng được, không tua được.')).toBeInTheDocument()
  await u.click(screen.getByRole('button', { name: 'Bắt đầu' }))
  expect(await screen.findByText('Còn 2 lần nghe')).toBeInTheDocument()
})
