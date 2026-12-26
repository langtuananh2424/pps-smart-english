import type { RouteObject } from 'react-router'
import { ImportPage } from './ImportPage'

// Backend kiểm quyền theo loại bộ câu hỏi khi nhập.
export const importRoutes: RouteObject[] = [{ path: 'ngan-hang/:bankId/nhap-hang-loat', element: <ImportPage /> }]
