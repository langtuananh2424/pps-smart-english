import { QueryClientProvider } from '@tanstack/react-query'
import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { createMemoryRouter, RouterProvider } from 'react-router'
import { setAccessToken } from '../../../../lib/api'
import { makeQueryClient } from '../../../../lib/queryClient'
import { json } from '../../../../testUtils'
import { uploadMedia } from '../media/uploadMedia'
import { matchFile, uploadRefs, type Picked } from './mediaFiles'
import { importRoutes } from './routes'

// Tester D-252: ghép file, tải lên lỗi giữa chừng, bộ nhớ đã tải, chuyển tab.
vi.mock('../media/uploadMedia', async (orig) => ({ ...(await orig<object>()), uploadMedia: vi.fn() }))
const upload = vi.mocked(uploadMedia)

const pick = (path: string, body = 'x', lastModified = 1): Picked => ({ path, file: new File([body], path.split('/').pop()!, { lastModified }) })
const BASE = '/api/admin/cms/banks/5'
let previews: { hasMedia: boolean }[] = []

beforeEach(() => {
  setAccessToken(null)
  previews = []
  upload.mockReset()
  vi.stubGlobal('fetch', async (url: string, init: RequestInit = {}) => {
    if (url === BASE) return json(200, { bank: { id: 5, title: 'Bộ' }, questions: [], groups: [], topicLessons: [] })
    if (url === `${BASE}/imports`) return json(200, [])
    if (url === `${BASE}/imports/preview`) {
      const hasMedia = (init.body as FormData).has('media')
      previews.push({ hasMedia })
      return json(200, { source: 'JSON', total: 0, valid: 0, invalid: 0, warnings: [], created: 0, updated: 0, skipped: 0, pkg: {}, rows: [], mediaFiles: hasMedia ? [] : ['a.mp3'] })
    }
    return json(404)
  })
})
afterEach(() => vi.unstubAllGlobals())

function mount() {
  const router = createMemoryRouter([{ path: '/quan-tri/cms', children: importRoutes }], { initialEntries: ['/quan-tri/cms/ngan-hang/5/nhap-hang-loat'] })
  render(
    <QueryClientProvider client={makeQueryClient()}>
      <RouterProvider router={router} />
    </QueryClientProvider>,
  )
}
const inDir = (path: string) => Object.defineProperty(new File(['x'], path.split('/').pop()!), 'webkitRelativePath', { value: path })

test('lỗi giữa chừng: báo đúng file, thử lại không tải lại file đã xong', async () => {
  const picked = [pick('mid/1.mp3'), pick('mid/2.mp3')]
  upload.mockResolvedValueOnce(1).mockRejectedValueOnce(new TypeError('network'))
  await expect(uploadRefs(['1.mp3', '2.mp3'], picked, () => {})).rejects.toThrow(/^mid\/2\.mp3: /)
  upload.mockResolvedValueOnce(2)
  await expect(uploadRefs(['1.mp3', '2.mp3'], picked, () => {})).resolves.toEqual({ '1.mp3': 1, '2.mp3': 2 })
  expect(upload).toHaveBeenCalledTimes(3)
})

test('hai cách ghi cùng một file chỉ tải một lần', async () => {
  upload.mockResolvedValue(7)
  expect(await uploadRefs(['x/s.mp3', 'S.MP3'], [pick('same/x/s.mp3')], () => {})).toEqual({ 'x/s.mp3': 7, 'S.MP3': 7 })
  expect(upload).toHaveBeenCalledTimes(1)
})

test('file đổi nội dung thì tải lại', async () => {
  upload.mockResolvedValueOnce(1).mockResolvedValueOnce(2)
  await uploadRefs(['c.mp3'], [pick('chg/c.mp3', 'x', 1)], () => {})
  expect(await uploadRefs(['c.mp3'], [pick('chg/c.mp3', 'y', 2)], () => {})).toEqual({ 'c.mp3': 2 })
})

// Hai thư mục khác nhau cùng tên, cùng đường dẫn con, cùng cỡ và giờ sửa (giải nén zip, file do công cụ sinh).
test('bộ khác có file cùng đường dẫn, cùng cỡ, cùng giờ sửa: không dùng nhầm media của bộ trước', async () => {
  upload.mockResolvedValueOnce(1).mockResolvedValueOnce(2)
  await uploadRefs(['audio/part1.wav'], [pick('De/audio/part1.wav', 'aaaa', 1000)], () => {})
  expect(await uploadRefs(['audio/part1.wav'], [pick('De/audio/part1.wav', 'bbbb', 1000)], () => {})).toEqual({ 'audio/part1.wav': 2 })
})

test('file chọn lẻ: hai thư mục khác nhau trong Excel không được cùng nhận một file', async () => {
  upload.mockResolvedValue(9)
  await expect(uploadRefs(['bai1/a.png', 'bai2/a.png'], [pick('a.png')], () => {})).rejects.toThrow()
})

test('file nhiều khớp báo lỗi trước khi tải bất kỳ file nào', async () => {
  await expect(uploadRefs(['ok.mp3', 'a.png'], [pick('D/ok.mp3'), pick('D/1/a.png'), pick('D/2/a.png')], () => {})).rejects.toThrow(/Có 2 file khớp/)
  expect(upload).not.toHaveBeenCalled()
})

test('tên có ký tự đặc biệt của regex vẫn so đúng chữ', () => {
  const p = [pick('D/a(1)+.png'), pick('D/aa1.png')]
  expect(matchFile('a(1)+.png', p)).toBe(p[0])
  expect(matchFile('a.1.png', p)).toBeNull()
})

test('chọn thư mục mới có nhiều file Excel: không giữ ngầm file Excel của thư mục cũ', async () => {
  mount()
  await userEvent.click(await screen.findByRole('button', { name: 'Excel / Word' }))
  await userEvent.upload(screen.getByLabelText('Chọn thư mục'), [inDir('De1/de1.xlsx'), inDir('De1/a.mp3')])
  expect(screen.getByText('de1.xlsx')).toBeInTheDocument()
  await userEvent.upload(screen.getByLabelText('Chọn thư mục'), [inDir('De2/x.xlsx'), inDir('De2/y.xlsx'), inDir('De2/a.mp3')])
  expect(screen.getByRole('alert')).toHaveTextContent('nhiều file Excel')
})

test('chuyển tab rồi quay lại: media đã chọn còn hiện số lượng, Dán nhanh không gửi media', async () => {
  mount()
  await userEvent.click(await screen.findByRole('button', { name: 'Excel / Word' }))
  await userEvent.upload(screen.getByLabelText('Chọn thư mục'), [inDir('De/a.mp3')])
  await userEvent.click(screen.getByRole('button', { name: 'Dán nhanh' }))
  await userEvent.click(screen.getByRole('button', { name: 'Chèn ví dụ' }))
  await userEvent.click(screen.getByRole('button', { name: 'Excel / Word' }))
  expect(screen.getByText('1 file media')).toBeInTheDocument()
  await userEvent.click(screen.getByRole('button', { name: 'Dán nhanh' }))
  await userEvent.click(screen.getByRole('button', { name: 'Kiểm tra dữ liệu' }))
  await vi.waitFor(() => expect(previews).toEqual([{ hasMedia: false }]))
  expect(upload).not.toHaveBeenCalled()
})
