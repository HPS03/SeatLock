import { useEffect, useRef, type ReactNode } from 'react'

export function Dialog({ title, close, busy, children }: {
  title: string; close: () => void; busy?: boolean; children: ReactNode
}) {
  const ref = useRef<HTMLDialogElement>(null)
  useEffect(() => {
    const element = ref.current!
    element.showModal()
    return () => element.close()
  }, [])
  return <dialog ref={ref} aria-labelledby="dialog-title" onCancel={event => {
    event.preventDefault()
    if (!busy) close()
  }}>
    <div className="dialog-head">
      <h2 id="dialog-title">{title}</h2>
      <button className="close" aria-label="Close" disabled={busy} onClick={close}>×</button>
    </div>
    {children}
  </dialog>
}
