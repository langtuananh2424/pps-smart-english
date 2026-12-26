import { screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { setAccessToken } from '../../../../lib/api'
import { auth, json, mockApi, renderAt } from '../../../../testUtils'
import { GOALS, HOURS, SELF_LEVELS, SKILLS, STEP_META } from '../../../qa/content'

const PATH = '/api/admin/cms/qa'
const opts = (l: { value: string; label: string; desc: string }[]) => l.map((o) => ({ code: o.value, label: o.label, description: o.desc, enabled: true }))
const config = (over = {}) => ({
  content: {
    steps: STEP_META.map((s) => ({ topic: s.topic, title: s.title, description: s.desc })),
    selfLevels: opts(SELF_LEVELS),
    goals: opts(GOALS),
    weeklyHours: opts(HOURS),
    skills: opts(SKILLS),
  },
  selfLevelBand: [
    { level: 'MAT_GOC', band: 3 },
    { level: 'CO_BAN', band: 4 },
    { level: 'TRUNG_CAP', band: 5 },
    { level: 'KHA', band: 6 },
  ],
  customized: false,
  updatedAt: null,
  ...over,
})
const base = (perms = ['cms.content', 'cms.manage']) => ({ '/api/auth/refresh': () => json(200, auth), '/api/me/permissions': () => json(200, { permissions: perms }) })

beforeEach(() => setAccessToken(null))
afterEach(() => vi.unstubAllGlobals())

describe('CMS: bộ Q&A gợi ý khóa (#130)', () => {
  test('sửa chữ, ẩn và đổi thứ tự lựa chọn, đổi band; gửi đúng body rồi báo đã lưu', async () => {
    const sent: { content: { steps: { title: string }[]; goals: { code: string; enabled: boolean }[] }; selfLevelBand: unknown }[] = []
    mockApi({
      ...base(),
      [PATH]: (b, init) => (init?.method === 'PUT' ? (sent.push(b as never), json(200, { ...(b as object), customized: true, updatedAt: '2026-12-13T03:00:00Z' })) : json(200, config())),
    })
    renderAt('/quan-tri/cms/hoi-dap-goi-y')
    const user = userEvent.setup()
    expect(await screen.findByRole('heading', { name: 'Bộ Q&A gợi ý khóa' })).toBeInTheDocument()
    expect(await screen.findByText('Bản mặc định')).toBeInTheDocument() // tiêu đề hiện trước khi tải xong
    const title = screen.getByLabelText('Câu hỏi', { selector: '#steps-0-title' })
    await user.clear(title)
    await user.type(title, 'Bạn đang ở trình độ nào?')
    await user.click(screen.getByRole('button', { name: 'Đưa Du học lên' }))
    const unsure = screen.getByLabelText('Nhãn · UNSURE').closest('li') as HTMLElement
    await user.click(within(unsure).getByRole('checkbox', { name: 'Hiện' }))
    const band = screen.getByLabelText('Cơ bản')
    await user.clear(band)
    await user.type(band, '4.5')
    await user.click(screen.getByRole('button', { name: 'Lưu bộ Q&A' }))
    expect(await screen.findByText('Đã lưu. Trang Q&A dùng bản mới ngay.')).toBeInTheDocument()
    expect(screen.getByText('Đã chỉnh')).toBeInTheDocument()
    const body = sent[0]
    expect(body.content.steps[0].title).toBe('Bạn đang ở trình độ nào?')
    expect(body.content.goals.map((g) => g.code)).toEqual(['STUDY_ABROAD', 'IELTS_CERT', 'WORK', 'SCHOOL', 'UNSURE'])
    expect(body.content.goals.find((g) => g.code === 'UNSURE')?.enabled).toBe(false)
    expect(body.selfLevelBand).toEqual([
      { level: 'MAT_GOC', band: 3 },
      { level: 'CO_BAN', band: 4.5 },
      { level: 'TRUNG_CAP', band: 5 },
      { level: 'KHA', band: 6 },
    ])
  })

  test('chặn nhãn trống, ẩn hết lựa chọn, band sai bước và band giảm dần', async () => {
    const calls = mockApi({ ...base(), [PATH]: () => json(200, config()) })
    renderAt('/quan-tri/cms/hoi-dap-goi-y')
    const user = userEvent.setup()
    await user.clear(await screen.findByLabelText('Nhãn · WORK'))
    for (const code of ['LT3', 'H3_5', 'H5_10', 'GT10']) {
      const row = screen.getByLabelText(`Nhãn · ${code}`).closest('li') as HTMLElement
      await user.click(within(row).getByRole('checkbox', { name: 'Hiện' }))
    }
    const kha = screen.getByLabelText('Khá')
    await user.clear(kha)
    await user.type(kha, '4.5')
    const mg = screen.getByLabelText('Mất gốc')
    await user.clear(mg)
    await user.type(mg, '3.2')
    await user.click(screen.getByRole('button', { name: 'Lưu bộ Q&A' }))
    expect(await screen.findByText('Nhập nhãn')).toBeInTheDocument()
    expect(screen.getByText('Cần ít nhất một lựa chọn đang hiện')).toBeInTheDocument()
    expect(screen.getByText('Band từ 0 đến 9, bước 0.5')).toBeInTheDocument()
    expect(screen.getByText('Không thấp hơn band của Trung cấp')).toBeInTheDocument()
    expect(screen.getByLabelText('Khá')).toHaveAttribute('aria-invalid', 'true')
    expect(calls.filter((c) => c === PATH)).toHaveLength(1) // chỉ lần GET
  })

  test('lỗi từ máy chủ hiện rõ lý do', async () => {
    mockApi({
      ...base(),
      [PATH]: (_b, init) =>
        init?.method === 'PUT'
          ? json(400, { error: { code: 'validation_failed', message: 'Dữ liệu không hợp lệ', details: { selfLevelBand: 'Cần đủ band cho cả bốn trình độ' } } })
          : json(200, config()),
    })
    renderAt('/quan-tri/cms/hoi-dap-goi-y')
    const user = userEvent.setup()
    await user.click(await screen.findByRole('button', { name: 'Lưu bộ Q&A' }))
    expect(await screen.findByRole('alert')).toHaveTextContent('Cần đủ band cho cả bốn trình độ')
  })

  test('khôi phục mặc định phải xác nhận rồi mới gọi DELETE', async () => {
    const methods: string[] = []
    mockApi({
      ...base(),
      [PATH]: (_b, init) => {
        methods.push(init?.method ?? 'GET')
        return init?.method === 'DELETE' ? json(200, config()) : json(200, config({ customized: true, updatedAt: '2026-12-12T03:00:00Z' }))
      },
    })
    renderAt('/quan-tri/cms/hoi-dap-goi-y')
    const user = userEvent.setup()
    await user.click(await screen.findByRole('button', { name: 'Khôi phục mặc định' }))
    expect(screen.getByRole('alertdialog', { name: 'Khôi phục bản mặc định?' })).toBeInTheDocument()
    expect(methods).toEqual(['GET'])
    await user.click(screen.getByRole('button', { name: 'Khôi phục' }))
    expect(await screen.findByText('Đã khôi phục bản mặc định.')).toBeInTheDocument()
    await waitFor(() => expect(methods).toEqual(['GET', 'DELETE']))
    expect(screen.getByText('Bản mặc định')).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Khôi phục mặc định' })).not.toBeInTheDocument()
  })

  test('lỗi tải có nút Thử lại', async () => {
    let n = 0
    mockApi({ ...base(), [PATH]: () => (++n === 1 ? json(500, { error: { code: 'x', message: 'Lỗi' } }) : json(200, config())) })
    renderAt('/quan-tri/cms/hoi-dap-goi-y')
    const user = userEvent.setup()
    await user.click(await screen.findByRole('button', { name: 'Thử lại' }))
    expect(await screen.findByLabelText('Nhãn · WORK')).toBeInTheDocument()
  })

  test('nhân viên không có quyền CMS bị chặn', async () => {
    const calls = mockApi({ ...base(['ticket.manage']), [PATH]: () => json(200, config()) })
    renderAt('/quan-tri/cms/hoi-dap-goi-y')
    await waitFor(() => expect(calls).toContain('/api/me/permissions'))
    expect(screen.queryByRole('heading', { name: 'Bộ Q&A gợi ý khóa' })).not.toBeInTheDocument()
    expect(calls).not.toContain(PATH)
  })
})
