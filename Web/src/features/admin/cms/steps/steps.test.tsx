import { screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { setAccessToken } from '../../../../lib/api'
import { auth, json, renderAt } from '../../../../testUtils'
import * as upload from '../questions/upload'

const course = { id: 7, slug: 'ielts', title: 'IELTS', status: 'DRAFT', sequential: true, ielts: false, deliveryMode: 'SELF_PACED' }
const lesson = { id: 30, topicId: 20, type: 'GRAMMAR', title: 'Bài bước', durationSec: null, sortOrder: 0, status: 'DRAFT', presentation: 'STEPS', estimatedMinutes: 10, learningObjective: 'Hiểu thì' }
const tree = { course, levels: [{ level: { id: 10, courseId: 7, code: 'A1', title: 'Sơ cấp', status: 'DRAFT' }, topics: [{ topic: { id: 20, levelId: 10, title: 'Chào hỏi', status: 'DRAFT' }, lessons: [lesson] }] }] }
const saved = { version: 1, audioUrls: {}, steps: [{ id: 1, type: 'RECAP', content: { cards: ['Một'] }, complete: true }] }

function mock() {
  const puts: { version: number; steps: { id?: number; type: string }[] }[] = []
  vi.stubGlobal('fetch', async (url: string, init?: RequestInit) => {
    if (url === '/api/auth/refresh') return json(200, auth)
    if (url === '/api/me/permissions') return json(200, { permissions: ['cms.content'] })
    if (url === '/api/admin/cms/courses/7') return json(200, tree)
    if (url === '/api/admin/cms/lessons/30/steps') {
      if (init?.method !== 'PUT') return json(200, saved)
      puts.push(JSON.parse(String(init.body)))
      return json(409, { error: { code: 'lesson_steps_conflict', message: 'Người khác vừa sửa các bước.' } })
    }
    return json(404)
  })
  return puts
}

beforeEach(() => setAccessToken(null))
afterEach(() => {
  vi.unstubAllGlobals()
  vi.restoreAllMocks()
})

test('CMS: thêm, sắp thứ tự, xem trước và lưu; 409 thì mời tải lại', async () => {
  const puts = mock()
  renderAt('/quan-tri/cms/khoa-hoc/7/bai-giang/30')
  await screen.findByRole('button', { name: /1\. Ghi nhớ/ })
  expect(screen.queryByText('Video & phụ đề')).not.toBeInTheDocument()
  await userEvent.selectOptions(screen.getByLabelText('Loại bước'), 'REAL_USE')
  await userEvent.click(screen.getByRole('button', { name: 'Thêm bước' }))
  await userEvent.type(screen.getByLabelText('Câu hỏi'), 'Bạn ở đâu?')
  await userEvent.click(screen.getByRole('button', { name: 'Đưa bước 2 lên' }))
  await userEvent.click(screen.getByRole('button', { name: 'Xem trước' }))
  await userEvent.click(screen.getByRole('button', { name: 'Bắt đầu' }))
  expect(screen.getByRole('textbox', { name: 'Bạn ở đâu?' })).toBeInTheDocument()
  await userEvent.click(screen.getByRole('button', { name: 'Lưu các bước' }))
  await waitFor(() => expect(puts).toHaveLength(1))
  expect(puts[0].version).toBe(1)
  expect(puts[0].steps.map((s) => s.type)).toEqual(['REAL_USE', 'RECAP'])
  expect(await screen.findByRole('button', { name: 'Tải lại các bước' })).toBeInTheDocument()
})

test('CMS: đang tải âm thanh thì khóa ô soạn, tải xong giữ chữ đã gõ', async () => {
  mock()
  let done!: (a: upload.UploadedAudio) => void
  vi.spyOn(upload, 'uploadAudio').mockReturnValue(new Promise((r) => { done = r }))
  renderAt('/quan-tri/cms/khoa-hoc/7/bai-giang/30')
  await screen.findByRole('button', { name: /1\. Ghi nhớ/ })
  await userEvent.selectOptions(screen.getByLabelText('Loại bước'), 'REAL_USE')
  await userEvent.click(screen.getByRole('button', { name: 'Thêm bước' }))
  await userEvent.type(screen.getByLabelText('Câu hỏi'), 'Bạn ở đâu?')
  await userEvent.upload(screen.getByLabelText('Âm thanh (nếu có)'), new File(['x'], 'a.mp3', { type: 'audio/mpeg' }))
  expect(screen.getByLabelText('Câu hỏi')).toBeDisabled()
  expect(screen.getByRole('button', { name: 'Lưu các bước' })).toBeDisabled()
  done({ id: 5 } as upload.UploadedAudio)
  await screen.findByText('Âm thanh M5')
  expect(screen.getByLabelText('Câu hỏi')).toBeEnabled()
  expect(screen.getByLabelText('Câu hỏi')).toHaveValue('Bạn ở đâu?')
})
