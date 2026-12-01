import { expect, test } from '@playwright/test'
import { mockPractice } from './practiceMock'

// Tester đợt Figma #25: Cam khung PPS ở mobile phải bấm được, không bị thanh dưới (z-20) che (FR-EX-05 gợi ý).
for (const vp of [{ width: 390, height: 844 }, { width: 360, height: 740 }]) {
  test(`khung PPS ${vp.width}x${vp.height}: nút Hỏi Cam nằm trên cùng và mở được gợi ý`, async ({ page }) => {
    await page.setViewportSize(vp)
    await mockPractice(page)
    await page.goto('/bai-tap/7')
    await page.getByRole('button', { name: 'Bắt đầu' }).click()
    const cam = page.getByRole('button', { name: 'Hỏi Cam' })
    await expect(cam).toBeInViewport({ ratio: 1 })
    const onTop = await cam.evaluate((el) => {
      const r = el.getBoundingClientRect()
      return el.contains(document.elementFromPoint(r.x + r.width / 2, r.y + r.height / 2))
    })
    expect(onTop).toBe(true)
    await cam.click({ timeout: 3000 })
    await expect(page.getByRole('region', { name: 'Gợi ý của Cam' })).toBeVisible()
  })
}
