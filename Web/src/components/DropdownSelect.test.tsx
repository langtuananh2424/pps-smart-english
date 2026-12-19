import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { createRef } from 'react'
import { DropdownSelect } from './DropdownSelect'

test('preserves the native form value and change event when choosing with the pointer', async () => {
  const user = userEvent.setup()
  const ref = createRef<HTMLSelectElement>()
  const onChange = vi.fn()
  render(
    <form>
      <label htmlFor="course">Khóa học</label>
      <DropdownSelect id="course" name="course" ref={ref} defaultValue="academic" required onChange={onChange}>
        <option value="academic">Academic English 2</option>
        <optgroup label="Đã khóa" disabled>
          <option value="locked">IELTS Intensive</option>
        </optgroup>
        <option value="foundation">IELTS Foundation</option>
      </DropdownSelect>
    </form>,
  )

  const select = screen.getByRole('combobox', { name: 'Khóa học' })
  expect(ref.current).toBe(select)
  expect(select).toBeRequired()
  expect(select).toHaveValue('academic')

  await user.click(select)
  const list = within(screen.getByRole('listbox', { name: 'Khóa học' }))
  const locked = within(list.getByRole('group', { name: 'Đã khóa' })).getByRole('option')
  expect(locked).toHaveAttribute('aria-disabled', 'true')
  await user.click(locked)
  expect(select).toHaveValue('academic')
  expect(onChange).not.toHaveBeenCalled()

  await user.click(list.getByRole('option', { name: 'IELTS Foundation' }))
  expect(select).toHaveValue('foundation')
  expect(new FormData(ref.current!.form!).get('course')).toBe('foundation')
  expect(onChange).toHaveBeenCalledTimes(1)
  expect(select).toHaveFocus()
  expect(screen.queryByRole('listbox')).not.toBeInTheDocument()
})

test('previews options with the keyboard and commits only on selection', async () => {
  const user = userEvent.setup()
  render(
    <DropdownSelect aria-label="Chọn chủ đề" defaultValue="first">
      <option value="first">Chủ đề A</option>
      <option value="disabled" disabled>Chủ đề B</option>
      <option value="last">Đi lại</option>
    </DropdownSelect>,
  )

  const select = screen.getByRole('combobox', { name: 'Chọn chủ đề' })
  await user.tab()
  await user.keyboard('{ArrowDown}{ArrowDown}')
  let list = within(screen.getByRole('listbox', { name: 'Chọn chủ đề' }))
  expect(select).toHaveAttribute('aria-activedescendant', list.getByRole('option', { name: 'Đi lại' }).id)
  expect(select).toHaveValue('first')
  await user.keyboard('{Escape}')
  expect(select).toHaveValue('first')
  expect(select).toHaveFocus()
  expect(screen.queryByRole('listbox')).not.toBeInTheDocument()

  await user.keyboard('di')
  list = within(screen.getByRole('listbox', { name: 'Chọn chủ đề' }))
  expect(select).toHaveAttribute('aria-activedescendant', list.getByRole('option', { name: 'Đi lại' }).id)
  await user.keyboard('{Enter}')
  expect(select).toHaveValue('last')
  expect(screen.queryByRole('listbox')).not.toBeInTheDocument()
})

test('keeps the open list in its modal and restores normal tab navigation', async () => {
  const user = userEvent.setup()
  render(
    <div role="dialog" aria-modal="true" aria-label="Soạn câu hỏi">
      <DropdownSelect aria-label="Loại câu hỏi" defaultValue="listening">
        <option value="listening">Nghe</option>
        <option value="reading">Đọc</option>
      </DropdownSelect>
      <button type="button">Đóng</button>
    </div>,
  )

  const dialog = within(screen.getByRole('dialog', { name: 'Soạn câu hỏi' }))
  const select = dialog.getByRole('combobox')
  await user.click(select)
  expect(dialog.getByRole('listbox')).toBeInTheDocument()

  await user.tab()
  expect(dialog.getByRole('button', { name: 'Đóng' })).toHaveFocus()
  expect(dialog.queryByRole('listbox')).not.toBeInTheDocument()
  expect(select).toHaveValue('listening')
})
