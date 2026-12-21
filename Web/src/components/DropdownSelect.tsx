import { Fragment, useCallback, useEffect, useId, useLayoutEffect, useRef, useState, type ComponentPropsWithRef, type KeyboardEvent } from 'react'
import { createPortal } from 'react-dom'
import { Icon } from './Icon'
import { staffIcon } from './staff/icons'

type SelectProps = ComponentPropsWithRef<'select'>
type Option = { index: number; label: string; disabled: boolean }
type OptionGroup = { label?: string; options: Option[] }
type Popup = { host: HTMLElement; pill: HTMLLabelElement | null; label: string; groups: OptionGroup[]; enabled: Option[]; selected: number }

const EDGE = 8
const GAP = 4
const MAX_HEIGHT = 280
const fold = (text: string) => text.normalize('NFD').replace(/[\u0300-\u036f]/g, '').replace(/đ/gi, 'd').toLowerCase()

function readOption(element: Element): Option[] {
  if (!(element instanceof HTMLOptionElement) || element.closest('[hidden]')) return []
  return [{ index: element.index, label: element.label, disabled: element.matches(':disabled') }]
}

function readGroups(select: HTMLSelectElement): OptionGroup[] {
  return Array.from(select.children, (element): OptionGroup => element instanceof HTMLOptGroupElement
    ? { label: element.label, options: Array.from(element.children).flatMap(readOption) }
    : { options: readOption(element) }
  ).filter(({ options }) => options.length > 0)
}

function listLabel(select: HTMLSelectElement) {
  const labels = Array.from(select.labels ?? [], (label) => {
    const copy = label.cloneNode(true) as HTMLLabelElement
    copy.querySelectorAll('select').forEach((element) => element.remove())
    return copy.textContent?.trim()
  }).filter(Boolean).join(' ')
  return select.getAttribute('aria-label') || labels || select.title || 'Lựa chọn'
}

function placeList(select: HTMLSelectElement, list: HTMLDivElement, pill: HTMLLabelElement | null) {
  const anchor = (pill ?? select).getBoundingClientRect()
  const gap = pill ? 0 : GAP
  const viewportWidth = document.documentElement.clientWidth || window.innerWidth
  const viewportHeight = document.documentElement.clientHeight || window.innerHeight
  const width = pill ? anchor.width : Math.min(Math.max(anchor.width, 192), viewportWidth - EDGE * 2)
  list.style.width = `${width}px`
  const height = Math.min(list.scrollHeight + 2, MAX_HEIGHT)
  const below = viewportHeight - anchor.bottom - gap - EDGE
  const above = anchor.top - gap - EDGE
  const placeBelow = below >= height || below >= above
  const maxHeight = Math.max(0, Math.min(height, placeBelow ? below : above))
  const left = pill ? anchor.left : Math.max(EDGE, Math.min(anchor.left, viewportWidth - EDGE - width))
  const top = placeBelow ? anchor.bottom + gap : anchor.top - gap - maxHeight

  // A modal overlay can create the containing block for a fixed descendant.
  const origin = list.getBoundingClientRect()
  list.style.left = `${left - origin.left}px`
  list.style.top = `${top - origin.top}px`
  list.style.maxHeight = `${maxHeight}px`
  const side = placeBelow ? 'below' : 'above'
  list.dataset.dropdownPlacement = side
  if (pill) pill.dataset.dropdownOpen = side
}

export function DropdownSelect(props: SelectProps) {
  if (props.multiple || (props.size ?? 1) > 1) return <select {...props} />
  return <ThemedSelect {...props} />
}

