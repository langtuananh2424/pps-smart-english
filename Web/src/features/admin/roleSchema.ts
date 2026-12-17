import { z } from 'zod'

export const roleNameSchema = z.string().trim().min(1, 'Vui lòng nhập tên vai trò').max(100, 'Tên tối đa 100 ký tự')
