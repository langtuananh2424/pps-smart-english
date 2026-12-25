import { screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { setAccessToken } from '../../../../lib/api'
import { auth, json, mockApi, renderAt } from '../../../../testUtils'

// Tester D-196: hộp thoại cắt ảnh mở trong popup soạn câu (BankEditorModal). Esc phải đóng hộp thoại cắt, không đóng popup.
const course = { id: 7, slug: 'ielts', title: 'IELTS cơ bản', description: null, targetType: null, status: 'DRAFT', sequential: true, lessonCompletePercent: 80, examUnlockPercent: 70, examRetakes: 2, deliveryMode: 'SELF_PACED' }
const lesson = { id: 30, topicId: 20, type: 'VOCABULARY', title: 'Bài 1', durationSec: 120, sortOrder: 0, status: 'DRAFT', videoSource: 'YOUTUBE', videoRef: 'abc', banks: [{ id: 55, title: 'Bộ 55', status: 'DRAFT', mode: 'PRACTICE' }] }
const tree = {
  course,
  levels: [{ level: { id: 10, courseId: 7, code: 'A1', title: 'Sơ cấp', sortOrder: 0, status: 'DRAFT' }, topics: [{ topic: { id: 20, levelId: 10, title: 'Chào hỏi', sortOrder: 0, isFreeTrial: false, skill: 'LISTENING', status: 'DRAFT' }, lessons: [lesson] }] }],
}
const view = { id: 55, topicId: 20, lessonId: 30, title: 'Bộ 55', isTrial: false, status: 'DRAFT', questionCount: 1, timeLimitSec: null, mode: 'PRACTICE', purpose: 'COURSE', playbackMode: 'FREE', playLimit: null }
const imgChoice = '<img src="http://s/7" data-asset-id="7" alt="mèo" data-size="MD" data-pos="center">'
const question = {
  id: 11, bankId: 55, type: 'CHOICE_ONE', prompt: 'Đề', payload: null, answerKey: null,
  choices: [
    { id: 1, label: 'A', content: 'mèo', contentHtml: imgChoice, isCorrect: true, explanation: null },
    { id: 2, label: 'B', content: 'chó', contentHtml: null, isCorrect: false, explanation: null },
  ],
  explanation: null, sortOrder: 0, grammarElementCodes: [], answerVersion: 1, regradeRequired: false, skill: null, instruction: null, media: [], groupId: null,
  promptHtml: null, transcriptExcerpt: null,
}
const routes = () => ({
  '/api/auth/refresh': () => json(200, auth),
  '/api/me/permissions': () => json(200, { permissions: ['cms.content', 'cms.manage'] }),
  '/api/admin/cms/courses/7': () => json(200, tree),
  '/api/admin/cms/lessons/30/glossary': () => json(200, []),
  '/api/admin/cms/topics/20/banks': () => json(200, [view]),
  '/api/admin/cms/banks/55': () => json(200, { bank: view, questions: [question], groups: [], topicLessons: [] }),
  '/api/admin/cms/grammar-elements': () => json(200, []),
})

beforeEach(() => setAccessToken(null))
afterEach(() => vi.unstubAllGlobals())

const openCrop = async () => {
  mockApi(routes())
  renderAt('/quan-tri/cms/khoa-hoc/7')
  await screen.findByText('Bài 1')
  await userEvent.click(screen.getByRole('button', { name: 'Thao tác Bài 1' }))
  await userEvent.click(screen.getByRole('menuitem', { name: 'Sửa' }))
  await userEvent.click(await screen.findByRole('button', { name: 'Soạn câu' }))
  const editor = await screen.findByRole('dialog', { name: 'Soạn câu hỏi' })
  await userEvent.click(await within(editor).findByRole('button', { name: 'Cắt ảnh' }))
  return { editor, crop: screen.getByRole('dialog', { name: 'Cắt ảnh' }) }
}

test('Esc trong hộp thoại cắt ảnh chỉ đóng hộp thoại cắt, popup soạn câu còn nguyên', async () => {
  await openCrop()
  await userEvent.keyboard('{Escape}')

  expect(screen.queryByRole('dialog', { name: 'Cắt ảnh' })).toBeNull()
  expect(screen.getByRole('dialog', { name: 'Soạn câu hỏi' })).toBeInTheDocument()
  expect(screen.queryByRole('alertdialog')).toBeNull()
})

test('Esc khi popup soạn câu đã có thay đổi: chỉ đóng hộp thoại cắt, không hỏi Bỏ thay đổi', async () => {
  const { editor } = await openCrop()
  await userEvent.keyboard('{Escape}')
  await userEvent.type(within(editor).getByLabelText('Mô tả ảnh lựa chọn 1'), ' đen')
  await userEvent.click(within(editor).getByRole('button', { name: 'Cắt ảnh' }))
  await userEvent.keyboard('{Escape}')
  expect(screen.queryByRole('dialog', { name: 'Cắt ảnh' })).toBeNull()
  expect(screen.queryByRole('alertdialog')).toBeNull()
  expect(within(editor).getByRole('button', { name: 'Cắt ảnh' })).toHaveFocus()
  // Esc tiếp theo (không còn hộp thoại con) vẫn đi đường cũ: hỏi bỏ thay đổi
  await userEvent.keyboard('{Escape}')
  expect(await screen.findByRole('alertdialog')).toBeInTheDocument()
})

test('Tab quay vòng trong hộp thoại cắt ảnh, không lọt ra popup soạn câu', async () => {
  const { crop } = await openCrop()
  const cancel = within(crop).getByRole('button', { name: 'Hủy' })
  const cut = within(crop).getByRole('button', { name: 'Cắt' })
  cut.focus()
  await userEvent.tab()
  expect(crop).toContainElement(document.activeElement as HTMLElement)
  cancel.focus()
  await userEvent.tab({ shift: true })
  expect(crop).toContainElement(document.activeElement as HTMLElement)
  for (let i = 0; i < 5; i++) {
    await userEvent.tab()
    expect(crop).toContainElement(document.activeElement as HTMLElement)
  }
})

test('tiêu điểm rơi ra body (vd nút Cắt bị vô hiệu khi đang tải) thì Esc vẫn chỉ đóng hộp thoại cắt', async () => {
  await openCrop()
  ;(document.activeElement as HTMLElement | null)?.blur()
  expect(document.activeElement).toBe(document.body)
  await userEvent.keyboard('{Escape}')
  expect(screen.queryByRole('dialog', { name: 'Cắt ảnh' })).toBeNull()
  expect(screen.getByRole('dialog', { name: 'Soạn câu hỏi' })).toBeInTheDocument()
})
