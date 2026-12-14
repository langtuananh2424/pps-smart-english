import { setAccessToken } from '../../../../lib/api'
import { auth, json } from '../../../../testUtils'
import { uploadAudio, uploadImage } from '../questions/upload'

afterEach(() => vi.unstubAllGlobals())

// Thư viện media tìm theo tên tệp gốc nên mọi lần xin permit phải gửi kèm fileName.
test.each([
  ['images', uploadImage, new File(['x'], 'Ảnh bìa.png', { type: 'image/png' }), 'complete'],
  ['audio', uploadAudio, new File(['x'], 'nghe.mp3', { type: 'audio/mpeg' }), 'complete-audio'],
] as const)('permit %s gửi kèm tên tệp gốc', async (kind, fn, file, complete) => {
  setAccessToken(null)
  const bodies: unknown[] = []
  vi.stubGlobal('fetch', async (url: string, init?: RequestInit) => {
    if (url === '/api/auth/refresh') return json(200, auth)
    if (url === `/api/admin/cms/media/${kind}`) {
      bodies.push(JSON.parse(String(init?.body)))
      return json(201, { assetId: 4, url: 'http://storage/up', fields: { key: 'k' }, maxBytes: 1000 })
    }
    if (url === 'http://storage/up') return new Response(null, { status: 204 })
    if (url === `/api/admin/cms/media/4/${complete}`) return json(200, { id: 4 })
    return json(404)
  })
  await fn(file)
  expect(bodies).toEqual([{ contentType: file.type, fileName: file.name }])
})
