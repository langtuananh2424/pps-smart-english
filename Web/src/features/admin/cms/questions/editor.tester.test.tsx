import { QueryClientProvider } from '@tanstack/react-query'
import { render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { useState } from 'react'
import { createMemoryRouter, RouterProvider } from 'react-router'
import { setAccessToken } from '../../../../lib/api'
import { makeQueryClient } from '../../../../lib/queryClient'
import { json, mockApi } from '../../../../testUtils'
import { IdTextList, type IdText } from './fields'
import { bankRoutes } from './routes'
import { plainText, questionTitle } from './util'

// Tester #160: XSS khi rút gọn đề, groupId của câu mới trong nhóm, dán từ, nhánh Hủy, hộp thoại thuộc tính bộ, nhóm dạng câu rỗng.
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

async function open(questions: object[], groups: object[] = [], extra: Record<string, (b: unknown) => Response> = {}) {
  mockApi({ [`${C}/banks/5`]: () => json(200, { bank, questions, groups }), [`${C}/grammar-elements`]: () => json(200, []), ...extra })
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
afterEach(() => {
  vi.unstubAllGlobals()
  delete (window as unknown as Record<string, unknown>).__xss
})

describe('rút gọn đề trong danh sách không chạy HTML', () => {
  const evil = '<img src=x onerror="window.__xss=1"><script>window.__xss=2</script><p>Chọn <b>đáp án</b></p><svg onload="window.__xss=3"></svg>'

  test('plainText/questionTitle chỉ lấy chữ, không chạy onerror/script/onload', async () => {
    expect(plainText(evil)).toBe('window.__xss=2Chọn đáp án')
    expect(questionTitle({ promptHtml: '<p> </p>', prompt: '', instruction: '  Nghe rồi chọn ' })).toBe('Nghe rồi chọn')
    expect(questionTitle({ promptHtml: null, prompt: '', instruction: null })).toBe('(Chưa có đề)')
    await new Promise((r) => setTimeout(r, 20))
    expect((window as unknown as Record<string, unknown>).__xss).toBeUndefined()
  })

  test('danh sách câu hiện chữ thuần, không có thẻ img/script/svg', async () => {
    await open([q(11, 0, { promptHtml: evil, prompt: '' })])
    const nav = screen.getByRole('navigation', { name: 'Danh sách câu' })
    expect(within(nav).getByRole('button', { name: /1\. .*Chọn đáp án/ })).toBeInTheDocument()
    expect(nav.querySelector('img,script,svg[onload]')).toBeNull()
    expect((window as unknown as Record<string, unknown>).__xss).toBeUndefined()
  })
})

describe('câu mới trong nhóm', () => {
  test('POST gửi groupId của nhóm đã bấm "+ Thêm câu vào nhóm"', async () => {
    const bodies: Record<string, unknown>[] = []
    await open([q(11, 0)], [grp(1), grp(2)], {
      [`${C}/banks/5/questions`]: (b) => {
        bodies.push(b as Record<string, unknown>)
        return json(201, q(13, 1, { groupId: 2 }))
      },
    })
    await userEvent.click(screen.getAllByRole('button', { name: '+ Thêm câu vào nhóm' })[1])
    await userEvent.type(screen.getByLabelText('Đề bài'), 'Câu trong nhóm')
    await userEvent.type(screen.getByLabelText('Nội dung lựa chọn 1'), 'is')
    await userEvent.type(screen.getByLabelText('Nội dung lựa chọn 2'), 'are')
    await userEvent.click(screen.getAllByRole('radio', { name: 'Đúng' })[0])
    await userEvent.click(screen.getAllByRole('button', { name: 'Lưu câu hỏi' })[0])
    await waitFor(() => expect(bodies).toHaveLength(1))
    expect(bodies[0]).toMatchObject({ groupId: 2 })
  })

  test('đang soạn câu mới nhóm 1 mà bấm nút của nhóm 2: form mở lại với nhóm 2', async () => {
    await open([q(11, 0)], [grp(1), grp(2)])
    await userEvent.click(screen.getAllByRole('button', { name: '+ Thêm câu vào nhóm' })[0])
    expect(screen.getByLabelText('Nhóm câu')).toHaveValue('1')
    await userEvent.click(screen.getAllByRole('button', { name: '+ Thêm câu vào nhóm' })[1])
    expect(screen.getByLabelText('Nhóm câu')).toHaveValue('2')
    expect(screen.getAllByText('Câu mới (chưa lưu)')).toHaveLength(1)
  })
})

describe('Hủy có thay đổi', () => {
  test('không đồng ý bỏ thay đổi thì giữ nguyên form và chữ đã gõ', async () => {
    await open([q(11, 0)])
    const hd = screen.getByLabelText('Hướng dẫn (hiện phía trên câu)')
    await userEvent.type(hd, 'abc')
    confirmSpy.mockReturnValueOnce(false)
    await userEvent.click(screen.getByRole('button', { name: 'Hủy' }))
    expect(confirmSpy).toHaveBeenCalledWith('Bỏ thay đổi?')
    expect(screen.getByLabelText('Hướng dẫn (hiện phía trên câu)')).toHaveValue('abc')
  })

  test('chưa sửa gì thì Hủy không hỏi', async () => {
    await open([q(11, 0)])
    await userEvent.click(screen.getByRole('button', { name: 'Hủy' }))
    expect(confirmSpy).not.toHaveBeenCalled()
  })
})

describe('dán nhanh hộp từ: biên', () => {
  function mountList(initial: IdText[]) {
    const ref: { items: IdText[] } = { items: initial }
    function Harness() {
      const [v, set] = useState<IdText[]>(initial)
      ref.items = v
      return <IdTextList label="Hộp từ" prefix="w" items={v} onChange={set} paste />
    }
    render(<Harness />)
    return ref
  }

  test('id cũ không liên tục: id mới không trùng; trùng có khoảng trắng hai đầu bị bỏ', async () => {
    const ref = mountList([{ id: 'w2', text: 'cat' }, { id: 'w3', text: 'dog' }])
    await userEvent.type(screen.getByLabelText('Dán nhanh hộp từ'), ' cat ,bird,fish,bird')
    await userEvent.click(screen.getByRole('button', { name: 'Thêm' }))
    const ids = ref.items.map((x) => x.id)
    expect(new Set(ids).size).toBe(ids.length)
    expect(ref.items.map((x) => x.text)).toEqual(['cat', 'dog', 'bird', 'fish'])
  })

  test('chỉ toàn dấu phẩy/khoảng trắng: nút Thêm tắt; toàn từ trùng thì không thêm gì', async () => {
    const ref = mountList([{ id: 'w1', text: 'cat' }, { id: 'w2', text: 'dog' }])
    const box = screen.getByLabelText('Dán nhanh hộp từ')
    await userEvent.type(box, '   ')
    expect(screen.getByRole('button', { name: 'Thêm' })).toBeDisabled()
    await userEvent.clear(box)
    await userEvent.type(box, 'cat,dog')
    await userEvent.click(screen.getByRole('button', { name: 'Thêm' }))
    expect(ref.items).toHaveLength(2)
    expect(box).toHaveValue('')
  })
})

describe('chọn dạng câu', () => {
  test('không có nhóm dạng câu rỗng; bộ không phải IELTS không có nhóm IELTS', async () => {
    await open([q(11, 0)])
    const select = screen.getByLabelText('Dạng câu')
    const groups = [...select.querySelectorAll('optgroup')]
    expect(groups.length).toBeGreaterThan(0)
    for (const g of groups) expect(g.querySelectorAll('option').length).toBeGreaterThan(0)
    expect(groups.map((g) => g.label)).not.toContain('IELTS')
  })
})

describe('hộp thoại Thuộc tính bộ', () => {
  test('tiêu đề không lặp hai lần trong hộp thoại', async () => {
    await open([q(11, 0)])
    await userEvent.click(screen.getByRole('button', { name: 'Thuộc tính bộ' }))
    const dialog = await screen.findByRole('dialog', { name: 'Thuộc tính bộ câu hỏi' })
    expect(within(dialog).getAllByText('Thuộc tính bộ câu hỏi')).toHaveLength(1)
  })

  test('Esc khi đã sửa và không đồng ý: hộp vẫn mở, giữ chữ', async () => {
    await open([q(11, 0)])
    await userEvent.click(screen.getByRole('button', { name: 'Thuộc tính bộ' }))
    const dialog = await screen.findByRole('dialog', { name: 'Thuộc tính bộ câu hỏi' })
    await userEvent.type(within(dialog).getByLabelText('Tên bộ câu hỏi'), ' X')
    confirmSpy.mockReturnValueOnce(false)
    await userEvent.click(within(dialog).getByRole('button', { name: 'Hủy' }))
    expect(screen.getByRole('dialog')).toBeInTheDocument()
    expect(within(dialog).getByLabelText('Tên bộ câu hỏi')).toHaveValue('Bộ A X')
  })
})