function ThemedSelect({ ref, children, disabled, value, onBlur, onChange, onClick, onKeyDown, onMouseDown, onPointerDown, ...props }: SelectProps) {
  const id = useId()
  const trigger = useRef<HTMLSelectElement>(null)
  const list = useRef<HTMLDivElement>(null)
  const typed = useRef({ text: '', at: 0 })
  const trailingClick = useRef(false)
  const [popup, setPopup] = useState<Popup | null>(null)
  const [active, setActive] = useState(-1)
  const listId = `${id}-list`
  const optionId = (index: number) => `${id}-option-${index}`

  const bindTrigger = useCallback((node: HTMLSelectElement | null) => {
    trigger.current = node
    if (typeof ref === 'function') return ref(node)
    if (ref) ref.current = node
  }, [ref])

  const close = useCallback(() => {
    setPopup(null)
    typed.current = { text: '', at: 0 }
  }, [])

  // Options can change while the form is open, so discard any stale indices.
  useLayoutEffect(close, [children, close, disabled, value])

  useLayoutEffect(() => {
    if (!popup || !trigger.current || !list.current) return
    placeList(trigger.current, list.current, popup.pill)
    return () => { popup.pill?.removeAttribute('data-dropdown-open') }
  }, [popup])

  useLayoutEffect(() => {
    const menu = list.current
    const item = document.getElementById(`${id}-option-${active}`)
    if (!popup || !menu || !item) return
    const bounds = menu.getBoundingClientRect()
    const row = item.getBoundingClientRect()
    if (row.top < bounds.top) menu.scrollTop -= bounds.top - row.top
    else if (row.bottom > bounds.bottom) menu.scrollTop += row.bottom - bounds.bottom
  }, [active, id, popup])

  useEffect(() => {
    if (!popup) return
    const select = trigger.current
    const form = select?.form
    const outside = (e: PointerEvent) => {
      const target = e.target as Node
      if (!(popup.pill ?? select)?.contains(target) && !list.current?.contains(target)) close()
    }
    const scroll = (e: Event) => {
      if (e.target !== list.current) close()
    }
    document.addEventListener('pointerdown', outside, true)
    window.addEventListener('scroll', scroll, true)
    window.addEventListener('resize', close)
    form?.addEventListener('reset', close)
    return () => {
      document.removeEventListener('pointerdown', outside, true)
      window.removeEventListener('scroll', scroll, true)
      window.removeEventListener('resize', close)
      form?.removeEventListener('reset', close)
    }
  }, [popup, close])

  function show(select: HTMLSelectElement): Popup | null {
    if (select.matches(':disabled')) return null
    const groups = readGroups(select)
    if (groups.length === 0) return null
    const next = {
      host: select.closest<HTMLElement>('dialog, [aria-modal="true"]') ?? document.body,
      pill: select.closest<HTMLLabelElement>('label[data-dropdown-anchor="pill"]'),
      label: listLabel(select),
      groups,
      enabled: groups.flatMap(({ options }) => options.filter((option) => !option.disabled)),
      selected: select.selectedIndex,
    }
    setPopup(next)
    return next
  }

  function commit(index: number) {
    const select = trigger.current
    const option = select?.options[index]
    close()
    if (!select || select.matches(':disabled') || !option || option.matches(':disabled') || select.selectedIndex === index) return
    select.selectedIndex = index
    select.dispatchEvent(new Event('input', { bubbles: true }))
    select.dispatchEvent(new Event('change', { bubbles: true }))
  }

  function keydown(e: KeyboardEvent<HTMLSelectElement>) {
    onKeyDown?.(e)
    const { key } = e
    if (key === 'Tab') {
      close()
      return
    }
    if (e.defaultPrevented) return
    if (key === 'Escape' && popup) {
      e.preventDefault()
      e.stopPropagation()
      close()
      return
    }
    if (e.ctrlKey || e.metaKey || e.nativeEvent.isComposing) return
    const confirm = key === 'Enter' || key === ' '
    const arrow = key === 'ArrowDown' || key === 'ArrowUp'
    const text = !e.altKey && !confirm && key.length === 1
    if (!confirm && !arrow && !text && key !== 'Home' && key !== 'End' && key !== 'F4') return

    e.preventDefault()
    if (popup && confirm) return commit(active)
    if (popup && key === 'F4') return close()
    const shown = popup ?? show(e.currentTarget)
    if (!shown) return

    const options = shown.enabled
    const current = options.findIndex((option) => option.index === (popup ? active : shown.selected))
    let next = current >= 0 ? current : key === 'ArrowUp' ? options.length - 1 : 0
    if (key === 'Home') next = 0
    else if (key === 'End') next = options.length - 1
    else if (arrow && popup && current >= 0) {
      next = Math.max(0, Math.min(options.length - 1, current + (key === 'ArrowDown' ? 1 : -1)))
    } else if (text) {
      const letter = fold(key)
      const now = Date.now()
      const last = typed.current
      const prefix = now - last.at < 700 && last.text !== letter ? last.text + letter : letter
      typed.current = { text: prefix, at: now }
      const start = prefix.length === 1 ? current + 1 : Math.max(current, 0)
      const match = [...options.slice(start), ...options.slice(0, start)].find((option) => fold(option.label).startsWith(prefix))
      if (match) {
        setActive(match.index)
        return
      }
    }
    setActive(options[next]?.index ?? -1)
  }

  return (
    <>
      <select
        {...props}
        ref={bindTrigger}
        disabled={disabled}
        value={value}
        aria-haspopup="listbox"
        aria-expanded={popup != null}
        aria-controls={popup ? listId : undefined}
        aria-activedescendant={popup && active >= 0 ? optionId(active) : undefined}
        onPointerDown={(e) => {
          onPointerDown?.(e)
          if (e.button === 0 && e.pointerType === 'mouse') e.preventDefault()
        }}
        onMouseDown={(e) => {
          onMouseDown?.(e)
          if (e.button === 0) e.preventDefault()
        }}
        onClick={(e) => {
          onClick?.(e)
          if (e.defaultPrevented) return
          e.preventDefault()
          if (trailingClick.current) {
            trailingClick.current = false
            return
          }
          const select = e.currentTarget
          select.focus({ preventScroll: true })
          if (popup) return close()
          const shown = show(select)
          if (!shown) return
          setActive(shown.enabled.find((option) => option.index === shown.selected)?.index ?? shown.enabled[0]?.index ?? -1)
        }}
        onKeyDown={keydown}
        onBlur={(e) => {
          close()
          onBlur?.(e)
        }}
        onChange={(e) => {
          if (popup) {
            // A native option selection can emit a click on the select after change.
            trailingClick.current = true
            queueMicrotask(() => { trailingClick.current = false })
          }
          close()
          onChange?.(e)
        }}
      >
        {children}
      </select>
      {popup && createPortal(
        <div
          ref={list}
          id={listId}
          role="listbox"
          aria-labelledby={props['aria-labelledby']}
          aria-label={props['aria-labelledby'] ? undefined : popup.label}
          onMouseDown={(e) => e.preventDefault()}
          data-dropdown-joined={popup.pill ? '' : undefined}
          className="pps-dropdown-list fixed left-0 top-0 z-[70] overflow-y-auto overscroll-contain rounded-sm border border-line-input bg-surface p-1 shadow-lg"
        >
          {popup.groups.map(({ label, options }) => {
            const rows = options.map((option) => {
              const selected = option.index === popup.selected
              return (
                <div
                  key={option.index}
                  id={optionId(option.index)}
                  role="option"
                  aria-selected={selected}
                  aria-disabled={option.disabled || undefined}
                  onClick={() => { if (!option.disabled) commit(option.index) }}
                  className={`flex min-h-12 items-center justify-between gap-2 rounded-[8px] px-3 py-2 text-sm font-semibold md:[@media(pointer:fine)]:min-h-9 ${option.disabled
                    ? 'cursor-default text-ink-muted'
                    : `cursor-pointer hover:bg-subtle ${selected ? 'bg-subtle font-extrabold text-brand-strong' : 'text-ink'} ${option.index === active ? 'ring-1 ring-inset ring-brand-strong' : ''}`
                  }`}
                >
                  <span className="min-w-0 break-words">{option.label}</span>
                  {selected && <Icon src={staffIcon.check} size={16} />}
                </div>
              )
            })
            const key = options[0].index
            return label == null ? <Fragment key={key}>{rows}</Fragment> : (
              <div key={key} role="group" aria-label={label} className="px-1">
                {label && <div aria-hidden="true" className="break-words px-2 pb-1 pt-2 text-xs font-black text-ink-secondary">{label}</div>}
                {rows}
              </div>
            )
          })}
        </div>,
        popup.host,
      )}
    </>
  )
}
