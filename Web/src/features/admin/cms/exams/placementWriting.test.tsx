import { render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { setAccessToken } from '../../../../lib/api'
import { auth, json, renderAt } from '../../../../testUtils'
import { SpeakingEditor } from '../questions/forms/speakingForm'
import { QuestionBody } from '../questions/QuestionBody'
import { emptyDraft, toRequest } from '../questions/draft'
import type { BankView } from '../questions/types'
import { publishBlockers } from './rules'

// FR-ADM-06 (D-262): Viết tự luận trong đề đầu vào IELTS.
const placement = { purpose: 'PLACEMENT', placementKind: 'IELTS', mode: 'EXAM' } as BankView
const q = (id: number, skill: string) => ({ id, type: skill === 'WRITING' || skill === 'SPEAKING' ? skill : 'CHOICE_ONE', prompt: 'p', skill, sortOrder: id })
const bank = { id: 1, topicId: null, lessonId: null, title: 'IELTS 1', status: 'DRAFT', questionCount: 2, timeLimitSec: 1800, writingTimeLimitSec: null, mode: 'EXAM', purpose: 'PLACEMENT', placementKind: 'IELTS' }

beforeEach(() => setAccessToken(null))
afterEach(() => vi.unstubAllGlobals())

test('câu Viết đề đầu vào gửi skill WRITING, không cần chọn; đề khóa không đổi', () => {
  expect(toRequest(emptyDraft('WRITING'), placement).skill).toBe('WRITING')
  expect(toRequest(emptyDraft('WRITING'), { ...placement, purpose: 'COURSE' }).skill).toBeUndefined()
  render(<QuestionBody d={emptyDraft('WRITING')} elements={[]} placement />)
  expect(screen.getByText(/Giáo viên chấm/)).toBeInTheDocument()
})

test('Viết không đòi bảng band', () => {
  expect(publishBlockers(2, true, [q(1, 'READING'), q(2, 'WRITING')], [{ skill: 'READING', minPercent: 0, band: 1 }])).toEqual([])
})

function mock(patches: unknown[], data: object, questions: ReturnType<typeof q>[]) {
  vi.stubGlobal('fetch', async (url: string, init?: RequestInit) => {
    if (url === '/api/auth/refresh') return json(200, { ...auth, user: { ...auth.user, role: 'ADMIN' } })
    if (url === '/api/me/permissions') return json(200, { permissions: ['cms.manage'] })
    if (url === '/api/admin/cms/banks/1') {
      if (init?.method === 'PATCH') {
        patches.push(JSON.parse(String(init.body)))
        return json(200, data)
      }
      return json(200, { bank: data, questions })
    }
    if (url === '/api/admin/cms/placement/band-rules') return json(200, [{ skill: 'READING', minPercent: 0, band: 1 }])
    if (url === '/api/admin/cms/placement/banks/1/band-rules') return json(200, [])
    if (url === '/api/admin/cms/placement/config') return json(200, { maxRetakes: 1 })
    return json(404)
  })
}

test('ô Thời gian Viết gửi giây; bảng xuất bản có kỹ năng Viết', async () => {
  const u = userEvent.setup()
  const patches: unknown[] = []
  mock(patches, bank, [q(1, 'READING'), q(2, 'WRITING')])
  renderAt('/quan-tri/cms/de-thi/1')
  const input = await screen.findByLabelText(/Thời gian Viết/)
  expect(input).toHaveValue(null)
  expect(screen.getByText(/Viết: 1/)).toBeInTheDocument()
  await waitFor(() => expect(screen.getByRole('button', { name: 'Xuất bản' })).toBeEnabled())
  await u.type(input, '45')
  await u.click(within(input.closest('form')!).getByRole('button', { name: 'Lưu' }))
  await waitFor(() => expect(patches).toEqual([{ title: 'IELTS 1', timeLimitSec: 1800, writingTimeLimitSec: 2700 }]))
})

test('đề chỉ có Viết thì không xuất bản được', async () => {
  mock([], { ...bank, questionCount: 1 }, [q(2, 'WRITING')])
  renderAt('/quan-tri/cms/de-thi/1')
  expect(await screen.findByText('Cần ít nhất 1 câu tự chấm.')).toBeInTheDocument()
})

test('đề CEFR không có ô Thời gian Viết', async () => {
  mock([], { ...bank, placementKind: 'CEFR' }, [q(1, 'READING')])
  renderAt('/quan-tri/cms/de-thi/1')
  await screen.findByRole('heading', { name: 'IELTS 1' })
  expect(screen.queryByLabelText(/Thời gian Viết/)).not.toBeInTheDocument()
})

test('đề đầu vào: câu Nói gửi skill SPEAKING, không có biến thể và thời gian nói', () => {
  expect(toRequest(emptyDraft('SPEAKING'), placement).skill).toBe('SPEAKING')
  const draft = emptyDraft('SPEAKING')
  render(<SpeakingEditor draft={draft} patch={() => {}} errors={{}} elements={[]} layout={null} placement />)
  expect(screen.queryByLabelText('Biến thể')).not.toBeInTheDocument()
  expect(screen.queryByLabelText(/Thời gian nói/)).not.toBeInTheDocument()
  expect(screen.getByLabelText('Đề nói')).toBeInTheDocument()
  expect(screen.queryByText(/Cam chấm/)).not.toBeInTheDocument()
})

test('D-263: có Nói không bắt buộc có Viết', async () => {
  mock([], bank, [q(1, 'READING'), q(2, 'SPEAKING')])
  renderAt('/quan-tri/cms/de-thi/1')
  await waitFor(() => expect(screen.getByRole('button', { name: 'Xuất bản' })).toBeEnabled())
  expect(screen.queryByText('Có Nói thì cần thêm câu Viết.')).not.toBeInTheDocument()
})

test('D-263: thời gian từng phần gửi giây, ô trống thì bỏ, có gợi ý mặc định', async () => {
  const u = userEvent.setup()
  const patches: unknown[] = []
  mock(patches, { ...bank, skillTimeLimits: { GRAMMAR: 600 } }, [q(1, 'READING')])
  renderAt('/quan-tri/cms/de-thi/1')
  const listening = await screen.findByLabelText(/Thời gian Nghe/)
  expect(screen.getByLabelText(/Thời gian Ngữ pháp/)).toHaveValue(10)
  for (const hint of ['Để trống = 30.', 'Để trống = 60.']) expect(screen.getAllByText(hint).length).toBeGreaterThan(0)
  expect(screen.getByText(/Thời gian từng phần dùng cho ca thi/)).toBeInTheDocument()
  await u.type(listening, '25')
  await u.clear(screen.getByLabelText(/Thời gian Ngữ pháp/))
  await u.click(within(listening.closest('form')!).getByRole('button', { name: 'Lưu' }))
  await waitFor(() => expect(patches).toEqual([{ title: 'IELTS 1', timeLimitSec: 1800, skillTimeLimits: { LISTENING: 1500 } }]))
})
