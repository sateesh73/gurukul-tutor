import { useCallback, useEffect, useRef, useState, type PointerEvent as ReactPointerEvent } from 'react'
import { studioApi } from './studioApi'

type Tool = 'pen' | 'line' | 'rect' | 'circle' | 'arrow' | 'text' | 'eraser'

interface Point {
  x: number
  y: number
}

interface DrawElement {
  id: string
  tool: Tool
  color: string
  width: number
  points?: Point[]
  start?: Point
  end?: Point
  text?: string
}

interface Props {
  roomId: string
  roomName: string
  role: string
}

const COLORS = [
  '#14b8a6', // Gurukul teal
  '#f59e0b', // Amber
  '#ef4444', // Coral
  '#38bdf8', // Sky
  '#a78bfa', // Violet
  '#34d399', // Emerald
  '#f8fafc', // White
  '#1e293b', // Slate
]

const STROKE_WIDTHS = [2, 4, 8]

function drawElement(ctx: CanvasRenderingContext2D, el: DrawElement, isDark: boolean) {
  ctx.save()
  ctx.strokeStyle = el.tool === 'eraser' ? (isDark ? '#0b1215' : '#f8fafc') : el.color
  ctx.fillStyle = el.color
  ctx.lineWidth = el.tool === 'eraser' ? el.width * 4 : el.width
  ctx.lineCap = 'round'
  ctx.lineJoin = 'round'

  if ((el.tool === 'pen' || el.tool === 'eraser') && el.points && el.points.length > 0) {
    ctx.beginPath()
    ctx.moveTo(el.points[0].x, el.points[0].y)
    for (let i = 1; i < el.points.length; i++) {
      ctx.lineTo(el.points[i].x, el.points[i].y)
    }
    if (el.points.length === 1) {
      ctx.lineTo(el.points[0].x + 0.1, el.points[0].y + 0.1)
    }
    ctx.stroke()
  } else if (el.tool === 'line' && el.start && el.end) {
    ctx.beginPath()
    ctx.moveTo(el.start.x, el.start.y)
    ctx.lineTo(el.end.x, el.end.y)
    ctx.stroke()
  } else if (el.tool === 'arrow' && el.start && el.end) {
    const headLen = Math.max(10, el.width * 3)
    const angle = Math.atan2(el.end.y - el.start.y, el.end.x - el.start.x)
    ctx.beginPath()
    ctx.moveTo(el.start.x, el.start.y)
    ctx.lineTo(el.end.x, el.end.y)
    ctx.lineTo(el.end.x - headLen * Math.cos(angle - Math.PI / 6), el.end.y - headLen * Math.sin(angle - Math.PI / 6))
    ctx.moveTo(el.end.x, el.end.y)
    ctx.lineTo(el.end.x - headLen * Math.cos(angle + Math.PI / 6), el.end.y - headLen * Math.sin(angle + Math.PI / 6))
    ctx.stroke()
  } else if (el.tool === 'rect' && el.start && el.end) {
    ctx.strokeRect(
      el.start.x,
      el.start.y,
      el.end.x - el.start.x,
      el.end.y - el.start.y,
    )
  } else if (el.tool === 'circle' && el.start && el.end) {
    const rx = Math.abs(el.end.x - el.start.x) / 2
    const ry = Math.abs(el.end.y - el.start.y) / 2
    const cx = (el.start.x + el.end.x) / 2
    const cy = (el.start.y + el.end.y) / 2
    ctx.beginPath()
    ctx.ellipse(cx, cy, Math.max(1, rx), Math.max(1, ry), 0, 0, Math.PI * 2)
    ctx.stroke()
  } else if (el.tool === 'text' && el.start && el.text) {
    ctx.font = `${Math.max(14, el.width * 4 + 10)}px Inter, system-ui, sans-serif`
    ctx.fillText(el.text, el.start.x, el.start.y)
  }

  ctx.restore()
}

