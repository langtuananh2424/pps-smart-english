import { render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { json, mockApi } from '../../testUtils'
import { BonusDialog } from './BonusDialog'
import type { AdminProduct, LevelOption } from './commerceApi'

const level = (courseId: number, courseTitle: string, deliveryMode = 'SELF_PACED') =>
  ({ levelId: courseId * 10, courseId, courseTitle, courseStatus: 'PUBLISHED', deliveryMode }) as LevelOption
const product = { id: 5, type: 'LEVEL', name: 'Gói', levelIds: [10], includedCourseIds: [], choiceCourseIds: [], choiceMax: 0 } as unknown as AdminProduct

afterEach(() => vi.unstubAllGlobals())

test('cài khóa mở sẵn và khóa cho chọn; không liệt kê khóa chính, khóa có lớp', async () => {
  let body: unknown
  mockApi({ '/api/admin/products/5/bonus': (b) => ((body = b), json(200, product)) })
  const onSaved = vi.fn()
  render(
    <QueryClientProvider client={new QueryClient()}>
      <BonusDialog product={product} levels={[level(1, 'Chính'), level(2, 'Viết'), level(3, 'Nói'), level(4, 'Lớp', 'CLASS_BASED')]} onClose={() => {}} onSaved={onSaved} />
    </QueryClientProvider>,
  )
  expect(screen.queryByLabelText('Chính')).toBeNull()
  expect(screen.queryByLabelText('Lớp')).toBeNull()
  await userEvent.selectOptions(screen.getByLabelText('Viết'), 'INCLUDED')
  await userEvent.selectOptions(screen.getByLabelText('Nói'), 'CHOICE')
  await userEvent.clear(screen.getByLabelText('Số khóa được chọn'))
  await userEvent.type(screen.getByLabelText('Số khóa được chọn'), '2')
  await userEvent.click(screen.getByRole('button', { name: 'Lưu thay đổi' }))
  expect(screen.getByRole('alert')).toHaveTextContent('từ 1 đến 1')
  await userEvent.clear(screen.getByLabelText('Số khóa được chọn'))
  await userEvent.type(screen.getByLabelText('Số khóa được chọn'), '1')
  await userEvent.type(screen.getByLabelText('Lý do · Bắt buộc'), 'Khuyến mãi')
  await userEvent.click(screen.getByRole('button', { name: 'Lưu thay đổi' }))
  await waitFor(() => expect(onSaved).toHaveBeenCalled())
  expect(body).toEqual({ includedCourseIds: [2], choiceCourseIds: [3], choiceMax: 1 })
})
