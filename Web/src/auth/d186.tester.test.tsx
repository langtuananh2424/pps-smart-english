import { screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { canVisitNext, staffHomePath } from '../features/admin/menu'
import { setAccessToken } from '../lib/api'
import { auth, json, mockApi, renderAt } from '../testUtils'
import { safeNext } from './guards'

// Tester đợt D-186 (#110): chọn khu theo quyền, chống open redirect, không lộ quyền của phiên trước.
beforeEach(() => setAccessToken(null))
afterEach(() => vi.unstubAllGlobals())

const perms = (list: string[]) => () => json(200, { permissions: list })

describe('safeNext chỉ nhận đường dẫn nội bộ', () => {
  test.each(['//evil.com', 'https://evil.com', 'javascript:alert(1)', '', null])('%s -> /', (v) => {
    expect(safeNext(v as string | null)).toBe('/')
  })
  // Trình duyệt coi "\\" như "/" nên "/\\evil.com" là URL khác origin.
  test.each(['/\\evil.com', '/\\/evil.com', '/\t/evil.com'])('%s không được coi là nội bộ', (v) => {
    expect(new URL(safeNext(v), 'https://app.local').origin).toBe('https://app.local')
  })
})

describe('canVisitNext và staffHomePath', () => {
  const S = (...p: string[]) => new Set(p)
  test('học viên không vào được khu nhân sự qua next', () => {
    expect(canVisitNext('/quan-tri/vai-tro', S('learn.access'), true)).toBe(false)
    expect(canVisitNext('/giao-vu', S('learn.access'), true)).toBe(false)
    expect(canVisitNext('/giang-day', S('learn.access'), true)).toBe(false)
    expect(canVisitNext('/bai-tap', S('learn.access'), true)).toBe(true)
  })
  test('giáo viên không có learn.access không vào khu Học viên qua next', () => {
    expect(canVisitNext('/bai-tap', S('class.teach'), false)).toBe(false)
    expect(canVisitNext('/', S('class.teach'), false)).toBe(false)
    expect(canVisitNext('/giang-day/lich', S('class.teach'), false)).toBe(true)
    expect(staffHomePath(S('class.teach', 'student.view'))).toBe('/giang-day')
  })
})

describe('PublicOnly chọn đích theo quyền', () => {
  test('giáo viên đã đăng nhập mở /dang-nhap?next=/bai-tap thì về /giang-day', async () => {
    mockApi({ '/api/auth/refresh': () => json(200, auth), '/api/me/permissions': perms(['class.teach']), '/api/teaching/classes': () => json(200, []) })
    const router = renderAt('/dang-nhap?next=%2Fbai-tap')
    await waitFor(() => expect(router.state.location.pathname).toBe('/giang-day'))
  })

  test('học viên mở /dang-nhap?next=//evil.com thì ở lại trong app', async () => {
    mockApi({ '/api/auth/refresh': () => json(200, auth), '/api/me/permissions': perms(['learn.access']), '/api/me/courses': () => json(200, []) })
    const router = renderAt('/dang-nhap?next=%2F%2Fevil.com')
    await waitFor(() => expect(router.state.location.pathname).toBe('/'))
  })

  test('lỗi tải quyền không kẹt màn Đang tải', async () => {
    mockApi({ '/api/auth/refresh': () => json(200, auth), '/api/me/permissions': () => json(500) })
    const router = renderAt('/dang-nhap?next=%2Fho-so')
    await waitFor(() => expect(router.state.location.pathname).not.toBe('/dang-nhap'), { timeout: 4000 })
  })
})

describe('tài khoản bị thu hồi learn.access và không có quyền nhân sự', () => {
  // staffHomePath trả "/" nên AppShell chuyển về chính nó: trang trắng hoặc vòng lặp. Cần một trang báo không có quyền.
  test('vào / thấy trang báo không có quyền, không treo trang trắng', async () => {
    mockApi({ '/api/auth/refresh': () => json(200, auth), '/api/me/permissions': perms([]) })
    renderAt('/')
    expect(await screen.findByRole('heading', { name: 'Không có quyền truy cập' }, { timeout: 3000 })).toBeInTheDocument()
  })
})

describe('đổi người dùng không lộ quyền của phiên trước', () => {
  test('admin đăng xuất, học viên đăng nhập: không còn nút sang Quản trị', async () => {
    let who: 'admin' | 'student' = 'admin'
    mockApi({
      '/api/auth/refresh': () => json(200, auth),
      '/api/auth/logout': () => json(204),
      '/api/auth/login': () => {
        who = 'student'
        return json(200, auth)
      },
      '/api/me/permissions': () =>
        json(200, { permissions: who === 'admin' ? ['rbac.manage', 'cms.content', 'learn.access'] : ['learn.access'] }),
      '/api/me': () => json(200, { id: 1, displayName: 'Lan' }),
      '/api/me/courses': () => json(200, []),
    })
    const router = renderAt('/ho-so')
    expect(await screen.findByRole('link', { name: 'Đổi sang giao diện Quản trị' })).toBeInTheDocument()
    const user = userEvent.setup()
    await user.click(screen.getAllByRole('button', { name: 'Đăng xuất' })[0])
    await waitFor(() => expect(router.state.location.pathname).toBe('/dang-nhap'))

    await user.type(await screen.findByLabelText('Tên đăng nhập hoặc email', {}, { timeout: 4000 }), 'hv@example.com')
    await user.type(screen.getByLabelText('Mật khẩu'), 'Password123!')
    await user.click(screen.getByRole('button', { name: 'Đăng nhập' }))
    await waitFor(() => expect(router.state.location.pathname).toBe('/'))
    await router.navigate('/ho-so')
    await screen.findByRole('navigation', { name: 'Điều hướng chính' })
    expect(screen.queryByRole('link', { name: /Đổi sang giao diện/ })).toBeNull()
  })
})
