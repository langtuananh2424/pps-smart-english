import { fireEvent, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { setAccessToken } from '../../lib/api'
import { auth, json, mockApi, renderAt } from '../../testUtils'
import { asg, board, detail, tree } from './fixtures'

const err = (status: number, code: string, message: string, details?: unknown) => json(status, { error: { code, message, details } })
const base = {
  '/api/auth/refresh': () => json(200, auth), '/api/me/permissions': () => json(200, { permissions: ['class.teach'], roles: ['TEACHER'] }),
  '/api/classes/3': () => json(200, detail),
  '/api/classes/3/assignable': () => json(200, tree),
  '/api/classes/3/progress': () => json(200, board),
  '/api/classes/3/assignments': () => json(200, [asg()]),
  '/api/classes/3/assignments/5/progress': () => json(200, []),
}

beforeEach(() => setAccessToken('t'))
afterEach(() => vi.unstubAllGlobals())

async function throughSteps(user: ReturnType<typeof userEvent.setup>, bank = 'Bộ Unit 1') {
  await user.click(await screen.findByRole('radio', { name: new RegExp(bank) }))
  await user.click(screen.getByRole('button', { name: 'Tiếp tục' }))
  fireEvent.change(await screen.findByLabelText('Hạn nộp (ngày)'), { target: { value: '2099-01-05' } })
  fireEvent.change(screen.getByLabelText('Hạn nộp (giờ)'), { target: { value: '18:30' } })
}

describe('giao bài 3 bước (FR-ASG-01)', () => {
  test('thành công: POST đúng body rồi sang chi tiết bài vừa giao', async () => {
    let body: any
    mockApi({ ...base, '/api/classes/3/assignments': (b, i) => (i?.method === 'POST' ? ((body = b), json(201, asg())) : json(200, [asg()])) })
    const user = userEvent.setup()
    renderAt('/giang-day/lop/3/giao-bai')
    await throughSteps(user)
    await user.click(screen.getByRole('radio', { name: 'Thi' }))
    await user.click(screen.getByRole('button', { name: 'Xem lại' }))
    expect(await screen.findByText('Chỉ bài được giao sẽ mở cho người nhận.')).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Giao bài' }))
    expect(await screen.findByRole('heading', { name: 'Bộ Unit 1' })).toBeInTheDocument()
    expect(body).toMatchObject({ bankId: 41, studentIds: [], mode: 'EXAM' })
    expect(body.dueAt).toBe(new Date('2099-01-05T18:30').toISOString())
  })

  test('câu Viết: không có chế độ, gửi questionId; tìm theo tên lọc danh sách', async () => {
    let body: any
    mockApi({ ...base, '/api/classes/3/assignments': (b, i) => (i?.method === 'POST' ? ((body = b), json(201, asg())) : json(200, [asg()])) })
    const user = userEvent.setup()
    renderAt('/giang-day/lop/3/giao-bai')
    await user.type(await screen.findByLabelText('Tên bài'), 'thư')
    expect(screen.queryByRole('radio', { name: /Bộ Unit 1/ })).not.toBeInTheDocument()
    await user.click(screen.getByRole('radio', { name: /Viết thư/ }))
    await user.click(screen.getByRole('button', { name: 'Tiếp tục' }))
    expect(screen.queryByRole('radio', { name: 'Thi' })).not.toBeInTheDocument()
    await user.click(screen.getByRole('radio', { name: 'Chọn học viên' }))
    expect(screen.queryByLabelText('Bình đã rời')).not.toBeInTheDocument() // chỉ học viên ACTIVE
    await user.click(screen.getByLabelText('Nga'))
    fireEvent.change(screen.getByLabelText('Hạn nộp (ngày)'), { target: { value: '2099-01-05' } })
    await user.click(screen.getByRole('button', { name: 'Xem lại' }))
    await user.click(screen.getByRole('button', { name: 'Giao bài' }))
    await waitFor(() => expect(body).toMatchObject({ questionId: 77, studentIds: [22] }))
    expect(body.mode).toBeUndefined()
  })

  test('409 assignment_duplicate: màn Chưa thể giao bài, Chỉnh sửa về bước chọn bài', async () => {
    mockApi({ ...base, '/api/classes/3/assignments': (_b, i) => (i?.method === 'POST' ? err(409, 'assignment_duplicate', 'Bài này đã được giao cho lớp') : json(200, [])) })
    const user = userEvent.setup()
    renderAt('/giang-day/lop/3/giao-bai')
    await throughSteps(user)
    await user.click(screen.getByRole('button', { name: 'Xem lại' }))
    await user.click(screen.getByRole('button', { name: 'Giao bài' }))
    expect(await screen.findByRole('heading', { name: 'Chưa thể giao bài' })).toBeInTheDocument()
    expect(screen.getByText('Bài này đã được giao cho lớp')).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Chỉnh sửa' }))
    expect(await screen.findByText(/Bước 1\/3/)).toBeInTheDocument()
  })

  test('400 hạn nộp trong quá khứ: hiện lỗi, Chỉnh sửa về bước hạn nộp', async () => {
    mockApi({ ...base, '/api/classes/3/assignments': (_b, i) => (i?.method === 'POST' ? err(400, 'validation_error', 'Dữ liệu không hợp lệ', { dueAt: 'Hạn nộp phải ở tương lai' }) : json(200, [])) })
    const user = userEvent.setup()
    renderAt('/giang-day/lop/3/giao-bai')
    await throughSteps(user)
    await user.click(screen.getByRole('button', { name: 'Xem lại' }))
    await user.click(screen.getByRole('button', { name: 'Giao bài' }))
    expect(await screen.findByText('Hạn nộp phải ở tương lai')).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Chỉnh sửa' }))
    expect(await screen.findByLabelText('Hạn nộp (ngày)')).toBeInTheDocument()
  })
})

describe('ngưỡng đạt khi giao bài Luyện ép (FR-EX-10)', () => {
  const forcedTree = { ...tree, topics: [{ ...tree.topics[0], banks: [...tree.topics[0].banks, { bankId: 42, title: 'Bộ Luyện ép', kind: 'PRACTICE', questionCount: 20, forced: true }, { bankId: 43, title: 'Bộ Luyện ép 2', kind: 'PRACTICE', questionCount: 5, forced: true }] }, tree.topics[1]] }
  const parts = [{ groupId: 4, title: 'Part 1', questionCount: 10, passPct: 80 }, { groupId: 5, title: null, questionCount: 10, passPct: null }]
  const rule = (over = {}) => ({ thresholdMode: 'PART', passPctTotal: 70, parts, playLimit: 3, hintEveryN: 3, wrongThreshold: 3, maxPlayLimit: 10, maxHintEveryN: 20, maxWrongThreshold: 20, hasAudio: true, ...over })
  const wire = (post: (b: any) => void, rules: Record<string, object> = { 42: rule() }) => {
    const calls = mockApi({
      ...base,
      '/api/classes/3/assignable': () => json(200, forcedTree),
      ...Object.fromEntries(Object.entries(rules).map(([id, r]) => [`/api/classes/3/assignable/banks/${id}/forced-rule`, () => json(200, r)])),
      '/api/classes/3/assignments': (b, i) => (i?.method === 'POST' ? (post(b), json(201, asg())) : json(200, [asg()])),
    })
    return calls
  }

  test('bộ thường không hiện khối ngưỡng, không gọi endpoint, không gửi forcedListening', async () => {
    let body: any
    const calls = wire((b) => (body = b))
    const user = userEvent.setup()
    renderAt('/giang-day/lop/3/giao-bai')
    await throughSteps(user)
    expect(screen.queryByRole('group', { name: 'Ngưỡng đạt' })).not.toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Xem lại' }))
    await user.click(screen.getByRole('button', { name: 'Giao bài' }))
    await waitFor(() => expect(body).toBeDefined())
    expect(body.forcedListening).toBeUndefined()
    expect(calls.some((c) => c.includes('forced-rule'))).toBe(false)
  })

  test('điền sẵn theo luật bộ, để trống một phần, gửi groupThresholds; bước 3 có dòng Ngưỡng đạt', async () => {
    let body: any
    wire((b) => (body = b))
    const user = userEvent.setup()
    renderAt('/giang-day/lop/3/giao-bai')
    await throughSteps(user, '^Bộ Luyện ép (?!2)')
    expect(await screen.findByRole('radio', { name: 'Từng phần' })).toBeChecked()
    expect(screen.getByLabelText(/Part 1 \(10 câu\)/)).toHaveValue('80')
    expect(screen.getByLabelText(/Phần 2 \(10 câu\)/)).toHaveValue('')
    await user.click(screen.getByRole('button', { name: 'Xem lại' }))
    expect(screen.getByText('Part 1: 80%')).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Giao bài' }))
    await waitFor(() => expect(body).toBeDefined())
    expect(body.forcedListening).toEqual({ groupThresholds: [{ groupId: 4, passPct: 80 }], playLimit: 3, hintEveryN: 3, wrongThreshold: 3 })
  })

  test('Cả bài gửi passPctTotal; chuyển sang Từng phần khi mọi ô trống thì điền sẵn passPctTotal', async () => {
    let body: any
    wire((b) => (body = b), { 42: rule({ thresholdMode: 'TOTAL', parts: parts.map((p) => ({ ...p, passPct: null })) }) })
    const user = userEvent.setup()
    renderAt('/giang-day/lop/3/giao-bai')
    await throughSteps(user, '^Bộ Luyện ép (?!2)')
    const total = await screen.findByLabelText('Ngưỡng đạt cả bài (%)')
    expect(total).toHaveValue('70')
    await user.click(screen.getByRole('radio', { name: 'Từng phần' }))
    expect(screen.getByLabelText(/Part 1/)).toHaveValue('70')
    await user.click(screen.getByRole('radio', { name: 'Cả bài' }))
    await user.clear(screen.getByLabelText('Ngưỡng đạt cả bài (%)'))
    await user.type(screen.getByLabelText('Ngưỡng đạt cả bài (%)'), '85')
    await user.click(screen.getByRole('button', { name: 'Xem lại' }))
    await user.click(screen.getByRole('button', { name: 'Giao bài' }))
    await waitFor(() => expect(body).toBeDefined())
    expect(body.forcedListening).toEqual({ passPctTotal: 85, playLimit: 3, hintEveryN: 3, wrongThreshold: 3 })
  })

  test.each(['0', '101', '7.5', 'abc'])('giá trị %s bị chặn, có thông báo tại ô', async (v) => {
    wire(() => {}, { 42: rule({ thresholdMode: 'TOTAL' }) })
    const user = userEvent.setup()
    renderAt('/giang-day/lop/3/giao-bai')
    await throughSteps(user, '^Bộ Luyện ép (?!2)')
    const total = await screen.findByLabelText('Ngưỡng đạt cả bài (%)')
    await user.clear(total)
    await user.type(total, v)
    expect(screen.getByText('Nhập số nguyên từ 1 đến 100')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Xem lại' })).toBeDisabled()
  })

  test('từng phần mà mọi ô trống thì không qua được bước 3', async () => {
    wire(() => {}, { 42: rule({ parts: parts.map((p) => ({ ...p, passPct: null })) }) })
    const user = userEvent.setup()
    renderAt('/giang-day/lop/3/giao-bai')
    await throughSteps(user, '^Bộ Luyện ép (?!2)')
    await screen.findByRole('radio', { name: 'Từng phần' })
    await user.click(screen.getByRole('radio', { name: 'Từng phần' }))
    await user.clear(screen.getByLabelText(/Part 1/))
    await user.clear(screen.getByLabelText(/Phần 2/))
    expect(screen.getByText('Cần ít nhất một phần có ngưỡng')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Xem lại' })).toBeDisabled()
  })

  test('ba con số: điền sẵn, sửa rồi gửi đúng, hiện ở bước 3; vượt mức tối đa bị chặn', async () => {
    let body: any
    wire((b) => (body = b), { 42: rule({ thresholdMode: 'TOTAL' }) })
    const user = userEvent.setup()
    renderAt('/giang-day/lop/3/giao-bai')
    await throughSteps(user, '^Bộ Luyện ép (?!2)')
    const play = await screen.findByLabelText('Số lần nghe')
    expect(play).toHaveValue('3')
    await user.clear(play)
    await user.type(play, '11')
    expect(screen.getByText('Nhập số nguyên từ 1 đến 10')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Xem lại' })).toBeDisabled()
    await user.clear(play)
    await user.type(play, '2')
    const hint = screen.getByLabelText('Hiện câu sai sau (lượt)')
    expect(screen.getByText('Đếm riêng từng phần.')).toBeInTheDocument()
    await user.clear(hint)
    await user.type(hint, '4')
    const wrong = screen.getByLabelText('Sai nhiều từ (lần)')
    await user.clear(wrong)
    await user.type(wrong, '21')
    expect(screen.getByRole('button', { name: 'Xem lại' })).toBeDisabled()
    await user.clear(wrong)
    await user.type(wrong, '5')
    await user.click(screen.getByRole('button', { name: 'Xem lại' }))
    expect(screen.getByText('4 lượt')).toBeInTheDocument()
    expect(screen.getByText('5 lần')).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Giao bài' }))
    await waitFor(() => expect(body).toBeDefined())
    expect(body.forcedListening).toEqual({ passPctTotal: 70, playLimit: 2, hintEveryN: 4, wrongThreshold: 5 })
  })

  test('bài Đọc (không audio): không có ô số lần nghe và không gửi playLimit', async () => {
    let body: any
    wire((b) => (body = b), { 42: rule({ thresholdMode: 'TOTAL', hasAudio: false }) })
    const user = userEvent.setup()
    renderAt('/giang-day/lop/3/giao-bai')
    await throughSteps(user, '^Bộ Luyện ép (?!2)')
    await screen.findByLabelText('Gợi ý khi sai từ (lần)')
    expect(screen.queryByLabelText('Số lần nghe')).not.toBeInTheDocument()
    expect(screen.queryByLabelText('Hiện câu sai sau (lượt)')).not.toBeInTheDocument() // bài Đọc không có danh sách câu sai nhiều
    await user.click(screen.getByRole('button', { name: 'Xem lại' }))
    await user.click(screen.getByRole('button', { name: 'Giao bài' }))
    await waitFor(() => expect(body).toBeDefined())
    expect(body.forcedListening).toEqual({ passPctTotal: 70, hintEveryN: 3, wrongThreshold: 3 })
  })

  test('đổi bài ở bước 1 thì nạp lại ngưỡng theo bộ mới', async () => {
    wire(() => {}, { 42: rule({ thresholdMode: 'TOTAL', passPctTotal: 70 }), 43: rule({ thresholdMode: 'TOTAL', passPctTotal: 55 }) })
    const user = userEvent.setup()
    renderAt('/giang-day/lop/3/giao-bai')
    await user.click(await screen.findByRole('radio', { name: /^Bộ Luyện ép (?!2)/ }))
    await user.click(screen.getByRole('button', { name: 'Tiếp tục' }))
    expect(await screen.findByLabelText('Ngưỡng đạt cả bài (%)')).toHaveValue('70')
    await user.click(screen.getByRole('button', { name: 'Quay lại' }))
    await user.click(screen.getByRole('radio', { name: /Bộ Luyện ép 2/ }))
    await user.click(screen.getByRole('button', { name: 'Tiếp tục' }))
    expect(await screen.findByLabelText('Ngưỡng đạt cả bài (%)')).toHaveValue('55')
  })

  test('tải luật lỗi thì hiện lỗi và không qua được bước 3', async () => {
    mockApi({
      ...base,
      '/api/classes/3/assignable': () => json(200, forcedTree),
      '/api/classes/3/assignable/banks/42/forced-rule': () => err(409, 'forced_listening_off', 'Bài này không phải Luyện ép'),
    })
    const user = userEvent.setup()
    renderAt('/giang-day/lop/3/giao-bai')
    await throughSteps(user, '^Bộ Luyện ép (?!2)')
    expect(await screen.findByText('Bài này không phải Luyện ép')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Xem lại' })).toBeDisabled()
  })

  test('lỗi forcedListening.passPctTotal đưa về bước 2', async () => {
    mockApi({
      ...base,
      '/api/classes/3/assignable': () => json(200, forcedTree),
      '/api/classes/3/assignable/banks/42/forced-rule': () => json(200, rule({ thresholdMode: 'TOTAL' })),
      '/api/classes/3/assignments': (_b, i) => (i?.method === 'POST' ? err(400, 'validation_error', 'Dữ liệu không hợp lệ', { 'forcedListening.passPctTotal': 'Ngưỡng không hợp lệ' }) : json(200, [])),
    })
    const user = userEvent.setup()
    renderAt('/giang-day/lop/3/giao-bai')
    await throughSteps(user, '^Bộ Luyện ép (?!2)')
    await screen.findByLabelText('Ngưỡng đạt cả bài (%)')
    await user.click(screen.getByRole('button', { name: 'Xem lại' }))
    await user.click(screen.getByRole('button', { name: 'Giao bài' }))
    await user.click(await screen.findByRole('button', { name: 'Chỉnh sửa' }))
    expect(await screen.findByLabelText('Ngưỡng đạt cả bài (%)')).toBeInTheDocument()
  })
})

describe('mở sớm Unit (FR-CLS-06)', () => {
  const unlock = { id: 8, topicId: 2, userId: null, grantedBy: 7, grantedByName: 'Cô Hoa', grantedAt: '2026-11-20T03:00:00Z', revokedAt: null }

  test('hiện người mở, thu hồi có hộp xác nhận rồi DELETE', async () => {
    let deleted = false
    mockApi({ ...base, '/api/classes/3/unlocks': () => json(200, deleted ? [] : [unlock]), '/api/classes/3/unlocks/8': (_b, i) => ((deleted = i?.method === 'DELETE'), json(200, { ...unlock, revokedAt: '2026-11-21T00:00:00Z' })) })
    const user = userEvent.setup()
    renderAt('/giang-day/lop/3/mo-unit')
    expect(await screen.findByText('Cô Hoa')).toBeInTheDocument()
    expect(screen.getByRole('cell', { name: 'Cả lớp' })).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Thu hồi' }))
    await user.click(within(await screen.findByRole('alertdialog')).getByRole('button', { name: 'Thu hồi' }))
    await waitFor(() => expect(deleted).toBe(true))
    expect(await screen.findByText('Chưa mở sớm Unit nào.')).toBeInTheDocument()
  })

  test.each([
    ['not_sequential', 'Khóa này không bật học tuần tự'],
    ['unlock_duplicate', 'Unit này đã được mở'],
  ])('409 %s hiện thông báo tiếng Việt', async (code, msg) => {
    mockApi({ ...base, '/api/classes/3/unlocks': (_b, i) => (i?.method === 'POST' ? err(409, code, 'x') : json(200, [])) })
    const user = userEvent.setup()
    renderAt('/giang-day/lop/3/mo-unit')
    await user.selectOptions(await screen.findByLabelText('Unit'), 'Unit 2')
    await user.click(screen.getByRole('button', { name: 'Mở Unit' }))
    await user.click(within(await screen.findByRole('alertdialog')).getByRole('button', { name: 'Mở Unit' }))
    expect(await screen.findByText(msg)).toBeInTheDocument()
  })
})
