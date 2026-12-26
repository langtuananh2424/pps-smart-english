import { screen } from '@testing-library/react'
import { setAccessToken } from '../../lib/api'
import { json, mockApi, renderAt } from '../../testUtils'

beforeEach(() => setAccessToken(null))
afterEach(() => vi.unstubAllGlobals())

test('khách mở bài học thử theo bước: màn giới thiệu, không có trình phát video', async () => {
  mockApi({
    '/api/lessons/9': () => json(200, { id: 9, title: 'Hiện tại đơn', type: 'GRAMMAR', durationSec: null, video: null, presentation: 'STEPS', courseId: 1, courseSlug: 'a', courseTitle: 'Khóa', topicId: 2, topicTitle: 'Unit', levelId: 3 }),
    '/api/lessons/9/steps': () => json(200, { lessonId: 9, version: 1, objective: 'Nói về thói quen', estimatedMinutes: 8, completed: false,
      steps: [{ id: 1, type: 'RECAP', version: 1, content: { cards: ['Một'] }, state: { passed: false, questions: {} } }] }),
  })
  renderAt('/bai-giang/9')
  expect(await screen.findByText('Nói về thói quen')).toBeInTheDocument()
  expect(screen.getByRole('button', { name: 'Bắt đầu' })).toBeInTheDocument()
})
