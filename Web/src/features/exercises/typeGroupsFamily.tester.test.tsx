import { render, screen, within } from '@testing-library/react'
import { vi } from 'vitest'
import { TypeGroups } from './TypeGroups'
import type { ExerciseStats, TypeStat } from './types'

// Tester D-193/D-202: GAP_FILL tách một thẻ cho mỗi họ; "Nên luyện" chỉ gắn đúng thẻ của họ yếu nhất, không trùng.
const row = (family: string, accuracy: number): TypeStat => ({ type: 'GAP_FILL', family, questionCount: 5, answered: 5, correct: 1, accuracy })

test('ba thẻ Điền chỗ trống ở ba họ, chỉ một nhãn Nên luyện', () => {
  const err = vi.spyOn(console, 'error').mockImplementation(() => {})
  const stats: ExerciseStats = {
    answered: 15, correct: 3, accuracy: 20, typesPracticed: 3, band: null,
    byType: [row('CHOICE_FILL', 60), row('LISTENING', 10), row('IELTS', 40)],
    weakest: { type: 'GAP_FILL', family: 'LISTENING', accuracy: 10, answered: 5 },
  }
  render(<TypeGroups stats={stats} query="" courseId={1} />)
  const cards = screen.getAllByRole('article')
  expect(cards).toHaveLength(3)
  expect(screen.getAllByText('Nên luyện')).toHaveLength(1)
  const listening = screen.getByRole('heading', { name: /Nghe/ }).parentElement as HTMLElement
  expect(within(listening).getByText('Nên luyện')).toBeInTheDocument()
  expect(err.mock.calls.some((c) => String(c[0]).includes('same key'))).toBe(false)
  err.mockRestore()
})
