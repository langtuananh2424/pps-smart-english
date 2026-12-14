import { QueryClientProvider } from '@tanstack/react-query'
import { render, screen } from '@testing-library/react'
import { setAccessToken } from '../../lib/api'
import { makeQueryClient } from '../../lib/queryClient'
import { json, mockApi } from '../../testUtils'
import { LessonXp } from './LessonXp'

const mount = (justFinished: boolean) =>
  render(<QueryClientProvider client={makeQueryClient()}><LessonXp lessonId={7} justFinished={justFinished} /></QueryClientProvider>)

beforeEach(() => setAccessToken('t'))
afterEach(() => vi.unstubAllGlobals())

// HV-GAME-01: xem xong bài giảng thì báo +XP vừa nhận.
test('vừa xem xong và đã được cộng thì báo +XP', async () => {
  mockApi({ '/api/me/xp/lessons/7': () => json(200, { xp: 5 }) })
  mount(true)
  expect(await screen.findByRole('status')).toHaveTextContent('+5 XP · Hoàn thành bài giảng')
})

test('bài đã xem xong từ trước thì không hỏi và không báo lại', async () => {
  const calls = mockApi({ '/api/me/xp/lessons/7': () => json(200, { xp: 5 }) })
  mount(false)
  await new Promise((r) => setTimeout(r, 50))
  expect(screen.queryByRole('status')).not.toBeInTheDocument()
  expect(calls).not.toContain('/api/me/xp/lessons/7')
})

test('máy chủ chưa cộng kịp thì hỏi lại và hiện khi có', async () => {
  let n = 0
  mockApi({ '/api/me/xp/lessons/7': () => json(200, { xp: n++ === 0 ? 0 : 5 }) })
  mount(true)
  expect(await screen.findByRole('status', {}, { timeout: 4000 })).toHaveTextContent('+5 XP')
})
