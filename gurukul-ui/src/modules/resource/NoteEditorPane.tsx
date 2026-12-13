import { memo, useEffect, useRef, useState, type FormEvent } from 'react'
import { Badge } from '../../shared/components/Badge'
import { Button } from '../../shared/components/Button'
import { NotesEditor } from './NotesEditor'
import type { NoteVisibility } from './types'

interface NoteEditorPaneProps {
  fileName: string
  folderPath: string
  fullPath: string
  content: string
  courseTitle?: string | null
  visibility?: NoteVisibility
  canChooseVisibility?: boolean
  readOnly?: boolean
  folderSuggestions: string[]
  isEditingExisting: boolean
  saving: boolean
  minimized: boolean
  maximized: boolean
  onToggleMinimize: () => void
  onToggleMaximize: () => void
  onFileNameChange: (value: string) => void
  onFolderPathChange: (value: string) => void
  onVisibilityChange?: (value: NoteVisibility) => void
  onContentChange: (html: string) => void
  onSave: (e: FormEvent) => void
  onDelete?: () => void
}

export const NoteEditorPane = memo(function NoteEditorPane({
  fileName,
  folderPath,
  fullPath,
  content,
  courseTitle,
  visibility = 'PERSONAL',
  canChooseVisibility = false,
  readOnly = false,
  folderSuggestions,
  isEditingExisting,
  saving,
  minimized,
  maximized,
  onToggleMinimize,
  onToggleMaximize,
  onFileNameChange,
  onFolderPathChange,
  onVisibilityChange,
  onContentChange,
  onSave,
  onDelete,
}: NoteEditorPaneProps) {
  const breadcrumbs = fullPath.split('/').filter(Boolean)
  const [visibilityOpen, setVisibilityOpen] = useState(false)
  const visibilityRef = useRef<HTMLDivElement | null>(null)

  useEffect(() => {
    if (!visibilityOpen) return
    const handleOutside = (e: MouseEvent) => {
      if (visibilityRef.current && !visibilityRef.current.contains(e.target as Node)) {
        setVisibilityOpen(false)
      }
    }
    document.addEventListener('mousedown', handleOutside)
    return () => document.removeEventListener('mousedown', handleOutside)
  }, [visibilityOpen])

  const visibilityOptions: Array<{ value: NoteVisibility; label: string }> = [
    { value: 'PERSONAL', label: 'Personal (Private)' },
    { value: 'PUBLIC', label: 'Public (Shared)' },
  ]
  const activeVisibilityLabel =
    visibilityOptions.find((o) => o.value === visibility)?.label ?? 'Personal (Private)'

  return (
    <section
      className={`flex flex-col rounded-xl border border-outline-variant/60 bg-surface-lowest overflow-hidden ${
        maximized ? 'fixed inset-4 z-50 shadow-2xl' : ''
      }`}
    >
      {/* VS Code-style Tab & Breadcrumb Bar */}
      <div className="flex flex-wrap items-center justify-between gap-2 border-b border-outline-variant/60 bg-surface-low px-3 py-2">
        <div className="flex items-center gap-2 min-w-0">
          <span className="rounded-t-md border border-b-0 border-outline-variant/50 bg-surface-lowest px-2.5 py-1 font-mono text-xs font-semibold text-ink truncate">
            📄 {fileName.trim() || 'untitled.md'}
          </span>
          <span className="hidden sm:inline-flex items-center gap-1 font-mono text-[11px] text-ink-muted truncate">
            {breadcrumbs.join(' › ')}
          </span>
          <Badge tone={visibility === 'PUBLIC' ? 'brand' : 'neutral'}>{visibility}</Badge>
          {courseTitle && <Badge tone="brand">{courseTitle}</Badge>}
        </div>

        <div className="flex items-center gap-1 shrink-0">
          {isEditingExisting && onDelete && (
            <Button
              type="button"
              variant="ghost"
              className="px-2 py-1 text-xs text-danger"
              onClick={onDelete}
            >
              Delete
            </Button>
          )}
          <button
            type="button"
            title={minimized ? 'Restore Editor' : 'Minimise Editor'}
            aria-label={minimized ? 'Restore Editor' : 'Minimise Editor'}
            onClick={onToggleMinimize}
            className="rounded px-2 py-1 text-xs font-bold text-ink-muted hover:text-ink hover:bg-surface-container cursor-pointer"
          >
            {minimized ? '▢' : '—'}
          </button>
          <button
            type="button"
            title={maximized ? 'Restore Size' : 'Maximise Editor'}
            aria-label={maximized ? 'Restore Size' : 'Maximise Editor'}
            onClick={onToggleMaximize}
            className="rounded px-2 py-1 text-xs font-bold text-ink-muted hover:text-ink hover:bg-surface-container cursor-pointer"
          >
            {maximized ? '⤡' : '⤢'}
          </button>
        </div>
      </div>

      {/* Collapsible Editor Body */}
      {!minimized && (
        <form onSubmit={onSave} className="flex flex-1 flex-col p-4 space-y-3 overflow-y-auto">
          <div className={`grid gap-3 ${canChooseVisibility ? 'sm:grid-cols-3' : 'sm:grid-cols-2'}`}>
            <div>
              <label
                htmlFor="note-file-name"
                className="block text-[11px] font-semibold uppercase tracking-wider text-ink-muted mb-1"
              >
                File Name
              </label>
              <input
                id="note-file-name"
                type="text"
                placeholder="e.g. springboot.md"
                value={fileName}
                readOnly={readOnly}
                onChange={(e) => onFileNameChange(e.target.value)}
                required
                className="w-full rounded-lg border border-outline-variant bg-surface-low px-3 py-1.5 text-sm text-ink focus:border-brand focus:outline-none"
              />
            </div>

            <div>
              <label
                htmlFor="note-folder-path"
                className="block text-[11px] font-semibold uppercase tracking-wider text-ink-muted mb-1"
              >
                Folder Path
              </label>
              <input
                id="note-folder-path"
                type="text"
                placeholder="e.g. online/java"
                list="note-folder-suggestions"
                value={folderPath}
                readOnly={readOnly}
                onChange={(e) => onFolderPathChange(e.target.value)}
                className="w-full rounded-lg border border-outline-variant bg-surface-low px-3 py-1.5 text-sm text-ink focus:border-brand focus:outline-none"
              />
              <datalist id="note-folder-suggestions">
                {folderSuggestions.map((p) => (
                  <option key={p} value={p} />
                ))}
              </datalist>
            </div>

            {canChooseVisibility && onVisibilityChange && (
              <div ref={visibilityRef} className="relative">
                <label
                  htmlFor="note-visibility"
                  className="block text-[11px] font-semibold uppercase tracking-wider text-ink-muted mb-1"
                >
                  Visibility
                </label>
                <button
                  id="note-visibility"
                  type="button"
                  disabled={readOnly}
                  aria-haspopup="listbox"
                  aria-expanded={visibilityOpen}
                  onClick={() => setVisibilityOpen((o) => !o)}
                  className="flex w-full items-center justify-between rounded-lg border border-outline-variant bg-surface-lowest px-3 py-1.5 text-sm text-ink transition hover:border-brand/60 focus:border-brand focus:outline-none disabled:opacity-60"
                >
                  <span>{activeVisibilityLabel}</span>
                  <svg
                    className={`h-4 w-4 text-ink-muted transition-transform ${visibilityOpen ? 'rotate-180' : ''}`}
                    viewBox="0 0 20 20"
                    fill="currentColor"
                    aria-hidden="true"
                  >
                    <path
                      fillRule="evenodd"
                      d="M5.23 7.21a.75.75 0 011.06.02L10 11.168l3.71-3.938a.75.75 0 111.08 1.04l-4.25 4.5a.75.75 0 01-1.08 0l-4.25-4.5a.75.75 0 01.02-1.06z"
                      clipRule="evenodd"
                    />
                  </svg>
                </button>
                {visibilityOpen && (
                  <div
                    role="listbox"
                    aria-labelledby="note-visibility"
                    className="absolute right-0 z-30 mt-1 w-full rounded-lg border border-outline-variant bg-surface-lowest py-1 shadow-lg"
                  >
                    {visibilityOptions.map((opt) => {
                      const selected = opt.value === visibility
                      return (
                        <button
                          key={opt.value}
                          type="button"
                          role="option"
                          aria-selected={selected}
                          onClick={() => {
                            onVisibilityChange(opt.value)
                            setVisibilityOpen(false)
                          }}
                          className={`flex w-full items-center justify-between px-3 py-1.5 text-left text-sm transition ${
                            selected
                              ? 'bg-brand/10 font-semibold text-brand'
                              : 'text-ink hover:bg-surface-low'
                          }`}
                        >
                          <span>{opt.label}</span>
                          {selected && <span className="text-xs">✓</span>}
                        </button>
                      )
                    })}
                  </div>
                )}
              </div>
            )}
          </div>

          <div className="flex-1">
            <NotesEditor content={content} onChange={onContentChange} readOnly={readOnly} />
          </div>

          <div className="flex items-center justify-between gap-2 pt-1">
            <span className="font-mono text-[11px] text-ink-muted truncate">
              DB Path: <strong className="text-ink">{fullPath}</strong>
            </span>
            {!readOnly && (
              <Button type="submit" disabled={saving}>
                {saving ? 'Saving...' : isEditingExisting ? 'Update Note' : 'Save Note'}
              </Button>
            )}
          </div>
        </form>
      )}
    </section>
  )
})
