import { act, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { setAccessToken } from '../../lib/api'
import { json, mockApi, renderAt } from '../../testUtils'
import { ATT, attempt, err, guest, live, PATH, result, speakingSet } from './liveFixtures'
import type { Live } from './types'

// D-263: phần Nói (đặc tả 17.2, 17.3, 17.6).
const room = { roomUrl: 'https://meet.example.com/abc' }
const speaking = (over: Partial<Live> = {}) => live('SPEAKING', 'SPEAKING', [], { speaking: room, canDefer: true, ...over })
const reading = live('READY', 'LISTENING', ['SPEAKING'])
const ALL = ['SPEAKING', 'LISTENING', 'READING', 'WRITING']
const body = (l: Live, r = result()) => () => json(200, attempt(l, r))

beforeEach(() => {
  setAccessToken(null)
  localStorage.clear()
  sessionStorage.clear()
  guest()
})
afterEach(() => { vi.useRealTimers(); vi.restoreAllMocks(); vi.unstubAllGlobals() })

test('đề theo Part có thẻ gợi ý; vào phòng mở tab mới; mã dự thi', async () => {
  mockApi({ [ATT]: body(speaking()), [`${ATT}/speaking`]: speakingSet })
  renderAt(PATH)
  const link = await screen.findByRole('link', { name: 'Vào phòng' })
  expect(link).toHaveAttribute('href', room.roomUrl)
  expect(link).toHaveAttribute('target', '_blank')
  expect(link).toHaveAttribute('rel', 'noopener noreferrer')
  const set = await screen.findByRole('region', { name: 'Đề Nói' })
  expect(within(set).getAllByRole('heading').map((h) => h.textContent)).toEqual(['Part 1', 'Part 2'])
  expect(within(set).getByText('who with')).toBeInTheDocument()
  expect(within(set).getAllByText('Do you work or study?')).toHaveLength(1)
  expect(screen.getByText('Lưu lại mã này để vào thi trên máy khác.')).toBeInTheDocument()
})

test.each([null, 'http://meet.example.com', 'javascript:alert(1)', 'abc'])('link phòng %s: không có nút vào phòng', async (roomUrl) => {
  mockApi({ [ATT]: body(speaking({ speaking: { roomUrl } })), [`${ATT}/speaking`]: speakingSet })
  renderAt(PATH)
  expect(await screen.findByText('Giáo viên sẽ hướng dẫn vào phòng.')).toBeInTheDocument()
  expect(screen.queryByRole('link', { name: 'Vào phòng' })).not.toBeInTheDocument()
})

test('giáo viên lưu band khi tab ẩn: tự sang phần sau, focus tiêu đề mới, không tải lại đề Nói', async () => {
  vi.useFakeTimers({ shouldAdvanceTime: true })
  vi.spyOn(document, 'visibilityState', 'get').mockReturnValue('hidden')
  let current = speaking()
  const set = vi.fn(speakingSet)
  mockApi({ [ATT]: () => body(current)(), [`${ATT}/speaking`]: set })
  renderAt(PATH)
  await screen.findByRole('region', { name: 'Đề Nói' })
  act(() => { window.dispatchEvent(new Event('visibilitychange')) })
  current = reading
  await act(() => vi.advanceTimersByTimeAsync(10_500))
  expect(await screen.findByRole('heading', { name: 'Phần Nghe' })).toHaveFocus()
  expect(screen.queryByRole('region', { name: 'Đề Nói' })).not.toBeInTheDocument()
  expect(set).toHaveBeenCalledTimes(1)
})

test('bấm nhầm: hỏi lại, chọn "Chưa" thì không gửi; xác nhận thì gửi đúng một lần kèm token', async () => {
  const u = userEvent.setup()
  let current = speaking()
  const finish = vi.fn((_: unknown, init?: RequestInit) => {
    expect(new Headers(init?.headers).get('X-Placement-Token')).toBe('tok')
    current = reading
    return json(200, attempt(reading, result()))
  })
  mockApi({ [ATT]: () => body(current)(), [`${ATT}/speaking`]: speakingSet, [`${ATT}/speaking/finish`]: finish })
  renderAt(PATH)
  await u.click(await screen.findByRole('button', { name: 'Đã thi xong, làm tiếp' }))
  const dialog = screen.getByRole('alertdialog', { name: 'Bạn đã thi Nói xong?' })
  await u.click(within(dialog).getByRole('button', { name: 'Chưa' }))
  expect(finish).not.toHaveBeenCalled()
  await u.click(screen.getByRole('button', { name: 'Đã thi xong, làm tiếp' }))
  await u.dblClick(within(screen.getByRole('alertdialog')).getByRole('button', { name: 'Đã thi xong, làm tiếp' }))
  expect(await screen.findByRole('heading', { name: 'Phần Nghe' })).toHaveFocus()
  expect(finish).toHaveBeenCalledTimes(1)
})

test('hoãn Nói: làm phần khác trước; không còn phần khác thì không có nút', async () => {
  const u = userEvent.setup()
  const deferred = live('READY', 'LISTENING', [], {}, ['LISTENING', 'READING', 'SPEAKING'])
  let current = speaking()
  const defer = vi.fn(() => { current = deferred; return json(200, attempt(deferred)) })
  mockApi({ [ATT]: () => body(current)(), [`${ATT}/speaking`]: speakingSet, [`${ATT}/speaking/defer`]: defer })
  renderAt(PATH)
  await u.click(await screen.findByRole('button', { name: 'Làm phần khác trước' }))
  expect(await screen.findByRole('heading', { name: 'Phần Nghe' })).toBeInTheDocument()
  expect(screen.queryByRole('region', { name: 'Đề Nói' })).not.toBeInTheDocument()
})

test('canDefer false: không có nút hoãn', async () => {
  mockApi({ [ATT]: body(speaking({ canDefer: false })), [`${ATT}/speaking`]: speakingSet })
  renderAt(PATH)
  await screen.findByRole('button', { name: 'Đã thi xong, làm tiếp' })
  expect(screen.queryByRole('button', { name: 'Làm phần khác trước' })).not.toBeInTheDocument()
})

test('hoãn đúng lúc giáo viên đã chấm (409): đọc lại trạng thái', async () => {
  const u = userEvent.setup()
  let current = speaking()
  mockApi({ [ATT]: () => body(current)(), [`${ATT}/speaking`]: speakingSet, [`${ATT}/speaking/defer`]: () => { current = reading; return err(409, 'placement_step_closed') } })
  renderAt(PATH)
  await u.click(await screen.findByRole('button', { name: 'Làm phần khác trước' }))
  expect(await screen.findByRole('heading', { name: 'Phần Nghe' })).toBeInTheDocument()
})

test('xong Nói mà token hết hiệu lực: báo nhập lại mã', async () => {
  const u = userEvent.setup()
  mockApi({ [ATT]: body(speaking()), [`${ATT}/speaking`]: speakingSet, [`${ATT}/speaking/defer`]: () => err(404, 'attempt_not_found') })
  renderAt(PATH)
  await u.click(await screen.findByRole('button', { name: 'Làm phần khác trước' }))
  expect(await screen.findByRole('button', { name: 'Nhập lại mã' })).toBeInTheDocument()
})

test('chờ chấm chưa có band Nói: vào phòng được, đề Nói gập lại, mở mới tải', async () => {
  const u = userEvent.setup()
  const set = vi.fn(speakingSet)
  mockApi({ [ATT]: body(live('GRADING', null, ALL, { speaking: room })), [`${ATT}/speaking`]: set })
  renderAt(PATH)
  expect(await screen.findByRole('link', { name: 'Vào phòng' })).toBeInTheDocument()
  expect(set).not.toHaveBeenCalled()
  const toggle = screen.getByRole('button', { name: 'Xem lại đề Nói' })
  expect(toggle).toHaveAttribute('aria-expanded', 'false')
  await u.click(toggle)
  expect(await screen.findByRole('region', { name: 'Đề Nói' })).toBeInTheDocument()
  expect(screen.getByText('Chưa có điểm')).toBeInTheDocument()
})

test('chấm Nói trước Viết: hiện band Nói, Viết đang chấm, không còn đề và phòng', async () => {
  mockApi({ [ATT]: body(live('GRADING', null, ALL), result({ pendingSkills: ['WRITING'], manualSkills: { SPEAKING: { band: 7, percent: null, level: null, comment: 'Phát âm rõ' } } })) })
  renderAt(PATH)
  expect(await screen.findByText('Band 7.0')).toBeInTheDocument()
  expect(screen.getByText('Phát âm rõ')).toBeInTheDocument()
  expect(screen.getByText('Giáo viên đang chấm bài')).toBeInTheDocument()
  expect(screen.queryByLabelText('Band tổng')).not.toBeInTheDocument()
  expect(screen.queryByRole('button', { name: 'Xem lại đề Nói' })).not.toBeInTheDocument()
  expect(screen.queryByRole('link', { name: 'Vào phòng' })).not.toBeInTheDocument()
})

test('đủ band: band tổng, Viết và Nói, không còn mã', async () => {
  mockApi({ [ATT]: body(live('DONE', null, ALL), result({ overallBand: 6.5, pendingSkills: [], manualSkills: { WRITING: { band: 6.5, percent: null, level: null, comment: null }, SPEAKING: { band: 7, percent: null, level: null, comment: null } } })) })
  renderAt(PATH)
  expect(await screen.findByLabelText('Band tổng')).toBeInTheDocument()
  expect(screen.getByText('Band 7.0')).toBeInTheDocument()
  expect(screen.queryByText('ABCD2345')).not.toBeInTheDocument()
})
