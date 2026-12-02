import type { RouteObject } from 'react-router'
import { PracticeSetFormPage } from './PracticeSetFormPage'
import { PracticeSetListPage } from './PracticeSetListPage'

// Đề luyện tập (#113): gắn dưới /quan-tri/cms, quyền cms.content do route cha kiểm.
export const practiceSetRoutes: RouteObject[] = [
  { path: 'luyen-tap', element: <PracticeSetListPage /> },
  { path: 'luyen-tap/moi', element: <PracticeSetFormPage /> },
  { path: 'luyen-tap/:id', element: <PracticeSetFormPage /> },
]
