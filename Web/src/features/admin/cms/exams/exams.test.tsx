import { QueryClientProvider } from '@tanstack/react-query'
import { render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { createMemoryRouter, RouterProvider } from 'react-router'
import { setAccessToken } from '../../../../lib/api'
import { makeQueryClient } from '../../../../lib/queryClient'
import { apiError, json, mockApi } from '../../../../testUtils'
import { examRoutes } from './routes'
import { CEFR_LEVELS } from '../../../placement/types'
import { publishBlockers, validateLevelRules, validateRules, type LevelRow } from './rules'
import type { LevelCourse, LevelRule } from './api'

const B = '/api/admin/cms'
const renderAt = (path: string) => {
  const router = createMemoryRouter(examRoutes, { initialEntries: [path] })
  render(
    <QueryClientProvider client={makeQueryClient()}>
      <RouterProvider router={router} />
    </QueryClientProvider>,
  )
}
const bank = (over: object = {}) => ({ id: 1, topicId: null, lessonId: null, title: 'Đầu vào A', status: 'DRAFT', questionCount: 2, timeLimitSec: 1800, mode: 'EXAM', purpose: 'PLACEMENT', placementKind: 'IELTS', ...over })
const q = (id: number, skill: string) => ({ id, type: 'CHOICE_ONE', prompt: `Câu ${id}`, skill, sortOrder: id })
const method = (init?: RequestInit) => init?.method ?? 'GET'
const emptyCourses = CEFR_LEVELS.map((level) => ({ level, courseId: null, courseTitle: null }))

beforeEach(() => setAccessToken(null))
afterEach(() => vi.unstubAllGlobals())

describe('logic thuần', () => {
  test('bảng quy đổi: kiểm khoảng, bước band và trùng mốc', () => {
    const row = (skill: string, minPercent: string, band: string) => ({ skill, minPercent, band })
    expect(validateRules([row('READING', '50', '5.5'), row('READING', '70', '6')]).errors).toEqual([])
    expect(validateRules([row('READING', '101', '5')]).errors).toHaveLength(1)
    expect(validateRules([row('READING', '50', '5.3')]).errors).toHaveLength(1)
    expect(validateRules([row('READING', '50', '5'), row('READING', '50', '6')]).errors[0]).toMatch(/trùng/)
    expect(validateRules([row('LISTENING', '50', '5'), row('READING', '50', '6')]).errors).toEqual([])
  })

  test('điều kiện xuất bản: cần câu hỏi, đề đầu vào IELTS cần bảng quy đổi từng kỹ năng', () => {
    const rules = [{ skill: 'READING', minPercent: 0, band: 1 }]
    expect(publishBlockers(0, false, [], [])).toHaveLength(1)
    expect(publishBlockers(2, false, [q(1, 'LISTENING')], [])).toEqual([])
    expect(publishBlockers(2, true, [q(1, 'READING'), q(2, 'LISTENING')], rules)).toEqual(['Thiếu bảng quy đổi band cho kỹ năng LISTENING.'])
  })
})

describe('tạo đề đầu vào', () => {
  test.each(['IELTS', 'CEFR'])('tạo đề gửi đúng dạng %s', async (kind) => {
    const posts: unknown[] = []
    mockApi({
      [`${B}/placement/banks`]: (body, init) => {
        if (method(init) === 'POST') {
          posts.push(body)
          return json(200, bank({ placementKind: kind }))
        }
        return json(200, [bank(), bank({ id: 2, title: 'Đầu vào B', placementKind: 'CEFR' })])
      },
      [`${B}/courses?limit=100`]: () => json(200, { data: [] }),
    })
    renderAt('/de-thi')
    const user = userEvent.setup()
    expect(await screen.findByText('Đầu vào · IELTS')).toBeInTheDocument()
    expect(screen.getByText('Đầu vào · CEFR')).toBeInTheDocument()
    expect(screen.getByLabelText('Dạng đề')).toHaveValue('IELTS')
    await user.selectOptions(screen.getByLabelText('Dạng đề'), kind)
    await user.type(screen.getByLabelText('Tên đề'), 'Đề mới')
    await user.type(screen.getByLabelText('Thời gian làm bài (phút)'), '30')
    await user.click(screen.getByRole('button', { name: 'Tạo đề' }))
    await waitFor(() => expect(posts).toEqual([{ title: 'Đề mới', timeLimitSec: 1800, kind }]))
  })
})

describe('bảng quy đổi điểm', () => {
  const handlers = (puts: unknown[]) => ({
    [`${B}/placement/band-rules`]: (body: unknown, init?: RequestInit) => {
      if (method(init) === 'PUT') {
        puts.push(body)
        return json(200, (body as { rules: unknown[] }).rules)
      }
      return json(200, [{ skill: 'READING', minPercent: 50, band: 5.5 }])
    },
    [`${B}/placement/config`]: () => json(200, { maxRetakes: 2 }),
    [`${B}/placement/level-rules`]: () => json(200, []),
    [`${B}/placement/level-courses`]: () => json(200, emptyCourses),
    [`${B}/courses?limit=100`]: () => json(200, { data: [] }),
  })

  test('mốc trùng bị chặn, không gọi PUT', async () => {
    const puts: unknown[] = []
    mockApi(handlers(puts))
    renderAt('/de-thi/quy-doi')
    const user = userEvent.setup()
    await screen.findByText('Từ 50% đúng')
    await user.selectOptions(screen.getByLabelText('Kỹ năng'), 'READING')
    await user.type(screen.getByLabelText('Từ % câu đúng'), '50')
    await user.type(screen.getByLabelText('Band'), '6')
    await user.click(screen.getByRole('button', { name: 'Thêm mốc' }))
    expect(await screen.findByRole('alert')).toHaveTextContent('trùng mốc READING 50%')
    expect(screen.getAllByText('Từ 50% đúng')).toHaveLength(1)
    expect(puts).toEqual([])
  })

  test('lưu bị 409 thì hiện lý do và giữ mốc đang sửa', async () => {
    const message = 'Đề “A” đang xuất bản dùng bảng chung cho kỹ năng READING. Hãy đặt bảng riêng hoặc ngừng xuất bản đề'
    mockApi({
      ...handlers([]),
      [`${B}/placement/band-rules`]: (_: unknown, init?: RequestInit) =>
        method(init) === 'PUT'
          ? json(409, { error: { code: 'placement_band_rules_in_use', message } })
          : json(200, [{ skill: 'READING', minPercent: 50, band: 5.5 }]),
    })
    renderAt('/de-thi/quy-doi')
    const user = userEvent.setup()
    await screen.findByText('Từ 50% đúng')
    await user.type(screen.getByLabelText('Từ % câu đúng'), '80')
    await user.type(screen.getByLabelText('Band'), '7.5')
    await user.click(screen.getByRole('button', { name: 'Thêm mốc' }))
    await user.click(within(screen.getByRole('region', { name: 'Đề IELTS' })).getByRole('button', { name: 'Lưu bảng quy đổi' }))
    expect(await screen.findByText(message)).toBeInTheDocument()
    expect(screen.getByText('Từ 80% đúng')).toBeInTheDocument()
    expect(screen.queryByText('Đã lưu bảng quy đổi.')).not.toBeInTheDocument()
  })

  test('thêm mốc rồi lưu thay toàn bộ bảng', async () => {
    const puts: unknown[] = []
    mockApi(handlers(puts))
    renderAt('/de-thi/quy-doi')
    const user = userEvent.setup()
    await screen.findByText('Từ 50% đúng')
    await user.type(screen.getByLabelText('Từ % câu đúng'), '80')
    await user.type(screen.getByLabelText('Band'), '7.5')
    await user.click(screen.getByRole('button', { name: 'Thêm mốc' }))
    await user.click(within(screen.getByRole('region', { name: 'Đề IELTS' })).getByRole('button', { name: 'Lưu bảng quy đổi' }))
    await screen.findByText('Đã lưu bảng quy đổi.')
    expect(puts).toEqual([{ rules: [{ skill: 'READING', minPercent: 50, band: 5.5 }, { skill: 'LISTENING', minPercent: 80, band: 7.5 }] }])
  })
})

describe('xuất bản đề', () => {
  const setup = (opts: { cefrRules?: LevelRule[]; ownRules?: unknown[]; rules: unknown[]; placementKind?: 'IELTS' | 'CEFR'; levelRules?: LevelRule[]; published?: unknown[]; publish?: () => Response }) => {
    const posts: string[] = []
    mockApi({
      [`${B}/banks/1`]: () => json(200, { bank: bank({ placementKind: opts.placementKind ?? 'IELTS' }), questions: [q(1, 'READING'), q(2, 'LISTENING')], groups: [] }),
      [`${B}/placement/band-rules`]: () => json(200, opts.rules),
      [`${B}/placement/banks/1/band-rules`]: () => json(200, opts.ownRules ?? []),
      [`${B}/placement/banks/1/level-rules`]: () => json(200, opts.levelRules ?? []),
      [`${B}/placement/level-rules`]: () => json(200, opts.cefrRules ?? []),
      [`${B}/placement/banks`]: () => json(200, [bank(), ...(opts.published ?? [])]),
      [`${B}/placement/config`]: () => json(200, { maxRetakes: null }),
      [`${B}/placement/banks/1/publish`]: () => {
        posts.push('publish')
        return opts.publish ? opts.publish() : json(200, bank({ status: 'PUBLISHED' }))
      },
    })
    return posts
  }
  const both = [{ skill: 'READING', minPercent: 0, band: 1 }, { skill: 'LISTENING', minPercent: 0, band: 1 }]

  test('thiếu bảng quy đổi cho một kỹ năng thì nút Xuất bản bị khóa', async () => {
    const posts = setup({ rules: [both[0]] })
    renderAt('/de-thi/1')
    expect(await screen.findByText('Thiếu bảng quy đổi band cho kỹ năng LISTENING.')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Xuất bản' })).toBeDisabled()
    expect(posts).toEqual([])
  })

  test('bảng riêng của đề bù kỹ năng thiếu ở bảng chung (D-267)', async () => {
    setup({ rules: [both[0]], ownRules: [both[1]] })
    renderAt('/de-thi/1')
    await waitFor(() => expect(screen.getByRole('button', { name: 'Xuất bản' })).toBeEnabled())
    expect(screen.queryByText(/Thiếu bảng quy đổi band/)).not.toBeInTheDocument()
  })

  test('đề đầu vào khác đang xuất bản: có thể xuất bản ngay', async () => {
    const posts = setup({ rules: both, published: [bank({ id: 9, title: 'Đề cũ', status: 'PUBLISHED' })] })
    renderAt('/de-thi/1')
    const user = userEvent.setup()
    await waitFor(() => expect(screen.getByRole('button', { name: 'Xuất bản' })).toBeEnabled())
    await user.click(screen.getByRole('button', { name: 'Xuất bản' }))
    await waitFor(() => expect(posts).toEqual(['publish']))
    expect(screen.queryByRole('alertdialog')).not.toBeInTheDocument()
  })

  test('đề CEFR có thể xuất bản khi chưa có bảng band', async () => {
    const posts = setup({ rules: [], placementKind: 'CEFR' })
    renderAt('/de-thi/1')
    const user = userEvent.setup()
    expect(await screen.findByText('Đầu vào · CEFR · 2 câu')).toBeInTheDocument()
    expect(screen.queryByText(/Thiếu bảng quy đổi/)).not.toBeInTheDocument()
    expect(screen.queryByLabelText('Dạng đề')).not.toBeInTheDocument()
    expect(await screen.findByText('Bảng chung chưa có mốc cho Đọc, Nghe: chỉ có %, chưa có trình độ.')).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Xuất bản' }))
    await waitFor(() => expect(posts).toEqual(['publish']))
  })

  test('đề CEFR đã có bảng nhưng thiếu kỹ năng thì chặn xuất bản', async () => {
    const posts = setup({ rules: [], placementKind: 'CEFR', levelRules: [{ skill: 'READING', minPercent: 60, level: 'B1' }] })
    renderAt('/de-thi/1')
    expect(await screen.findByText('Thiếu bảng quy đổi trình độ cho kỹ năng LISTENING.')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Xuất bản' })).toBeDisabled()
    expect(posts).toEqual([])
  })

  test('đề CEFR có đủ kỹ năng thì xuất bản', async () => {
    const posts = setup({ rules: [], placementKind: 'CEFR', levelRules: [{ skill: 'READING', minPercent: 60, level: 'B1' }, { skill: 'LISTENING', minPercent: 70, level: 'B2' }] })
    renderAt('/de-thi/1')
    const user = userEvent.setup()
    await waitFor(() => expect(screen.getByRole('button', { name: 'Xuất bản' })).toBeEnabled())
    await user.click(screen.getByRole('button', { name: 'Xuất bản' }))
    await waitFor(() => expect(posts).toEqual(['publish']))
  })

  test('lỗi từ backend hiện thông điệp chi tiết', async () => {
    setup({ rules: both, publish: () => apiError(400, 'Dữ liệu không hợp lệ', { questions: 'Cần ít nhất 1 câu hỏi trước khi xuất bản' }) })
    renderAt('/de-thi/1')
    const user = userEvent.setup()
    await waitFor(() => expect(screen.getByRole('button', { name: 'Xuất bản' })).toBeEnabled())
    await user.click(screen.getByRole('button', { name: 'Xuất bản' }))
    expect(await screen.findByText('Cần ít nhất 1 câu hỏi trước khi xuất bản')).toBeInTheDocument()
  })
})

describe('D-268: xuất bản đề CEFR với bảng chung; trang quy đổi', () => {
  const rule = (skill: string): LevelRule => ({ skill, minPercent: 0, level: 'A1' })

  test('bảng riêng thiếu thì bảng chung bù, kể cả Viết; không có ở đâu thì chặn', () => {
    const questions = [q(1, 'READING'), q(2, 'WRITING')]
    expect(publishBlockers(2, false, questions, [], [rule('READING')], [rule('WRITING')])).toEqual([])
    expect(publishBlockers(2, false, questions, [], [rule('READING')], [])).toEqual(['Thiếu bảng quy đổi trình độ cho kỹ năng WRITING.'])
    expect(publishBlockers(2, false, questions, [], [], [])).toEqual([])
  })

  test('trang quy đổi: khóa theo band IELTS chỉ đọc; lưu bảng CEFR chung', async () => {
    const puts: unknown[] = []
    const course = (id: number, over: object) => ({ id, title: `Khóa ${id}`, status: 'PUBLISHED', bandFrom: 5, bandTo: 6, skills: [], ...over })
    mockApi({
      [`${B}/placement/band-rules`]: () => json(200, []),
      [`${B}/placement/level-courses`]: () => json(200, emptyCourses),
      [`${B}/placement/config`]: () => json(200, { maxRetakes: null }),
      [`${B}/courses?limit=100`]: () => json(200, { data: [course(1, { bandFrom: 6, bandTo: 7 }), course(2, {}), course(3, { status: 'DRAFT' }), course(4, { skills: ['SPEAKING'] }), course(5, { bandTo: null })] }),
      [`${B}/placement/level-rules`]: (body, init) => {
        if (method(init) === 'PUT') puts.push(body)
        return json(200, (body as { rules?: LevelRule[] } | undefined)?.rules ?? [])
      },
    })
    renderAt('/de-thi/quy-doi')
    const user = userEvent.setup()
    const links = await screen.findAllByRole('link', { name: /đến dưới/ })
    expect(links.map((l) => l.textContent)).toEqual(['Từ 5.0 đến dưới 6.0Khóa 2', 'Từ 6.0 đến dưới 7.0Khóa 1'])
    expect(links[0]).toHaveAttribute('href', '/quan-tri/cms/khoa-hoc/2/cau-hinh')
    expect(await screen.findByText(/Chưa có mốc nào: kết quả chỉ có %/)).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Thêm mốc Viết' }))
    await user.type(screen.getByLabelText('Viết dòng 1 đúng từ %'), '60')
    await user.selectOptions(screen.getByLabelText('Viết dòng 1 trình độ'), 'B1')
    const block = screen.getByRole('button', { name: 'Thêm mốc Viết' }).closest('fieldset')!
    await user.click(within(block).getByRole('button', { name: 'Lưu bảng quy đổi' }))
    await waitFor(() => expect(puts).toEqual([{ rules: [{ skill: 'WRITING', minPercent: 60, level: 'B1' }] }]))
  })
})

describe('gắn đề vào khóa', () => {
  test('gắn đề thi cuối khóa gửi examBankId và cấu hình', async () => {
    const patches: unknown[] = []
    mockApi({
      [`${B}/banks/5`]: () => json(200, { bank: bank({ id: 5, topicId: 7, purpose: 'COURSE', placementKind: null, title: 'Thi khóa' }), questions: [q(1, 'READING')], groups: [] }),
      [`${B}/courses?limit=100`]: () => json(200, { data: [{ id: 3, title: 'IELTS 6.0', examBankId: null, examUnlockPercent: 80, examRetakes: 1 }], nextCursor: null }),
      [`${B}/courses/3`]: (body, init) => {
        if (method(init) === 'PATCH') {
          patches.push(body)
          return json(200, {})
        }
        return json(200, {
          course: { id: 3, title: 'IELTS 6.0', examBankId: null, examUnlockPercent: 80, examRetakes: 1 },
          levels: [{ topics: [{ topic: { id: 7, title: 'Chương 1', chapterTestBankId: null, chapterTestRetakes: 0 } }] }],
        })
      },
    })
    renderAt('/de-thi/5')
    const user = userEvent.setup()
    await screen.findByRole('option', { name: 'IELTS 6.0' })
    await user.selectOptions(screen.getByLabelText('Khóa học'), '3')
    await user.click(await screen.findByRole('button', { name: 'Gắn làm đề thi cuối khóa' }))
    expect(patches).toEqual([{ examBankId: 5, examUnlockPercent: 80, examRetakes: 1 }])
  })
})

describe('bảng quy đổi trình độ CEFR', () => {
  const setup = (initial: LevelRule[] = [], failure?: Response) => {
    const puts: unknown[] = []
    let saved = initial
    mockApi({
      [`${B}/banks/1`]: () => json(200, { bank: bank({ placementKind: 'CEFR' }), questions: [q(1, 'READING'), q(2, 'LISTENING')] }),
      [`${B}/placement/level-rules`]: () => json(200, []),
      [`${B}/placement/config`]: () => json(200, { maxRetakes: null }),
      [`${B}/placement/banks/1/level-rules`]: (body, init) => {
        if (method(init) === 'PUT') {
          puts.push(body)
          if (failure) return failure
          saved = (body as { rules: LevelRule[] }).rules
        }
        return json(200, saved)
      },
    })
    renderAt('/de-thi/1')
    return puts
  }

  test('bảng trống, chỉ hiện kỹ năng trong đề; lưu mốc rồi xóa toàn bộ', async () => {
    const puts = setup()
    const user = userEvent.setup()
    expect(await screen.findByText('Đề chưa có bảng riêng.')).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Thêm mốc Ngữ pháp' })).not.toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Thêm mốc Đọc' }))
    const min = screen.getByLabelText('Đọc dòng 1 đúng từ %')
    const level = screen.getByLabelText('Đọc dòng 1 trình độ')
    expect(min).toHaveValue(null)
    expect(level).toHaveValue('')
    await user.click(screen.getByRole('button', { name: 'Lưu bảng quy đổi' }))
    expect(screen.getByText('Mốc % là số nguyên từ 0 đến 100.')).toBeInTheDocument()
    expect(puts).toEqual([])
    await user.type(min, '65')
    await user.selectOptions(level, 'B1')
    await user.click(screen.getByRole('button', { name: 'Lưu bảng quy đổi' }))
    await screen.findByText('Đã lưu bảng quy đổi.')
    expect(puts).toEqual([{ rules: [{ skill: 'READING', minPercent: 65, level: 'B1' }] }])
    expect(await screen.findByText('Thiếu bảng quy đổi trình độ cho kỹ năng LISTENING.')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Xuất bản' })).toBeDisabled()
    await user.click(screen.getByRole('button', { name: 'Xóa dòng 1 Đọc' }))
    await user.click(screen.getByRole('button', { name: 'Lưu bảng quy đổi' }))
    await waitFor(() => expect(screen.getByRole('button', { name: 'Xuất bản' })).toBeEnabled())
    expect(puts[1]).toEqual({ rules: [] })
  })

  test('lỗi máy chủ giữ nguyên dữ liệu đang sửa', async () => {
    setup([{ skill: 'READING', minPercent: 65, level: 'B1' }], apiError(400, 'Dữ liệu không hợp lệ', { rules: 'Không thể lưu mốc' }))
    const user = userEvent.setup()
    const min = await screen.findByLabelText('Đọc dòng 1 đúng từ %')
    await user.clear(min)
    await user.type(min, '70')
    await user.click(screen.getByRole('button', { name: 'Lưu bảng quy đổi' }))
    expect(await screen.findByText('Không thể lưu mốc')).toBeInTheDocument()
    expect(min).toHaveValue(70)
  })

  test('kiểm khoảng, số nguyên, level, trùng mốc và thứ tự theo %', () => {
    const row = (minPercent: string, level: LevelRow['level'], skill = 'READING'): LevelRow => ({ skill, minPercent, level })
    for (const value of ['', '-1', '101', '50.5']) {
      expect(validateLevelRules([row(value, 'B1')]).error).toMatch(/số nguyên/)
    }
    expect(validateLevelRules([row('50', '')]).error).toMatch(/chọn trình độ/)
    expect(validateLevelRules([row('50', 'B1'), row('50', 'B2')]).error).toMatch(/cùng mốc/)
    expect(validateLevelRules([row('80', 'A2'), row('50', 'B1')]).error).toMatch(/không được giảm/)
    expect(validateLevelRules([row('100', 'C2'), row('0', 'PRE_A1'), row('50', 'A2'), row('50', 'A1', 'LISTENING')]).error).toBe('')
    expect(validateLevelRules([row('10', 'A1'), row('20', 'A1')]).error).toBe('')
    expect(validateLevelRules([])).toEqual({ rules: [], error: '' })
  })
})

describe('khóa gợi ý CEFR', () => {
  const setup = (failure?: Response) => {
    const puts: unknown[] = []
    let saved: LevelCourse[] = emptyCourses.map((r) => r.level === 'B1' ? { ...r, courseId: 4, courseTitle: 'Khóa B1' } : r)
    mockApi({
      [`${B}/placement/band-rules`]: () => json(200, []),
      [`${B}/placement/config`]: () => json(200, { maxRetakes: 2 }),
      [`${B}/courses?limit=100`]: () => json(200, { data: [
        { id: 4, title: 'Khóa B1', status: 'PUBLISHED' },
        { id: 5, title: 'Khóa B2', status: 'PUBLISHED' },
        { id: 6, title: 'Khóa nháp', status: 'DRAFT' },
      ] }),
      [`${B}/placement/level-courses`]: (body, init) => {
        if (method(init) === 'PUT') {
          puts.push(body)
          if (failure) return failure
          saved = (body as { courses: LevelCourse[] }).courses.map((r) => ({ ...r, courseTitle: r.courseId === 5 ? 'Khóa B2' : null }))
        }
        return json(200, saved)
      },
    })
    renderAt('/de-thi/quy-doi')
    return puts
  }

  test('đủ 7 trình độ theo thứ tự, chỉ chọn khóa đã xuất bản, lưu thay toàn bộ', async () => {
    const puts = setup()
    const user = userEvent.setup()
    const first = await screen.findByLabelText('Dưới A1')
    const selects = screen.getAllByRole('combobox').filter((el) => within(el).queryByRole('option', { name: 'Không gợi ý' }))
    expect(selects).toHaveLength(7)
    expect(selects).toEqual(['Dưới A1', 'A1', 'A2', 'B1', 'B2', 'C1', 'C2'].map((label) => screen.getByLabelText(label, { exact: true })))
    expect(first).toHaveValue('')
    expect(screen.getByLabelText('B1', { exact: true })).toHaveValue('4')
    expect(within(first).queryByRole('option', { name: 'Khóa nháp' })).not.toBeInTheDocument()
    await user.selectOptions(screen.getByLabelText('B1', { exact: true }), '')
    await user.selectOptions(screen.getByLabelText('B2', { exact: true }), '5')
    await user.click(screen.getByRole('button', { name: 'Lưu khóa gợi ý' }))
    await screen.findByText('Đã lưu khóa gợi ý.')
    expect(puts).toEqual([{ courses: CEFR_LEVELS.map((level) => ({ level, courseId: level === 'B2' ? 5 : null })) }])
  })

  test('hiện lỗi lưu khóa gợi ý từ máy chủ', async () => {
    setup(apiError(400, 'Khóa chưa xuất bản'))
    const user = userEvent.setup()
    await user.click(await screen.findByRole('button', { name: 'Lưu khóa gợi ý' }))
    expect(await screen.findByText('Khóa chưa xuất bản')).toBeInTheDocument()
  })
})

test('sửa đề: câu hỏi chia trang, số thứ tự nối tiếp', async () => {
  const questions = Array.from({ length: 25 }, (_, i) => q(i + 1, 'READING'))
  mockApi({
    [`${B}/banks/1`]: () => json(200, { bank: bank({ questionCount: 25 }), questions }),
    [`${B}/placement/config`]: () => json(200, { maxRetakes: 2 }),
    [`${B}/placement/band-rules`]: () => json(200, []),
    [`${B}/placement/banks/1/band-rules`]: () => json(200, []),
  })
  renderAt('/de-thi/1')
  const table = await screen.findByRole('table', { name: 'Câu hỏi của đề' })
  expect(within(table).getAllByRole('row')).toHaveLength(21)
  await userEvent.setup().click(screen.getByRole('button', { name: 'Trang 2' }))
  expect(within(table).getAllByRole('row')).toHaveLength(6)
  expect(within(table).getByText('Câu 21')).toBeInTheDocument()
  expect(within(table).getByRole('cell', { name: '21' })).toBeInTheDocument()
  expect(within(table).queryByText('Câu 20')).toBeNull()
})
