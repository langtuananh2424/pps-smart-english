import type { RouteObject } from 'react-router'
import { MyClassesPage } from './MyClassesPage'
import { MySchedulePage } from './MySchedulePage'

/** Màn học viên "Lớp của tôi" (#59, #60, D-180). Nằm trong AppShell. */
export const myClassRoutes: RouteObject[] = [
  { path: '/lop-cua-toi', element: <MyClassesPage /> },
  { path: '/lop-cua-toi/lich', element: <MySchedulePage /> },
]
