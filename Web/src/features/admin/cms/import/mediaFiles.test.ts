import { matchFile, mediaOnly, toPicked } from './mediaFiles'

const pick = (path: string) => ({ path, file: new File(['x'], path.split('/').pop()!) })

test('ghép tên file trong Excel với file đã chọn', () => {
  const picked = [pick('De 1/audio/Part1.mp3'), pick('De 1/hinh/a.png'), pick('De 1/hinh/cu/a.png'), pick('De 1/Ảnh bìa.png'.normalize('NFD'))]
  expect(matchFile('audio\\part1.mp3', picked)).toBe(picked[0])
  expect(matchFile('./part1.mp3', picked)).toBe(picked[0])
  expect(matchFile('hinh/a.png', picked)).toBe(picked[1])
  expect(matchFile('Ảnh bìa.png', picked)).toBe(picked[3])
  expect(matchFile('thieu.png', picked)).toBeNull()
  expect(() => matchFile('a.png', picked)).toThrow(/Có 2 file khớp/)
})

test('file chọn lẻ không có thư mục thì so theo tên', () => {
  const picked = [pick('part1.mp3')]
  expect(matchFile('audio/part1.mp3', picked)).toBe(picked[0])
})

test('chỉ giữ ảnh, audio, video', () => {
  expect(mediaOnly(toPicked([new File([''], 'de.xlsx'), new File([''], 'A.MP3'), new File([''], 'Thumbs.db')])).map((p) => p.path)).toEqual(['A.MP3'])
})
