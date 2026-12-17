import { QueryClientProvider } from '@tanstack/react-query'
import { render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { useState } from 'react'
import { createMemoryRouter, RouterProvider } from 'react-router'
import { setAccessToken } from '../../../../lib/api'
import { makeQueryClient } from '../../../../lib/queryClient'
import { apiError, json, mockApi } from '../../../../testUtils'
import { IdTextList, type IdText } from './fields'
import { bankRoutes } from './routes'

// FR-ADM-02 (#160): trải nghiệm soạn câu; RichText thay bằng ô chữ như questions.test.
vi.mock('./RichText', () => ({
  RichText: ({ label, value, onChange }: { label: string; value: string; onChange: (v: string) => void }) => (
    <textarea aria-label={label} defaultValue={value} onChange={(e) => onChange(e.target.value)} />
  ),
}))

const C = '/api/admin/cms'
const bank = { id: 5, topicId: 2, lessonId: null, title: 'Bộ A', isTrial: false, status: 'DRAFT', questionCount: 2, timeLimitSec: null, mode: 'PRACTICE', purpose: 'COURSE', playbackMode: 'FREE', playLimit: null }
const q = (id: number, sortOrder: number, extra: object = {}) => ({
  id, bankId: 5, type: 'CHOICE_ONE', prompt: `Đề ${id}`, payload: null, answerKey: null,
  choices: [{ id: 1, label: 'A', content: 'a', contentHtml: null, isCorrect: true, explanation: null }, { id: 2, label: 'B', content: 'b', contentHtml: null, isCorrect: false, explanation: null }],
  explanation: null, sortOrder, grammarElementCodes: [], answerVersion: 1, regradeRequired: false, skill: null, instruction: null, media: [], groupId: null,
  promptHtml: null, transcriptExcerpt: null, ...extra,
})
const grp = (id: number, extra: object = {}) => ({ id, bankId: 5, sortOrder: id, title: `Nhóm ${id}`, instruction: null, passageHtml: null, audioAssetId: null, audioDurationMs: null, transcriptHtml: null, videoAssetId: null, videoYoutubeId: null, layout: null, ...extra })
const elements = Array.from({ length: 9 }, (_, i) => ({ id: i + 1, code: `G${i + 1}`, name: `Ngữ pháp ${i + 1}`, colorHex: '#000' }))

async function open(questions: object[], groups: object[] = [], els: object[] = [], extra: Record<string, () => Response> = {}) {
  mockApi({ [`${C}/banks/5`]: () => json(200, { bank, questions, groups }), [`${C}/grammar-elements`]: () => json(200, els), ...extra })
  const router = createMemoryRouter(bankRoutes.map((r) => ({ ...r, path: `/${r.path}` })), { initialEntries: ['/ngan-hang/5'] })
  render(
    <QueryClientProvider client={makeQueryClient()}>
      <RouterProvider router={router} />
    </QueryClientProvider>,
  )
  await screen.findByRole('navigation', { name: 'Danh sách câu' })
}

const confirmSpy = vi.spyOn(window, 'confirm')
beforeEach(() => {
  setAccessToken(null)
  confirmSpy.mockReset().mockReturnValue(true)
})
afterEach(() => vi.unstubAllGlobals())

describe('1.1 danh sách câu', () => {
  test('hai dòng: số và đề rút gọn từ HTML, dòng nhỏ là dạng câu', async () => {
    await open([
      q(11, 0, { promptHtml: '<p>Hello <b>world</b><img src=x onerror=alert(1)></p>' }),
      q(12, 1, { prompt: '', instruction: 'Chọn đáp án' }),
      q(13, 2, { prompt: '' }),
    ])
    const list = screen.getByRole('navigation', { name: 'Danh sách câu' })
    expect(within(list).getByText('1. Hello world')).toBeInTheDocument()
    expect(within(list).getByText('2. Chọn đáp án')).toBeInTheDocument()
    expect(within(list).getByText('3. (Chưa có đề)')).toBeInTheDocument()
    expect(within(list).getAllByText('Trắc nghiệm một đáp án').length).toBeGreaterThan(0)
  })
})

describe('1.2 thanh lưu dính đáy', () => {
  test('có Lưu và Hủy; lỗi lưu hiện trong thanh', async () => {
    await open([q(11, 0)], [], [], { [`${C}/questions/11`]: () => apiError(500, 'Máy chủ lỗi, thử lại sau') })
    const bar = screen.getByRole('group', { name: 'Thao tác câu hỏi' })
    expect(bar.className).toContain('sticky')
    await userEvent.click(within(bar).getByRole('button', { name: 'Lưu câu hỏi' }))
    expect(await within(bar).findByText(/Máy chủ lỗi/)).toBeInTheDocument()
    expect(within(bar).getByRole('button', { name: 'Hủy' })).toBeInTheDocument()
  })

  test('Hủy ở câu mới quay về câu đầu tiên; Hủy ở câu cũ khôi phục bản đã lưu', async () => {
    await open([q(11, 0)])
    await userEvent.click(screen.getByRole('button', { name: '+ Thêm câu' }))
    expect(screen.getByText('Câu hỏi mới')).toBeInTheDocument()
    await userEvent.click(screen.getByRole('button', { name: 'Hủy' }))
    expect(await screen.findByText('Sửa câu hỏi')).toBeInTheDocument()
    const hd = screen.getByLabelText('Hướng dẫn (hiện phía trên câu)')
    await userEvent.type(hd, 'abc')
    await userEvent.click(screen.getByRole('button', { name: 'Hủy' }))
    expect(confirmSpy).toHaveBeenCalledWith('Bỏ thay đổi?')
    expect(screen.getByLabelText('Hướng dẫn (hiện phía trên câu)')).toHaveValue('')
  })
})

test('1.4 chỗ trống không có trong bố cục thì báo ngay ở form', async () => {
  const slotQ = (slot: string) => q(11, 0, { type: 'GAP_FILL', variant: 'SUMMARY', groupId: 1, prompt: 'Đề', payload: { slot, mode: 'TYPE' }, answerKey: { accepted: ['river'] }, choices: [] })
  await open([slotQ('zz')], [grp(1, { layout: { kind: 'TEXT', html: '<p>The {s1} was wide.</p>' } })])
  expect(screen.getByText('Chỗ trống chưa có trong bố cục của bài')).toBeInTheDocument()
  await userEvent.selectOptions(screen.getByLabelText('Chỗ trống của câu'), 's1')
  expect(screen.queryByText('Chỗ trống chưa có trong bố cục của bài')).toBeNull()
})

describe('1.5 thêm câu vào nhóm', () => {
  test('nút của nhóm chọn sẵn nhóm và hiện mục "Câu mới" trong nhóm', async () => {
    await open([q(11, 0)], [grp(1), grp(2)])
    await userEvent.click(screen.getByRole('button', { name: '+ Thêm câu vào Nhóm 2' }))
    expect(screen.getByLabelText('Thuộc bài (Ex.)')).toHaveValue('2')
    const item = screen.getByText('Câu mới (chưa lưu)')
    expect(item.closest('[data-group]')?.textContent).toContain('Nhóm 2')
  })
  test('nút chung để câu không thuộc nhóm', async () => {
    await open([q(11, 0)], [grp(1)])
    await userEvent.click(screen.getByRole('button', { name: '+ Thêm câu không thuộc bài nào' }))
    expect(screen.getByLabelText('Thuộc bài (Ex.)')).toHaveValue('')
    expect(screen.getByText('Câu mới (chưa lưu)')).toBeInTheDocument()
  })
})

describe('1.7 thuộc tính bộ trong hộp thoại', () => {
  const openDialog = async () => {
    await open([q(11, 0)])
    await userEvent.click(screen.getByRole('button', { name: 'Thuộc tính bộ' }))
    return screen.findByRole('dialog', { name: 'Thuộc tính bộ câu hỏi' })
  }
  test('Esc đóng khi chưa sửa', async () => {
    await openDialog()
    await userEvent.keyboard('{Escape}')
    await waitFor(() => expect(screen.queryByRole('dialog')).toBeNull())
    expect(confirmSpy).not.toHaveBeenCalled()
  })
  test('đã sửa thì hỏi "Bỏ thay đổi?" trước khi đóng', async () => {
    const dialog = await openDialog()
    await userEvent.type(within(dialog).getByLabelText('Tên bộ câu hỏi'), ' mới')
    confirmSpy.mockReturnValueOnce(false)
    await userEvent.keyboard('{Escape}')
    expect(confirmSpy).toHaveBeenCalledWith('Bỏ thay đổi?')
    expect(screen.getByRole('dialog')).toBeInTheDocument()
    await userEvent.click(within(dialog).getByRole('button', { name: 'Đóng hộp thoại' }))
    await waitFor(() => expect(screen.queryByRole('dialog')).toBeNull())
  })
})

describe('1.8 chi tiết nhỏ', () => {
  test('script riêng chỉ khi nhóm có audio hoặc video', async () => {
    await open([q(11, 0, { groupId: 1 }), q(12, 1, { groupId: 2 })], [grp(1), grp(2, { audioAssetId: 9 })])
    expect(screen.queryByLabelText(/Script riêng của câu/)).toBeNull()
    await userEvent.click(screen.getByRole('button', { name: /2\. Đề 12/ }))
    expect(await screen.findByLabelText(/Script riêng của câu/)).toBeInTheDocument()
  })

  test('phân loại gập sẵn, tự mở khi có thẻ, tối đa 8 thẻ ngữ pháp', async () => {
    await open([q(11, 0), q(12, 1, { grammarElementCodes: ['G1'] })], [], elements)
    const toggle = screen.getByRole('button', { name: /Phân loại \(không bắt buộc\)/ })
    expect(toggle).toHaveAttribute('aria-expanded', 'false')
    expect(screen.queryByText('Thẻ chủ đề')).toBeNull()
    await userEvent.click(toggle)
    for (let i = 1; i <= 8; i++) await userEvent.click(screen.getByRole('checkbox', { name: `Ngữ pháp ${i}` }))
    expect(screen.getByRole('checkbox', { name: 'Ngữ pháp 9' })).toBeDisabled()
    expect(screen.getByText(/Tối đa 8/)).toBeInTheDocument()
    await userEvent.click(screen.getByRole('button', { name: /2\. Đề 12/ }))
    expect(await screen.findByRole('button', { name: /Phân loại/ })).toHaveAttribute('aria-expanded', 'true')
  })

  test('hộp từ: dán nhanh tách dòng và dấu phẩy, bỏ trống và trùng, cấp id kế tiếp', async () => {
    let items: IdText[] = []
    function Harness() {
      const [v, set] = useState<IdText[]>([{ id: 'w1', text: 'cat' }, { id: 'w2', text: 'dog' }])
      items = v
      return <IdTextList label="Hộp từ" prefix="w" items={v} onChange={set} paste />
    }
    render(<Harness />)
    await userEvent.type(screen.getByLabelText('Dán nhanh hộp từ'), 'bird, cat{enter}  fish {enter}{enter}dog,')
    await userEvent.click(screen.getByRole('button', { name: 'Thêm' }))
    expect(items).toEqual([{ id: 'w1', text: 'cat' }, { id: 'w2', text: 'dog' }, { id: 'w3', text: 'bird' }, { id: 'w4', text: 'fish' }])
  })
})

describe('2.1 từ ngữ GAP_FILL', () => {
  test('nhãn mới và tên ô Ô n kèm id gốc', async () => {
    const layout = { kind: 'TEXT', html: '<p>{s1} and {s2}</p>' }
    await open([q(11, 0, { type: 'GAP_FILL', groupId: 1, payload: { slot: 's2', mode: 'TYPE' }, answerKey: { accepted: [] }, choices: [] })], [grp(1, { layout })])
    expect(screen.getByLabelText('Ô trống đặt ở đâu?')).toBeInTheDocument()
    expect(screen.getByRole('option', { name: 'Trong đề của chính câu này' })).toBeInTheDocument()
    expect(screen.getByRole('option', { name: 'Trong khung dùng chung của nhóm (hộp từ, phiếu, bảng…)' })).toBeInTheDocument()
    expect(screen.getByLabelText('Học viên trả lời bằng cách')).toBeInTheDocument()
    expect(screen.getByRole('option', { name: 'Ô 1 · s1' })).toHaveValue('s1')
  })
})

describe('D-219 cột trái gọn', () => {
  test('menu ⋯ của bài: Thêm phần B tạo phần nằm trong bài, điền sẵn tên', async () => {
    await open([q(11, 0, { groupId: 2 })], [grp(1, { title: 'Ex. 6' }), grp(2, { title: 'Ex. 6A', partId: 1 })])
    expect(screen.queryByRole('button', { name: '+ Thêm câu vào Ex. 6' })).toBeNull()
    expect(screen.getByRole('button', { name: '+ Thêm câu vào Ex. 6A' })).toBeInTheDocument()
    await userEvent.click(screen.getByRole('button', { name: 'Thao tác Ex. 6' }))
    await userEvent.click(screen.getByRole('menuitem', { name: 'Thêm phần B (Ex. 6B)' }))
    expect(screen.getByText('Phần mới trong Ex. 6')).toBeInTheDocument()
    expect(screen.getByLabelText(/^Tên phần/)).toHaveValue('Ex. 6B')
    expect(screen.queryByLabelText('Nằm trong bài')).toBeNull()
  })
  test('mọi câu đều thuộc bài thì không hiện mục câu lẻ', async () => {
    await open([q(11, 0, { groupId: 1 })], [grp(1)])
    expect(screen.queryByText('Câu không thuộc bài nào', { selector: 'p' })).toBeNull()
    expect(screen.getByRole('button', { name: '+ Thêm bài (Ex.)' })).toBeInTheDocument()
  })
  test('bộ chưa có bài: không còn cột xem trước, nút Xem mở mọi câu', async () => {
    await open([q(11, 0), q(12, 1)])
    expect(screen.queryByLabelText('Xem trước')).toBeNull()
    await userEvent.click(screen.getByRole('button', { name: 'Xem câu không thuộc bài nào' }))
    const d = await screen.findByRole('dialog', { name: 'Tất cả câu' })
    expect(within(d).getAllByRole('article')).toHaveLength(2)
  })
})

describe('không mất nội dung chưa lưu', () => {
  const list = () => screen.getByRole('navigation', { name: 'Danh sách câu' })

  test('đang sửa dở mà bấm câu khác: hỏi trước, chọn ở lại thì giữ nguyên', async () => {
    await open([q(11, 0), q(12, 1)])
    await userEvent.type(screen.getByLabelText(/^Hướng dẫn/), 'đang gõ')
    confirmSpy.mockReturnValue(false)
    await userEvent.click(within(list()).getByText('2. Đề 12'))
    expect(confirmSpy).toHaveBeenCalledTimes(1)
    expect(screen.getByLabelText(/^Hướng dẫn/)).toHaveValue('đang gõ')
    await userEvent.click(screen.getByRole('button', { name: 'Quay lại' }))
    expect(screen.getByLabelText(/^Hướng dẫn/)).toHaveValue('đang gõ')
    confirmSpy.mockReturnValue(true)
    await userEvent.click(within(list()).getByText('2. Đề 12'))
    expect(screen.getByLabelText(/^Hướng dẫn/)).toHaveValue('')
  })

  test('chưa sửa gì thì chuyển câu không hỏi', async () => {
    await open([q(11, 0), q(12, 1)])
    await userEvent.click(within(list()).getByText('2. Đề 12'))
    expect(confirmSpy).not.toHaveBeenCalled()
  })

  test('chuyển bài có bài đọc vào bài khác: báo sẽ mất bài đọc, không đồng ý thì không gửi', async () => {
    const patch = vi.fn(() => json(200, grp(2)))
    await open([q(11, 0)], [grp(1), grp(2, { passageHtml: '<p>Đoạn văn</p>' })], [], { [`${C}/groups/2`]: patch })
    await userEvent.click(screen.getByRole('button', { name: 'Thao tác Nhóm 2' }))
    await userEvent.click(await screen.findByRole('menuitem', { name: 'Sửa thông tin Ex' }))
    await userEvent.selectOptions(screen.getByLabelText('Nằm trong bài'), '1')
    confirmSpy.mockReturnValue(false)
    await userEvent.click(screen.getByRole('button', { name: 'Lưu phần' }))
    expect(confirmSpy).toHaveBeenCalledWith(expect.stringContaining('xóa Bài đọc'))
    expect(patch).not.toHaveBeenCalled()
  })

  test('đáp án đã đổi sau khi có người làm: hiện dấu cần chấm lại', async () => {
    await open([q(11, 0, { regradeRequired: true, answerVersion: 2 })])
    expect(screen.getByLabelText('Cần chấm lại')).toBeInTheDocument()
  })
})
