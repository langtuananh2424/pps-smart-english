import { render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { setAccessToken } from '../../../../lib/api'
import { auth, json, mockApi } from '../../../../testUtils'
import type { LessonView } from '../api'
import { LessonBanksCard } from '../LessonBanksCard'
import { BankForm } from './BankForm'
import type { BankView } from './types'

const bank = { id: 5, topicId: 2, lessonId: null, title: 'Bộ A', isTrial: true, status: 'DRAFT', questionCount: 0, timeLimitSec: null, mode: 'PRACTICE', purpose: 'COURSE', playbackMode: 'FREE', playLimit: null } as BankView

vi.mock('./BankEditorModal', () => ({ useBankModal: () => ({ open: () => undefined }) }))
beforeEach(() => setAccessToken(null))
afterEach(() => vi.unstubAllGlobals())

// D-260: bộ bài tập đang học thử, giáo viên sửa thì không gửi cờ (máy chủ giữ nguyên).
test.each([[['cms.content'], false], [['cms.content', 'cms.manage'], true]])('quyền %j: ô học thử của bộ bài tập hiện = %s', async (permissions, allowed) => {
  const sent: object[] = []
  const save = (b: unknown) => {
    sent.push(b as object)
    return json(200, bank)
  }
  mockApi({
    '/api/auth/refresh': () => json(200, auth),
    '/api/me/permissions': () => json(200, { permissions }),
    '/api/admin/cms/banks/5': save,
    '/api/admin/cms/topics/2/banks': (b, init) => (init?.method === 'POST' ? save(b) : json(200, [])),
  })
  render(
    <QueryClientProvider client={new QueryClient()}>
      <BankForm bank={bank} onDone={() => undefined} onCancel={() => undefined} />
      <LessonBanksCard lesson={{ id: 7, title: 'Bài 1' } as LessonView} topicId={2} />
    </QueryClientProvider>,
  )
  await userEvent.click(await screen.findByRole('button', { name: 'Tạo bộ bài tập' }))
  await waitFor(() => expect(screen.queryAllByLabelText('Cho học thử')).toHaveLength(allowed ? 2 : 0))
  await userEvent.click(screen.getByRole('button', { name: 'Lưu thuộc tính' }))
  await userEvent.click(screen.getByRole('button', { name: 'Tạo & soạn' }))
  await waitFor(() => expect(sent).toHaveLength(2))
  for (const body of sent) expect('isTrial' in body).toBe(allowed)
})
