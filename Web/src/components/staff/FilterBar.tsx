// Hàng bộ lọc: một dòng, xuống dòng trên mobile; `actions` nằm bên phải.
//   <FilterBar actions={<Button icon={staffIcon.download}>Xuất</Button>}>
//     <SearchInput/> <Select/>
//   </FilterBar>
import type { ReactNode } from 'react'

export function FilterBar({ children, actions }: { children: ReactNode; actions?: ReactNode }) {
  return (
    <div className="flex flex-col gap-2 md:flex-row md:flex-wrap md:items-center">
      <div className="flex min-w-0 flex-wrap items-center gap-2 md:flex-1">{children}</div>
      {actions && <div className="flex flex-wrap items-center justify-end gap-2">{actions}</div>}
    </div>
  )
}
