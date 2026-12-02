import { screen } from '@testing-library/react'
import { setAccessToken } from '../../lib/api'
import { auth, json, mockApi, renderAt } from '../../testUtils'
import { asg, detail, row } from './fixtures'

// D-177: số "đã nộp" chỉ đếm người đã xong; người nộp chưa đạt hiện riêng cho giáo viên.
beforeEach(() => setAccessToken('t'))

test('danh sách bài giao của lớp: hiện số chưa đạt khi lớn hơn 0', async () => {
  mockApi({ '/api/auth/refresh': () => json(200, auth), '/api/me/permissions': () => json(200, { permissions: ['class.teach'], roles: ['TEACHER'] }), '/api/classes/3': () => json(200, detail),
    '/api/classes/3/assignments': () => json(200, [asg({ submitted: 3, notPassed: 2 }), asg({ id: 6, bankTitle: 'Bộ khác', submitted: 1, notPassed: 0 })]) })
  renderAt('/giang-day/lop/3/bai-giao')
  expect(await screen.findByText('2 chưa đạt')).toBeInTheDocument()
  expect(screen.getAllByText(/chưa đạt/)).toHaveLength(1)
})

test('tiến độ nộp bài: lượt nộp trễ chưa đạt có nhãn riêng', async () => {
  mockApi({ '/api/auth/refresh': () => json(200, auth), '/api/me/permissions': () => json(200, { permissions: ['class.teach'], roles: ['TEACHER'] }), '/api/classes/3': () => json(200, detail), '/api/classes/3/assignments': () => json(200, [asg()]),
    '/api/classes/3/assignments/5/progress': () => json(200, [row({ status: 'LATE_NOT_PASSED' })]) })
  renderAt('/giang-day/lop/3/bai-giao/5')
  expect(await screen.findByText('Nộp trễ, chưa đạt')).toBeInTheDocument()
})
