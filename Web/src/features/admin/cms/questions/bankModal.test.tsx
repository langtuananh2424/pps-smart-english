import { screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { setAccessToken } from '../../../../lib/api'
import { auth, json, mockApi, renderAt } from '../../../../testUtils'

// FR-ADM-02, FR-ADM-06 (D-194): popup soạn câu hỏi mở từ bài giảng và đề thi.
const course = { id: 7, slug: 'ielts', title: 'IELTS cơ bản', description: null, targetType: null, status: 'DRAFT', sequential: true, lessonCompletePercent: 80, examUnlockPercent: 70, examRetakes: 2, deliveryMode: 'SELF_PACED' }
const lesson = { id: 30, topicId: 20, type: 'VOCABULARY', title: 'Bài 1', durationSec: 120, sortOrder: 0, status: 'DRAFT', videoSource: 'YOUTUBE', videoRef: 'abc', banks: [{ id: 55, title: 'Bộ 55', status: 'DRAFT', mode: 'PRACTICE' }] }
const tree = {
  course,
  levels: [{ level: { id: 10, courseId: 7, code: 'A1', title: 'Sơ cấp', sortOrder: 0, status: 'DRAFT' }, topics: [{ topic: { id: 20, levelId: 10, title: 'Chào hỏi', sortOrder: 0, isFreeTrial: false, skill: 'LISTENING', status: 'DRAFT' }, lessons: [lesson] }] }],
}
const view = (over: object = {}) => ({ id: 55, topicId: 20, lessonId: 30, title: 'Bộ 55', isTrial: false, status: 'DRAFT', questionCount: 0, timeLimitSec: null, mode: 'PRACTICE', purpose: 'COURSE', playbackMode: 'FREE', playLimit: null, ...over })
const detail = (over: object = {}) => ({ bank: view(over), questions: [], groups: [], topicLessons: [] })

const routes = () => ({
  '/api/auth/refresh': () => json(200, auth),
  '/api/me/permissions': () => json(200, { permissions: ['cms.content', 'cms.manage'] }),
  '/api/admin/cms/courses/7': () => json(200, tree),
  '/api/admin/cms/lessons/30/glossary': () => json(200, []),
  '/api/admin/cms/topics/20/banks': () => json(200, [view()]),
  '/api/admin/cms/banks/55': () => json(200, detail()),
  '/api/admin/cms/grammar-elements': () => json(200, []),
})

beforeEach(() => setAccessToken(null))
afterEach(() => vi.unstubAllGlobals())

const openFromTree = async () => {
  const router = renderAt('/quan-tri/cms/khoa-hoc/7')
  await screen.findByText('Bài 1')
  await userEvent.click(screen.getByRole('button', { name: 'Thao tác Bài 1' }))
  await userEvent.click(screen.getByRole('menuitem', { name: 'Sửa' }))
  await userEvent.click(await screen.findByRole('button', { name: 'Soạn câu' }))
  return router
}

describe('popup soạn câu hỏi', () => {
  test('mở từ thẻ bài tập: URL có bo, đóng thì mất bo', async () => {
    mockApi(routes())
    const router = await openFromTree()
    const dialog = await screen.findByRole('dialog', { name: 'Soạn câu hỏi' })
    expect(router.state.location.search).toBe('?bo=55')
    expect(await within(dialog).findByRole('link', { name: 'Nhập hàng loạt' })).toBeInTheDocument()
    expect(within(dialog).queryByRole('button', { name: 'Quay lại' })).toBeNull()

    await userEvent.click(within(dialog).getByRole('button', { name: 'Đóng' }))
    await waitFor(() => expect(screen.queryByRole('dialog', { name: 'Soạn câu hỏi' })).toBeNull())
    expect(router.state.location.search).toBe('')
  })

  test('Tab không thoát khỏi popup: cuối quay về nút Đóng, Shift+Tab từ Đóng về cuối', async () => {
    mockApi(routes())
    await openFromTree()
    const dialog = await screen.findByRole('dialog', { name: 'Soạn câu hỏi' })
    await within(dialog).findByRole('link', { name: 'Nhập hàng loạt' })
    const close = within(dialog).getByRole('button', { name: 'Đóng' })
    const focusables = dialog.querySelectorAll<HTMLElement>('button:not([disabled]), a[href], input:not([disabled]), select:not([disabled]), textarea:not([disabled])')
    const last = focusables[focusables.length - 1]
    last.focus()
    await userEvent.tab()
    expect(close).toHaveFocus()
    await userEvent.tab({ shift: true })
    expect(last).toHaveFocus()
  })

  test('Esc đóng dropdown trước popup soạn câu, popup bài giảng còn', async () => {
    mockApi(routes())
    const router = await openFromTree()
    const dialog = await screen.findByRole('dialog', { name: 'Soạn câu hỏi' })
    await userEvent.click(await within(dialog).findByRole('button', { name: '+ Thêm câu' }))
    const select = within(dialog).getByRole('combobox', { name: 'Dạng câu' })
    await userEvent.click(select)
    expect(within(dialog).getByRole('listbox', { name: 'Dạng câu' })).toBeInTheDocument()

    await userEvent.keyboard('{Escape}')
    expect(within(dialog).queryByRole('listbox')).not.toBeInTheDocument()
    expect(select).toHaveFocus()
    expect(router.state.location.search).toBe('?bo=55')

    await userEvent.keyboard('{Escape}')
    await waitFor(() => expect(screen.queryByRole('dialog', { name: 'Soạn câu hỏi' })).toBeNull())
    expect(screen.getByRole('dialog', { name: 'Chỉnh sửa bài giảng' })).toBeInTheDocument()
    expect(router.state.location.search).toBe('')
  })

  test('có thay đổi chưa lưu thì hỏi: Ở lại giữ popup, Bỏ thay đổi đóng', async () => {
    mockApi(routes())
    await openFromTree()
    const dialog = await screen.findByRole('dialog', { name: 'Soạn câu hỏi' })
    await userEvent.type(await within(dialog).findByLabelText(/Hướng dẫn/), 'abc')

    await userEvent.keyboard('{Escape}')
    const alert = await screen.findByRole('alertdialog')
    expect(within(alert).getByText('Bỏ thay đổi chưa lưu?')).toBeInTheDocument()
    await userEvent.click(within(alert).getByRole('button', { name: 'Ở lại' }))
    expect(screen.queryByRole('alertdialog')).toBeNull()
    expect(screen.getByRole('dialog', { name: 'Soạn câu hỏi' })).toBeInTheDocument()

    await userEvent.click(within(dialog).getByRole('button', { name: 'Đóng' }))
    await userEvent.click(await screen.findByRole('button', { name: 'Bỏ thay đổi' }))
    await waitFor(() => expect(screen.queryByRole('dialog', { name: 'Soạn câu hỏi' })).toBeNull())
  })

  test('menu ⋯ của bộ có Ngừng xuất bản/Xuất bản và Gỡ khỏi bài', async () => {
    mockApi(routes())
    renderAt('/quan-tri/cms/khoa-hoc/7')
    await screen.findByText('Bài 1')
    await userEvent.click(screen.getByRole('button', { name: 'Thao tác Bài 1' }))
    await userEvent.click(screen.getByRole('menuitem', { name: 'Sửa' }))
    await userEvent.click(await screen.findByRole('button', { name: 'Thao tác Bộ 55' }))
    expect(screen.getByRole('menuitem', { name: 'Xuất bản' })).toBeInTheDocument()
    expect(screen.getByRole('menuitem', { name: 'Gỡ khỏi bài' })).toBeInTheDocument()
  })

  test('trang đề thi: ?soan=1 mở popup cho chính đề này', async () => {
    mockApi({
      ...routes(),
      '/api/admin/cms/banks/9': () => json(200, detail({ id: 9, title: 'Đề 9', mode: 'EXAM', purpose: 'PLACEMENT', topicId: null, lessonId: null })),
      '/api/admin/cms/placement/config': () => json(200, { maxRetakes: null }),
    })
    const router = renderAt('/quan-tri/cms/de-thi/9?soan=1')
    expect(await screen.findByRole('dialog', { name: 'Soạn câu hỏi' })).toBeInTheDocument()
    await userEvent.click(await screen.findByRole('button', { name: 'Đóng' }))
    await waitFor(() => expect(screen.queryByRole('dialog', { name: 'Soạn câu hỏi' })).toBeNull())
    expect(router.state.location.search).toBe('')
  })
})
