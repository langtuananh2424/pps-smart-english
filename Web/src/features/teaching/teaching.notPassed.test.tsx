import { screen } from '@testing-library/react'
import { setAccessToken } from '../../lib/api'
import { auth, json, mockApi, renderAt } from '../../testUtils'
import { asg, detail, row } from './fixtures'

// D-177: bài giao có Video chỉ xong khi có lượt đạt; nộp chưa đạt có trạng thái riêng.
beforeEach(() => setAccessToken('t'))

test('tiến độ nộp bài: lượt chưa đạt hiện "Đã nộp, chưa đạt", khác với "Đã nộp"', async () => {
  const rows = [row({ status: 'SUBMITTED' }), row({ userId: 22, displayName: 'Nga', status: 'NOT_PASSED', attemptId: 92, aiScore: 0, finalScore: 0 })]
  mockApi({
    '/api/auth/refresh': () => json(200, auth), '/api/me/permissions': () => json(200, { permissions: ['class.teach'], roles: ['TEACHER'] }),
    '/api/classes/3': () => json(200, detail),
    '/api/classes/3/assignments': () => json(200, [asg()]),
    '/api/classes/3/assignments/5/progress': () => json(200, rows),
  })
  renderAt('/giang-day/lop/3/bai-giao/5')
  expect(await screen.findByText('Đã nộp, chưa đạt')).toBeInTheDocument()
  expect(screen.getByText('Đã nộp')).toBeInTheDocument()
})
