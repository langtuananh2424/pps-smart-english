import type { RouteObject } from 'react-router'
import { BankEditorPage } from './BankEditorPage'
import { BankListPage } from './BankListPage'

export const bankListRoute: RouteObject = { path: 'ngan-hang', element: <BankListPage /> }
export const bankEditorRoute: RouteObject = { path: 'ngan-hang/:bankId', element: <BankEditorPage /> }
export const bankRoutes: RouteObject[] = [bankListRoute, bankEditorRoute]