export function GurukulWhiteboard({ roomId, roomName, role }: Props) {
  const canvasRef = useRef<HTMLCanvasElement | null>(null)
  const [tool, setTool] = useState<Tool>('pen')
  const [color, setColor] = useState('#14b8a6')
  const [strokeWidth, setStrokeWidth] = useState(4)
  const [showGrid, setShowGrid] = useState(true)
  const [darkCanvas, setDarkCanvas] = useState(true)
  const [elements, setElements] = useState<DrawElement[]>([])
  const [redoStack, setRedoStack] = useState<DrawElement[][]>([])
  const [history, setHistory] = useState<DrawElement[][]>([])
  const [draft, setDraft] = useState<DrawElement | null>(null)
  const [lastSyncedBy, setLastSyncedBy] = useState<string | null>(null)
  const isDrawingRef = useRef(false)
  const elementsJsonRef = useRef('[]')

  const persistBoard = useCallback(
    async (nextElements: DrawElement[]) => {
      const json = JSON.stringify(nextElements)
      elementsJsonRef.current = json
      try {
        await studioApi.saveWhiteboardState(roomId, json)
      } catch {
        // Offline / test mode safe
      }
    },
    [roomId],
  )

  useEffect(() => {
    let active = true
    const load = async () => {
      try {
        const state = await studioApi.getWhiteboardState(roomId)
        if (!active || isDrawingRef.current) return
        if (state.elementsJson && state.elementsJson !== elementsJsonRef.current) {
          const parsed = JSON.parse(state.elementsJson) as DrawElement[]
          if (Array.isArray(parsed)) {
            elementsJsonRef.current = state.elementsJson
            setElements(parsed)
            setLastSyncedBy(state.updatedBy || null)
          }
        }
      } catch {
        // Ignore polling errors
      }
    }
    void load()
    const timer = window.setInterval(() => void load(), 3000)
    return () => {
      active = false
      window.clearInterval(timer)
    }
  }, [roomId])

  const redraw = useCallback(() => {
    const canvas = canvasRef.current
    if (!canvas) return
    const ctx = canvas.getContext('2d')
    if (!ctx) return

    const rect = canvas.getBoundingClientRect()
    const dpr = window.devicePixelRatio || 1
    if (canvas.width !== Math.floor(rect.width * dpr) || canvas.height !== Math.floor(rect.height * dpr)) {
      canvas.width = Math.max(1, Math.floor(rect.width * dpr))
      canvas.height = Math.max(1, Math.floor(rect.height * dpr))
    }

    ctx.save()
    ctx.scale(dpr, dpr)
    ctx.fillStyle = darkCanvas ? '#0b1215' : '#f8fafc'
    ctx.fillRect(0, 0, rect.width, rect.height)

    if (showGrid) {
      ctx.fillStyle = darkCanvas ? 'rgba(148, 163, 184, 0.16)' : 'rgba(100, 116, 139, 0.2)'
      const step = 24
      for (let x = step; x < rect.width; x += step) {
        for (let y = step; y < rect.height; y += step) {
          ctx.fillRect(x, y, 1.5, 1.5)
        }
      }
    }

    for (const el of elements) {
      drawElement(ctx, el, darkCanvas)
    }
    if (draft) {
      drawElement(ctx, draft, darkCanvas)
    }
    ctx.restore()
  }, [elements, draft, showGrid, darkCanvas])

  useEffect(() => {
    redraw()
  }, [redraw])

  useEffect(() => {
    const onResize = () => redraw()
    window.addEventListener('resize', onResize)
    return () => window.removeEventListener('resize', onResize)
  }, [redraw])

  const handleUndo = useCallback(() => {
    if (history.length === 0) return
    const previous = history[history.length - 1]
    setHistory((h) => h.slice(0, -1))
    setRedoStack((r) => [...r, elements])
    setElements(previous)
    void persistBoard(previous)
  }, [history, elements, persistBoard])

  const handleRedo = useCallback(() => {
    if (redoStack.length === 0) return
    const next = redoStack[redoStack.length - 1]
    setRedoStack((r) => r.slice(0, -1))
    setHistory((h) => [...h, elements])
    setElements(next)
    void persistBoard(next)
  }, [redoStack, elements, persistBoard])

  useEffect(() => {
    const onKey = (e: KeyboardEvent) => {
      if ((e.metaKey || e.ctrlKey) && e.key.toLowerCase() === 'z' && !e.shiftKey) {
        e.preventDefault()
        handleUndo()
      } else if (
        (e.metaKey || e.ctrlKey) &&
        (e.key.toLowerCase() === 'y' || (e.shiftKey && e.key.toLowerCase() === 'z'))
      ) {
        e.preventDefault()
        handleRedo()
      }
    }
    window.addEventListener('keydown', onKey)
    return () => window.removeEventListener('keydown', onKey)
  }, [handleUndo, handleRedo])

  const getPoint = (e: ReactPointerEvent<HTMLCanvasElement>): Point => {
    const rect = e.currentTarget.getBoundingClientRect()
    return { x: e.clientX - rect.left, y: e.clientY - rect.top }
  }

  const onPointerDown = (e: ReactPointerEvent<HTMLCanvasElement>) => {
    const pt = getPoint(e)
    if (tool === 'text') {
      const text = window.prompt('Enter board label or formula:')
      if (text && text.trim()) {
        const nextEl: DrawElement = {
          id: `${Date.now()}`,
          tool: 'text',
          color,
          width: strokeWidth,
          start: pt,
          text: text.trim(),
        }
        setHistory((h) => [...h, elements])
        setRedoStack([])
        const next = [...elements, nextEl]
        setElements(next)
        void persistBoard(next)
      }
      return
    }

    e.currentTarget.setPointerCapture(e.pointerId)
    isDrawingRef.current = true
    const id = `${Date.now()}-${Math.random().toString(36).slice(2, 6)}`
    if (tool === 'pen' || tool === 'eraser') {
      setDraft({ id, tool, color, width: strokeWidth, points: [pt] })
    } else {
      setDraft({ id, tool, color, width: strokeWidth, start: pt, end: pt })
    }
  }

  const onPointerMove = (e: ReactPointerEvent<HTMLCanvasElement>) => {
    if (!isDrawingRef.current || !draft) return
    const pt = getPoint(e)
    if (draft.tool === 'pen' || draft.tool === 'eraser') {
      setDraft((prev) => (prev ? { ...prev, points: [...(prev.points || []), pt] } : null))
    } else {
      setDraft((prev) => (prev ? { ...prev, end: pt } : null))
    }
  }

  const onPointerUp = () => {
    if (!isDrawingRef.current || !draft) return
    isDrawingRef.current = false
    setHistory((h) => [...h, elements])
    setRedoStack([])
    const next = [...elements, draft]
    setElements(next)
    setDraft(null)
    void persistBoard(next)
  }

  const handleClear = () => {
    if (elements.length === 0) return
    setHistory((h) => [...h, elements])
    setRedoStack([])
    setElements([])
    void persistBoard([])
  }

  const handleExportPng = () => {
    const canvas = canvasRef.current
    if (!canvas) return
    const link = document.createElement('a')
    link.download = `${roomName || 'gurukul-whiteboard'}.png`
    link.href = canvas.toDataURL('image/png')
    link.click()
  }

  const toolButtons: { id: Tool; label: string; icon: React.ReactNode }[] = [
    {
      id: 'pen',
      label: 'Pen',
      icon: (
        <svg viewBox="0 0 24 24" className="h-4 w-4" fill="none" stroke="currentColor" strokeWidth="2">
          <path d="M12 20h9" />
          <path d="M16.5 3.5a2.1 2.1 0 0 1 3 3L7 19l-4 1 1-4Z" />
        </svg>
      ),
    },
    {
      id: 'line',
      label: 'Line',
      icon: (
        <svg viewBox="0 0 24 24" className="h-4 w-4" fill="none" stroke="currentColor" strokeWidth="2">
          <line x1="5" y1="19" x2="19" y2="5" />
        </svg>
      ),
    },
    {
      id: 'arrow',
      label: 'Arrow',
      icon: (
        <svg viewBox="0 0 24 24" className="h-4 w-4" fill="none" stroke="currentColor" strokeWidth="2">
          <line x1="5" y1="19" x2="19" y2="5" />
          <polyline points="9 5 19 5 19 15" />
        </svg>
      ),
    },
    {
      id: 'rect',
      label: 'Rectangle',
      icon: (
        <svg viewBox="0 0 24 24" className="h-4 w-4" fill="none" stroke="currentColor" strokeWidth="2">
          <rect x="4" y="5" width="16" height="14" rx="2" />
        </svg>
      ),
    },
    {
      id: 'circle',
      label: 'Circle',
      icon: (
        <svg viewBox="0 0 24 24" className="h-4 w-4" fill="none" stroke="currentColor" strokeWidth="2">
          <circle cx="12" cy="12" r="8" />
        </svg>
      ),
    },
    {
      id: 'text',
      label: 'Text',
      icon: (
        <svg viewBox="0 0 24 24" className="h-4 w-4" fill="none" stroke="currentColor" strokeWidth="2">
          <path d="M4 7V4h16v3" />
          <path d="M12 4v16" />
          <path d="M9 20h6" />
        </svg>
      ),
    },
    {
      id: 'eraser',
      label: 'Eraser',
      icon: (
        <svg viewBox="0 0 24 24" className="h-4 w-4" fill="none" stroke="currentColor" strokeWidth="2">
          <path d="m7 21-4.3-4.3c-1-1-1-2.5 0-3.4l9.6-9.6c1-1 2.5-1 3.4 0l5.6 5.6c1 1 1 2.5 0 3.4L13 21" />
          <path d="M22 21H7" />
        </svg>
      ),
    },
  ]

  return (
    <div className="space-y-2.5">
      {/* Studio Toolbar */}
      <div className="flex flex-wrap items-center justify-between gap-2 rounded-xl border border-outline-variant/60 bg-surface-low px-3 py-2">
        <div className="flex flex-wrap items-center gap-1">
          {toolButtons.map((t) => (
            <button
              key={t.id}
              type="button"
              title={t.label}
              aria-label={t.label}
              onClick={() => setTool(t.id)}
              className={`flex items-center gap-1.5 rounded-lg px-2.5 py-1.5 text-xs font-medium cursor-pointer transition-colors ${
                tool === t.id
                  ? 'bg-brand-container text-white shadow-sm'
                  : 'text-ink-muted hover:bg-surface-high hover:text-ink'
              }`}
            >
              {t.icon}
              <span className="hidden md:inline">{t.label}</span>
            </button>
          ))}
        </div>

        {/* Color & Stroke */}
        <div className="flex flex-wrap items-center gap-2">
          <div className="flex items-center gap-1 border-r border-outline-variant/60 pr-2">
            {COLORS.map((c) => (
              <button
                key={c}
                type="button"
                aria-label={`Color ${c}`}
                onClick={() => {
                  setColor(c)
                  if (tool === 'eraser') setTool('pen')
                }}
                className={`h-5 w-5 rounded-full cursor-pointer transition-transform ${
                  color === c && tool !== 'eraser' ? 'ring-2 ring-brand scale-110' : 'opacity-80 hover:opacity-100'
                }`}
                style={{ backgroundColor: c }}
              />
            ))}
          </div>

          <div className="flex items-center gap-1 border-r border-outline-variant/60 pr-2">
            {STROKE_WIDTHS.map((w) => (
              <button
                key={w}
                type="button"
                title={`Stroke ${w}px`}
                onClick={() => setStrokeWidth(w)}
                className={`flex h-6 w-6 items-center justify-center rounded-md cursor-pointer ${
                  strokeWidth === w ? 'bg-brand-container/30 text-brand ring-1 ring-brand/60' : 'text-ink-muted hover:bg-surface-high'
                }`}
              >
                <span className="rounded-full bg-current" style={{ width: w + 2, height: w + 2 }} />
              </button>
            ))}
          </div>

          {/* Undo / Redo / Grid / Theme / Export / Clear */}
          <div className="flex items-center gap-1">
            <button
              type="button"
              title="Undo (Ctrl+Z)"
              aria-label="Undo"
              disabled={history.length === 0}
              onClick={handleUndo}
              className="flex items-center gap-1 rounded-lg px-2 py-1.5 text-xs font-medium text-ink-muted hover:bg-surface-high hover:text-ink disabled:opacity-35 cursor-pointer disabled:cursor-not-allowed"
            >
              <svg viewBox="0 0 24 24" className="h-4 w-4" fill="none" stroke="currentColor" strokeWidth="2">
                <path d="M9 14 4 9l5-5" />
                <path d="M4 9h10.5a5.5 5.5 0 0 1 5.5 5.5v0a5.5 5.5 0 0 1-5.5 5.5H11" />
              </svg>
              <span className="hidden sm:inline">Undo</span>
            </button>
            <button
              type="button"
              title="Redo (Ctrl+Y)"
              aria-label="Redo"
              disabled={redoStack.length === 0}
              onClick={handleRedo}
              className="flex items-center gap-1 rounded-lg px-2 py-1.5 text-xs font-medium text-ink-muted hover:bg-surface-high hover:text-ink disabled:opacity-35 cursor-pointer disabled:cursor-not-allowed"
            >
              <svg viewBox="0 0 24 24" className="h-4 w-4" fill="none" stroke="currentColor" strokeWidth="2">
                <path d="m15 14 5-5-5-5" />
                <path d="M20 9H9.5A5.5 5.5 0 0 0 4 14.5v0A5.5 5.5 0 0 0 9.5 20H13" />
              </svg>
              <span className="hidden sm:inline">Redo</span>
            </button>
            <button
              type="button"
              title="Toggle Grid"
              aria-label="Toggle Grid"
              onClick={() => setShowGrid((g) => !g)}
              className={`rounded-lg px-2 py-1.5 text-xs font-medium cursor-pointer ${
                showGrid ? 'bg-surface-high text-brand' : 'text-ink-muted hover:bg-surface-high'
              }`}
            >
              Grid
            </button>
            <button
              type="button"
              title="Toggle Dark/Light Board"
              aria-label="Toggle Board Theme"
              onClick={() => setDarkCanvas((d) => !d)}
              className="rounded-lg px-2 py-1.5 text-xs font-medium text-ink-muted hover:bg-surface-high hover:text-ink cursor-pointer"
            >
              {darkCanvas ? 'Light' : 'Dark'}
            </button>
            <button
              type="button"
              title="Download PNG"
              aria-label="Export PNG"
              onClick={handleExportPng}
              className="rounded-lg px-2 py-1.5 text-xs font-medium text-ink-muted hover:bg-surface-high hover:text-ink cursor-pointer"
            >
              PNG
            </button>
            <button
              type="button"
              title="Clear Board"
              aria-label="Clear Board"
              onClick={handleClear}
              className="rounded-lg px-2 py-1.5 text-xs font-medium text-on-danger-container hover:bg-danger-container/60 cursor-pointer"
            >
              Clear
            </button>
          </div>
        </div>
      </div>

      {/* Interactive Canvas */}
      <div className="relative w-full h-[520px] rounded-xl border border-outline-variant/60 overflow-hidden shadow-inner">
        <canvas
          ref={canvasRef}
          aria-label="Collaborative Whiteboard"
          onPointerDown={onPointerDown}
          onPointerMove={onPointerMove}
          onPointerUp={onPointerUp}
          onPointerCancel={onPointerUp}
          className="w-full h-full block touch-none cursor-crosshair"
        />
        <div className="pointer-events-none absolute bottom-2.5 right-3 flex items-center gap-2 rounded-full bg-surface-lowest/80 px-2.5 py-1 text-[10px] text-ink-muted backdrop-blur">
          <span>{roomName}</span>
          <span>•</span>
          <span>{role}</span>
          {lastSyncedBy && (
            <>
              <span>•</span>
              <span>Synced by {lastSyncedBy}</span>
            </>
          )}
        </div>
      </div>
    </div>
  )
}
