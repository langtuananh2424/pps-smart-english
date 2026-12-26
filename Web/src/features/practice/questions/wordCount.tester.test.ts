import { describe, expect, test } from 'vitest'
import { wordCount } from './FillText'

// Cùng bảng với Backend TextMatchEdgeTest.wordCountParityTableWithWeb: lệch là cảnh báo maxWords khác kết quả chấm (D-202 mục 4.1).
const rows: [string, boolean, number][] = [
  ['Ice   cream . ?', false, 2],
  ['  went.', false, 1],
  ['a . b', false, 3],
  ['a . b', true, 2],
  ['Do ; not .', true, 2],
  ['Do ; not .', false, 3],
  ['Mr. Smith', true, 2],
  ['　x y z\u0085', false, 3],
  [' . , ! ? ; : ', false, 6],
  [' ; ', false, 1],
  [' ; ', true, 0],
  ['😀 ok!', false, 2],
  ['don’t stop', false, 2],
  ['x​y', false, 1],
]

describe('wordCount khớp TextMatch.wordCount ở backend', () => {
  test.each(rows)('%j (dropPunct=%s) = %i', (raw, dropPunct, n) => {
    expect(wordCount(raw, dropPunct)).toBe(n)
  })

  test('chuỗi rỗng và chuỗi dài 2000 ký tự toàn khoảng trắng/dấu câu', () => {
    expect(wordCount('')).toBe(0)
    expect(wordCount(' . ,\t!'.repeat(400))).toBe(1200)
    expect(wordCount('a  '.repeat(666))).toBe(666)
  })
})
