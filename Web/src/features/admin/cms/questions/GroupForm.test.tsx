import { QueryClientProvider } from '@tanstack/react-query'
import { cleanup, render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { setAccessToken } from '../../../../lib/api'
import { makeQueryClient } from '../../../../lib/queryClient'
import { json, mockApi } from '../../../../testUtils'
import { GroupForm } from './GroupForm'
import type { GroupView } from './types'
import { uploadVideo } from './upload'

vi.mock('./RichText', () => ({
  RichText: ({ label }: { label: string }) => <textarea aria-label={label} />,
}))
vi.mock('./upload', () => ({ uploadAudio: vi.fn(), uploadVideo: vi.fn() }))

const saved = (over: Partial<GroupView> = {}): GroupView => ({
  id: 3, bankId: 5, sortOrder: 0, title: null, instruction: null, passageHtml: null, audioAssetId: null, audioDurationMs: null,
  transcriptHtml: null, videoAssetId: null, videoYoutubeId: null, ...over,
})

function setup(group: GroupView | null, body: { current?: unknown }, extra: Partial<React.ComponentProps<typeof GroupForm>> = {}) {
  const calls = mockApi({
    '/api/admin/cms/banks/5/groups': (_u, init) => { body.current = JSON.parse(String(init?.body)); return json(201, saved()) },
    '/api/admin/cms/groups/3': (_u, init) => { body.current = JSON.parse(String(init?.body)); return json(200, saved()) },
  })
  render(
    <QueryClientProvider client={makeQueryClient()}>
      <GroupForm bankId={5} group={group} nextSortOrder={0} onSaved={() => {}} onDeleted={() => {}} {...extra} />
    </QueryClientProvider>,
  )
  return calls
}

beforeEach(() => setAccessToken(null))

describe('GroupForm video', () => {
  test('tải mp4 có tiến trình rồi gửi videoAssetId, link YouTube rỗng', async () => {
    vi.mocked(uploadVideo).mockImplementation(async (_f, onProgress) => { onProgress(40); return { id: 77 } })
    const body: { current?: unknown } = {}
    setup(null, body)
    await userEvent.click(screen.getByRole('checkbox', { name: 'Video' }))
    await userEvent.upload(screen.getByLabelText('Tệp video'), new File(['x'], 'v.mp4', { type: 'video/mp4' }))
    expect(await screen.findByText('Đã gắn video.')).toBeInTheDocument()
    await userEvent.click(screen.getByRole('button', { name: 'Lưu bài' }))
    await waitFor(() => expect(body.current).toMatchObject({ videoAssetId: 77, videoYoutube: '' }))
  })

  test('dán link YouTube gỡ video file và gửi link', async () => {
    const body: { current?: unknown } = {}
    setup(saved({ videoAssetId: 9 }), body)
    expect(screen.getByText('Đã gắn video.')).toBeInTheDocument()
    await userEvent.type(screen.getByLabelText('Link YouTube'), 'https://youtu.be/dQw4w9WgXcQ')
    expect(screen.queryByText('Đã gắn video.')).not.toBeInTheDocument()
    await userEvent.click(screen.getByRole('button', { name: 'Lưu bài' }))
    await waitFor(() => expect(body.current).toMatchObject({ videoAssetId: null, videoYoutube: 'https://youtu.be/dQw4w9WgXcQ' }))
  })

  test('tải video lỗi hiện thông báo và không gắn video', async () => {
    vi.mocked(uploadVideo).mockRejectedValue(new Error('Tệp vượt quá 100 MB.'))
    setup(null, {})
    await userEvent.click(screen.getByRole('checkbox', { name: 'Video' }))
    await userEvent.upload(screen.getByLabelText('Tệp video'), new File(['x'], 'v.mp4', { type: 'video/mp4' }))
    expect(await screen.findByText('Tệp vượt quá 100 MB.')).toBeInTheDocument()
    expect(screen.queryByText('Đã gắn video.')).not.toBeInTheDocument()
  })
})

describe('GroupForm Phần (D-182)', () => {
  const part = saved({ id: 2, title: 'Part 1' })
  test('chỉ khi sửa mới có ô Nằm trong bài; tạo mới hoặc bộ không có bài khác thì không', () => {
    setup(saved(), {}, { groups: [part, saved()] })
    expect(screen.getByLabelText('Nằm trong bài')).toBeInTheDocument()
    cleanup()
    setup(null, {}, { groups: [part] })
    expect(screen.queryByLabelText('Nằm trong bài')).toBeNull()
    cleanup()
    setup(saved(), {}, { groups: [saved()] })
    expect(screen.queryByLabelText('Nằm trong bài')).toBeNull()
  })
  test('chọn Phần thì ẩn bài đọc và gửi partId', async () => {
    const body: { current?: unknown } = {}
    setup(saved(), body, { groups: [part, saved()], ielts: true, listening: true })
    expect(screen.getByLabelText('Số lần nghe (để trống = theo bộ)')).toBeInTheDocument()
    await userEvent.selectOptions(screen.getByLabelText('Nằm trong bài'), '2')
    expect(screen.queryByLabelText('Bài đọc')).toBeNull()
    expect(screen.queryByLabelText('Số lần nghe (để trống = theo bộ)')).toBeNull()
    await userEvent.click(screen.getByRole('button', { name: 'Lưu phần' }))
    await waitFor(() => expect(body.current).toMatchObject({ partId: 2, playLimit: null, passageHtml: '' }))
  })
  test('Phần đã có con thì ẩn ô Nằm trong bài', () => {
    setup(part, {}, { groups: [part, saved({ id: 4, partId: 2 })], ielts: true })
    expect(screen.queryByLabelText('Nằm trong bài')).toBeNull()
  })
})

describe('GroupForm mục dùng chung (D-219)', () => {
  test('bài mới chưa hiện ô nào, tích mục nào hiện mục đó', async () => {
    setup(null, {})
    for (const l of ['Bài đọc', 'Tệp audio', 'Link YouTube', 'Kiểu']) expect(screen.queryByLabelText(l, { selector: 'textarea, input:not([type=checkbox]), select' })).toBeNull()
    await userEvent.click(screen.getByRole('checkbox', { name: 'Audio' }))
    expect(screen.getByLabelText('Tệp audio')).toBeInTheDocument()
    expect(screen.getByLabelText('Script của bài (chỉ dùng cho Luyện ép bài Nghe)')).toBeInTheDocument()
    expect(screen.queryByLabelText('Tệp video')).toBeNull()
  })
  test('bài đã có bài đọc thì tích sẵn; bỏ tích hỏi lại, đồng ý thì gửi rỗng để gỡ', async () => {
    const confirm = vi.spyOn(window, 'confirm').mockReturnValueOnce(false).mockReturnValueOnce(true)
    const body: { current?: unknown } = {}
    setup(saved({ passageHtml: '<p>Đoạn văn</p>' }), body)
    const tick = screen.getByRole('checkbox', { name: 'Bài đọc' })
    expect(tick).toBeChecked()
    await userEvent.click(tick)
    expect(tick).toBeChecked() // từ chối thì giữ nguyên
    await userEvent.click(tick)
    expect(tick).not.toBeChecked()
    await userEvent.click(screen.getByRole('button', { name: 'Lưu bài' }))
    await waitFor(() => expect(body.current).toMatchObject({ passageHtml: '' }))
    confirm.mockRestore()
  })
  test('phần A, B chỉ có mục hộp từ, bảng, sơ đồ', () => {
    setup(null, {}, { groups: [saved({ id: 2, title: 'Ex. 6' })], defaultPartId: 2 })
    expect(screen.getAllByRole('checkbox')).toHaveLength(1)
    expect(screen.getByRole('checkbox', { name: 'Hộp từ, bảng, sơ đồ' })).not.toBeChecked()
  })
})
