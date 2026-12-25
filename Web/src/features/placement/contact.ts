import { z } from 'zod'

// Nhận 0 / 84 / +84 kèm dấu cách, chấm, gạch, ngoặc; đưa về 0xxxxxxxxx (cùng luật backend).
export const normalizePhone = (v: string) => v.replace(/[\s.()-]/g, '').replace(/^\+?84/, '0')

export const contactSchema = z.object({
  fullName: z
    .string()
    .transform((v) => v.trim().replace(/\s+/g, ' '))
    .refine((v) => v.length >= 2 && v.length <= 100 && !/[\p{Cc}\p{Cf}]/u.test(v), 'Họ tên cần 2–100 ký tự'),
  phone: z
    .string()
    .transform(normalizePhone)
    .refine((v) => /^0[35789]\d{8}$/.test(v), 'Số di động không hợp lệ'),
})
