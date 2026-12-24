import type { ReactNode } from 'react'

interface Props {
  role: 'radiogroup' | 'group'
  choices: { contentHtml?: string | null }[]
  hint?: ReactNode
  children: ReactNode
}

// Khung các lựa chọn. 2 đến 4 lựa chọn đều có hình thì xếp ngang khi khung đủ rộng (.choice-images trong index.css), còn lại xếp dọc.
export function ChoiceList({ role, choices, hint, children }: Props) {
  const images = choices.length >= 2 && choices.length <= 4 && choices.every((c) => c.contentHtml?.includes('<img'))
  return (
    <div role={role} aria-label="Các lựa chọn" className={`flex flex-col gap-3 ${images ? 'choice-images' : ''}`}>
      {hint}
      <div className="grid grid-cols-1 gap-3">{children}</div>
    </div>
  )
}
