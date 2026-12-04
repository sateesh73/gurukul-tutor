import { memo, type FormEvent } from 'react'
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
              <div>
                <label
                  htmlFor="note-visibility"
                  className="block text-[11px] font-semibold uppercase tracking-wider text-ink-muted mb-1"
                >
                  Visibility
                </label>
                <select
                  id="note-visibility"
                  value={visibility}
                  onChange={(e) => onVisibilityChange(e.target.value as NoteVisibility)}
                  className="w-full rounded-lg border border-outline-variant bg-surface-low px-3 py-1.5 text-sm text-ink focus:border-brand focus:outline-none"
                >
                  <option value="PERSONAL">Personal (Private)</option>
                  <option value="PUBLIC">Public (Shared)</option>
                </select>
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
