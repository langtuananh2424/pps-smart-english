import { api } from './api'
import { setLang } from './lang'

afterEach(() => vi.unstubAllGlobals())

test('mọi request gửi Accept-Language, mặc định vi, đổi được', async () => {
  const f = vi.fn(async () => new Response('{}', { status: 200 }))
  vi.stubGlobal('fetch', f)
  const sent = () => new Headers((f.mock.lastCall as unknown as [string, RequestInit])[1].headers).get('Accept-Language')
  await api('/x')
  expect(sent()).toBe('vi')
  setLang('en')
  await api('/x')
  expect(sent()).toBe('en')
  expect(localStorage.getItem('pps.lang')).toBe('en')
})
