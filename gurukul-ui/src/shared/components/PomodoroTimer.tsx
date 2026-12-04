import { useEffect, useState } from 'react'

const FOCUS_SECS = 25 * 60
const BREAK_SECS = 5 * 60

export function PomodoroTimer() {
  const [mode, setMode] = useState<'FOCUS' | 'BREAK'>('FOCUS')
  const [secondsLeft, setSecondsLeft] = useState(FOCUS_SECS)
  const [running, setRunning] = useState(false)

  useEffect(() => {
    if (!running) return
    const id = window.setInterval(() => {
      setSecondsLeft((prev) => {
        if (prev <= 1) {
          const nextMode = mode === 'FOCUS' ? 'BREAK' : 'FOCUS'
          setMode(nextMode)
          setRunning(false)
          return nextMode === 'FOCUS' ? FOCUS_SECS : BREAK_SECS
        }
        return prev - 1
      })
    }, 1000)
    return () => window.clearInterval(id)
  }, [running, mode])

  const mins = String(Math.floor(secondsLeft / 60)).padStart(2, '0')
  const secs = String(secondsLeft % 60).padStart(2, '0')

  return (
    <div className="hidden xl:inline-flex items-center gap-1.5 rounded-lg border border-outline-variant bg-surface-low px-2.5 py-1 text-xs">
      <span className="font-mono font-semibold text-ink">
        {mode === 'FOCUS' ? '🍅' : '☕'} {mins}:{secs}
      </span>
      <button
        type="button"
        onClick={() => setRunning((r) => !r)}
        className="rounded px-1.5 py-0.5 text-[11px] font-semibold text-brand hover:bg-surface-container cursor-pointer"
      >
        {running ? 'Pause' : 'Start'}
      </button>
      <button
        type="button"
        onClick={() => {
          setRunning(false)
          setSecondsLeft(mode === 'FOCUS' ? FOCUS_SECS : BREAK_SECS)
        }}
        className="rounded px-1 py-0.5 text-[11px] text-ink-muted hover:text-ink cursor-pointer"
        title="Reset Timer"
      >
        ↺
      </button>
    </div>
  )
}
