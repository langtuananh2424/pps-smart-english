const FOCUSABLE = 'a[href], button:not([disabled]), input:not([disabled]), select:not([disabled]), textarea:not([disabled]), [contenteditable="true"], [tabindex]:not([tabindex="-1"])'

// Giữ Tab trong lớp trên cùng: đi quá phần tử cuối thì quay về đầu và ngược lại.
export function trapTab(e: KeyboardEvent, layer: Element | null | undefined) {
  if (!layer) return
  const items = [...layer.querySelectorAll<HTMLElement>(FOCUSABLE)].filter((el) => el.checkVisibility?.() ?? true)
  if (!items.length) return
  const first = items[0]
  const last = items[items.length - 1]
  const active = document.activeElement
  const inside = active instanceof Node && layer.contains(active)
  if (e.shiftKey && (!inside || active === first || active === layer)) {
    e.preventDefault()
    last.focus()
  } else if (!e.shiftKey && (!inside || active === last)) {
    e.preventDefault()
    first.focus()
  }
}
