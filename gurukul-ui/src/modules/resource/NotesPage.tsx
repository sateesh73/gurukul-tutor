import { useCallback, useEffect, useMemo, useState, type FormEvent } from 'react'
import { ApiError } from '../../shared/api/apiClient'
import { Badge } from '../../shared/components/Badge'
import { Button } from '../../shared/components/Button'
import { Card } from '../../shared/components/Card'
import { Input } from '../../shared/components/Input'
import { NotesEditor } from './NotesEditor'
import { notesApi } from './notesApi'
import type { NoteDto, NoteFolderDto } from './types'

const DEFAULT_NOTE_HTML =
  '<h2>Untitled Note</h2><p>Write lecture notes, formulas, or key takeaways here...</p>'

interface FolderNode {
  name: string
  fullPath: string
  courseTitle?: string | null
  children: FolderNode[]
}

function stripHtml(html: string): string {
  return html.replace(/<[^>]+>/g, ' ').replace(/\s+/g, ' ').trim()
}

function buildFolderTree(folders: NoteFolderDto[], notes: NoteDto[]): FolderNode[] {
  const pathMeta = new Map<string, { courseTitle?: string | null }>()
  for (const f of folders) {
    if (f.folderPath) {
      pathMeta.set(f.folderPath, { courseTitle: f.courseTitle })
    }
  }
  for (const n of notes) {
    if (n.folderPath && !pathMeta.has(n.folderPath)) {
      pathMeta.set(n.folderPath, { courseTitle: n.courseTitle })
    }
  }

  const rootMap = new Map<string, FolderNode>()
  const allPaths = Array.from(pathMeta.keys()).sort((a, b) => a.localeCompare(b))

  for (const fullPath of allPaths) {
    const parts = fullPath.split('/').filter(Boolean)
    let currentMap = rootMap
    let runningPath = ''
    for (let i = 0; i < parts.length; i++) {
      const part = parts[i]
      runningPath = runningPath ? `${runningPath}/${part}` : part
      let node = currentMap.get(part)
      if (!node) {
        node = {
          name: part,
          fullPath: runningPath,
          courseTitle: pathMeta.get(runningPath)?.courseTitle,
          children: [],
        }
        currentMap.set(part, node)
      } else if (!node.courseTitle && pathMeta.get(runningPath)?.courseTitle) {
        node.courseTitle = pathMeta.get(runningPath)?.courseTitle
      }
      const nextMap = new Map<string, FolderNode>()
      for (const child of node.children) {
        nextMap.set(child.name, child)
      }
      if (i < parts.length - 1) {
        // Ensure child additions sync back to node.children
        const parentNode = node
        currentMap = {
          get: (k: string) => nextMap.get(k),
          set: (k: string, v: FolderNode) => {
            nextMap.set(k, v)
            if (!parentNode.children.some((c) => c.fullPath === v.fullPath)) {
              parentNode.children.push(v)
            }
            return nextMap
          },
        } as unknown as Map<string, FolderNode>
      }
    }
  }

  return Array.from(rootMap.values())
}

export function NotesPage() {
  const [notes, setNotes] = useState<NoteDto[]>([])
  const [folders, setFolders] = useState<NoteFolderDto[]>([])
  const [selectedFolder, setSelectedFolder] = useState<string>('__ALL__')
  const [selectedNote, setSelectedNote] = useState<NoteDto | null>(null)
  const [searchQuery, setSearchQuery] = useState('')

  // Editor state
  const [fileName, setFileName] = useState('')
  const [folderPath, setFolderPath] = useState('')
  const [content, setContent] = useState(DEFAULT_NOTE_HTML)

  // Folder management state
  const [showNewFolder, setShowNewFolder] = useState(false)
  const [newFolderPath, setNewFolderPath] = useState('')
  const [renamingFolder, setRenamingFolder] = useState<string | null>(null)
  const [renameTarget, setRenameTarget] = useState('')

  const [loading, setLoading] = useState(true)
  const [saving, setSaving] = useState(false)
  const [error, setError] = useState<string | null>(null)
  const [notice, setNotice] = useState<string | null>(null)

  const populateEditor = useCallback(
    (note: NoteDto | null, defaultFolder?: string) => {
      setSelectedNote(note)
      if (!note) {
        setFileName('')
        setFolderPath(
          defaultFolder !== undefined
            ? defaultFolder
            : selectedFolder !== '__ALL__' && selectedFolder !== '__UNFILED__'
              ? selectedFolder
              : '',
        )
        setContent(DEFAULT_NOTE_HTML)
        return
      }
      setFileName(note.fileName)
      setFolderPath(note.folderPath || '')
      setContent(note.content || '<p></p>')
    },
    [selectedFolder],
  )

  const loadWorkspace = useCallback(async () => {
    setLoading(true)
    setError(null)
    try {
      const [noteList, folderList] = await Promise.all([
        notesApi.getNotes(),
        notesApi.getFolders(),
      ])
      setNotes(noteList)
      setFolders(folderList)
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Failed to load notes workspace')
    } finally {
      setLoading(false)
    }
  }, [])

  useEffect(() => {
    void loadWorkspace()
  }, [loadWorkspace])

  const folderTree = useMemo(() => buildFolderTree(folders, notes), [folders, notes])

  const allFolderPaths = useMemo(() => {
    const set = new Set<string>()
    for (const f of folders) if (f.folderPath) set.add(f.folderPath)
    for (const n of notes) if (n.folderPath) set.add(n.folderPath)
    return Array.from(set).sort((a, b) => a.localeCompare(b))
  }, [folders, notes])

  const filteredNotes = useMemo(() => {
    const q = searchQuery.trim().toLowerCase()
    return notes.filter((n) => {
      const matchesFolder =
        selectedFolder === '__ALL__'
          ? true
          : selectedFolder === '__UNFILED__'
            ? !n.folderPath
            : n.folderPath === selectedFolder || n.folderPath.startsWith(`${selectedFolder}/`)
      if (!matchesFolder) return false
      if (!q) return true
      return (
        n.fileName.toLowerCase().includes(q) ||
        n.fullPath.toLowerCase().includes(q) ||
        (n.courseTitle || '').toLowerCase().includes(q) ||
        stripHtml(n.content || '').toLowerCase().includes(q)
      )
    })
  }, [notes, selectedFolder, searchQuery])

  const liveFullPath = useMemo(() => {
    const cleanFolder = folderPath.replace(/^\/+|\/+$/g, '').trim()
    const cleanFile = fileName.trim() || 'untitled.md'
    const normalizedFile = cleanFile.toLowerCase().endsWith('.md') ? cleanFile : `${cleanFile}.md`
    return cleanFolder ? `${cleanFolder}/${normalizedFile}` : normalizedFile
  }, [folderPath, fileName])

  const countInFolder = useCallback(
    (path: string) =>
      notes.filter((n) => n.folderPath === path || n.folderPath.startsWith(`${path}/`)).length,
    [notes],
  )

  const handleSaveNote = async (e: FormEvent) => {
    e.preventDefault()
    if (!fileName.trim()) {
      setError('Please enter a note file name (e.g. springboot.md).')
      return
    }
    setError(null)
    setNotice(null)
    setSaving(true)
    try {
      if (selectedNote) {
        const updated = await notesApi.updateNote(selectedNote.noteId, {
          folderPath: folderPath.trim(),
          fileName: fileName.trim(),
          content,
        })
        populateEditor(updated)
        setNotice(`Updated "${updated.fullPath}".`)
      } else {
        const created = await notesApi.createNote({
          folderPath: folderPath.trim(),
          fileName: fileName.trim(),
          content,
        })
        populateEditor(created)
        if (created.folderPath) {
          setSelectedFolder(created.folderPath)
        }
        setNotice(`Saved "${created.fullPath}".`)
      }
      await loadWorkspace()
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Failed to save note')
    } finally {
      setSaving(false)
    }
  }

  const handleDeleteNote = async (noteId: string) => {
    setError(null)
    setNotice(null)
    try {
      await notesApi.deleteNote(noteId)
      if (selectedNote?.noteId === noteId) {
        populateEditor(null)
      }
      setNotice('Note deleted.')
      await loadWorkspace()
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Failed to delete note')
    }
  }

  const handleCreateFolder = async (e: FormEvent) => {
    e.preventDefault()
    if (!newFolderPath.trim()) return
    setError(null)
    setNotice(null)
    try {
      const created = await notesApi.createFolder({ folderPath: newFolderPath.trim() })
      setNewFolderPath('')
      setShowNewFolder(false)
      setSelectedFolder(created.folderPath)
      if (!selectedNote) {
        setFolderPath(created.folderPath)
      }
      setNotice(`Created folder "${created.folderPath}".`)
      await loadWorkspace()
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Failed to create folder')
    }
  }

  const handleRenameFolder = async (oldPath: string) => {
    if (!renameTarget.trim() || renameTarget.trim() === oldPath) {
      setRenamingFolder(null)
      return
    }
    setError(null)
    setNotice(null)
    try {
      await notesApi.renameFolder({ oldPath, newPath: renameTarget.trim() })
      if (selectedFolder === oldPath) {
        setSelectedFolder(renameTarget.trim())
      }
      setRenamingFolder(null)
      setNotice(`Renamed folder "${oldPath}" to "${renameTarget.trim()}".`)
      await loadWorkspace()
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Failed to rename folder')
    }
  }

  const handleDeleteFolder = async (path: string) => {
    setError(null)
    setNotice(null)
    try {
      await notesApi.deleteFolder(path)
      if (selectedFolder === path || selectedFolder.startsWith(`${path}/`)) {
        setSelectedFolder('__ALL__')
      }
      if (selectedNote && (selectedNote.folderPath === path || selectedNote.folderPath.startsWith(`${path}/`))) {
        populateEditor(null, '')
      }
      setNotice(`Deleted folder "${path}".`)
      await loadWorkspace()
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Failed to delete folder')
    }
  }

  const renderFolderNode = (node: FolderNode, depth = 0) => {
    const active = selectedFolder === node.fullPath
    const isRenaming = renamingFolder === node.fullPath
    return (
      <div key={node.fullPath} className="space-y-0.5">
        <div
          style={{ paddingLeft: `${depth * 14 + 8}px` }}
          className={`group flex items-center justify-between gap-1 rounded-lg pr-2 py-1.5 text-xs transition-colors cursor-pointer ${
            active
              ? 'bg-tertiary-container text-on-tertiary-container font-semibold'
              : 'text-ink hover:bg-surface-container'
          }`}
          onClick={() => {
            setSelectedFolder(node.fullPath)
            if (!selectedNote) {
              setFolderPath(node.fullPath)
            }
          }}
        >
          <div className="flex items-center gap-1.5 min-w-0">
            <span className="shrink-0 text-[11px]">{node.courseTitle ? '📚' : '📁'}</span>
            {isRenaming ? (
              <input
                type="text"
                value={renameTarget}
                onChange={(e) => setRenameTarget(e.target.value)}
                onClick={(e) => e.stopPropagation()}
                onKeyDown={(e) => {
                  if (e.key === 'Enter') {
                    e.preventDefault()
                    void handleRenameFolder(node.fullPath)
                  } else if (e.key === 'Escape') {
                    setRenamingFolder(null)
                  }
                }}
                onBlur={() => void handleRenameFolder(node.fullPath)}
                autoFocus
                className="w-28 rounded border border-brand bg-surface-lowest px-1.5 py-0.5 text-xs text-ink outline-none"
              />
            ) : (
              <span className="truncate">{node.name}</span>
            )}
          </div>
          <div className="flex items-center gap-1 shrink-0">
            <span className="font-mono text-[10px] text-ink-muted">{countInFolder(node.fullPath)}</span>
            <button
              type="button"
              title="New note in this folder"
              onClick={(e) => {
                e.stopPropagation()
                setSelectedFolder(node.fullPath)
                populateEditor(null, node.fullPath)
              }}
              className="opacity-0 group-hover:opacity-100 rounded px-1 text-[11px] text-ink-muted hover:text-ink"
            >
              +
            </button>
            <button
              type="button"
              title="Rename folder"
              onClick={(e) => {
                e.stopPropagation()
                setRenamingFolder(node.fullPath)
                setRenameTarget(node.fullPath)
              }}
              className="opacity-0 group-hover:opacity-100 rounded px-1 text-[11px] text-ink-muted hover:text-ink"
            >
              ✎
            </button>
            <button
              type="button"
              title="Delete folder"
              onClick={(e) => {
                e.stopPropagation()
                void handleDeleteFolder(node.fullPath)
              }}
              className="opacity-0 group-hover:opacity-100 rounded px-1 text-[11px] text-danger hover:bg-danger-container"
            >
              ×
            </button>
          </div>
        </div>
        {node.children.map((child) => renderFolderNode(child, depth + 1))}
      </div>
    )
  }

  return (
    <div className="space-y-5">
      <div className="flex flex-wrap items-center justify-between gap-4">
        <div>
          <Badge tone="brand">Personal &amp; Course Notes</Badge>
          <h1 className="mt-2 font-display text-3xl font-bold text-ink">Notes</h1>
          <p className="mt-1 text-sm text-ink-muted">
            Organize Markdown notes in folders (e.g. <code className="font-mono">online/java/springboot.md</code>) and capture course notes directly while learning.
          </p>
        </div>
        <div className="flex items-center gap-2">
          <Button
            type="button"
            variant="outline"
            onClick={() => setShowNewFolder((v) => !v)}
          >
            + New Folder
          </Button>
          <Button type="button" onClick={() => populateEditor(null)}>
            + New Note
          </Button>
          <Button type="button" variant="outline" onClick={loadWorkspace} disabled={loading}>
            {loading ? 'Refreshing...' : 'Refresh'}
          </Button>
        </div>
      </div>

      {error && (
        <div className="rounded-lg bg-danger-container px-4 py-3 text-xs font-medium text-on-danger-container">
          {error}
        </div>
      )}
      {notice && (
        <div className="rounded-lg bg-success-container px-4 py-3 text-xs font-medium text-ink">
          {notice}
        </div>
      )}

      {/* Apple Notes 3-Pane Workspace */}
      <div className="grid gap-4 lg:grid-cols-12">
        {/* Pane 1: Folders */}
        <Card className="lg:col-span-3 space-y-3 p-4">
          <div className="flex items-center justify-between">
            <h2 className="font-display text-sm font-bold uppercase tracking-wider text-ink-muted">
              Folders
            </h2>
            <span className="font-mono text-xs text-ink-muted">{allFolderPaths.length}</span>
          </div>

          {showNewFolder && (
            <form onSubmit={handleCreateFolder} className="space-y-2 rounded-lg border border-outline-variant bg-surface-low p-2.5">
              <Input
                label="Folder Path"
                placeholder="e.g. online/java"
                value={newFolderPath}
                onChange={(e) => setNewFolderPath(e.target.value)}
                required
              />
              <div className="flex justify-end gap-1.5">
                <Button type="button" variant="ghost" className="px-2 py-1 text-xs" onClick={() => setShowNewFolder(false)}>
                  Cancel
                </Button>
                <Button type="submit" className="px-2.5 py-1 text-xs">
                  Create
                </Button>
              </div>
            </form>
          )}

          <div className="space-y-1 max-h-[540px] overflow-y-auto pr-1">
            <button
              type="button"
              onClick={() => setSelectedFolder('__ALL__')}
              className={`w-full flex items-center justify-between rounded-lg px-2.5 py-1.5 text-xs transition-colors cursor-pointer ${
                selectedFolder === '__ALL__'
                  ? 'bg-tertiary-container text-on-tertiary-container font-semibold'
                  : 'text-ink hover:bg-surface-container'
              }`}
            >
              <span>🗂 All Notes</span>
              <span className="font-mono text-[10px] text-ink-muted">{notes.length}</span>
            </button>

            <button
              type="button"
              onClick={() => setSelectedFolder('__UNFILED__')}
              className={`w-full flex items-center justify-between rounded-lg px-2.5 py-1.5 text-xs transition-colors cursor-pointer ${
                selectedFolder === '__UNFILED__'
                  ? 'bg-tertiary-container text-on-tertiary-container font-semibold'
                  : 'text-ink hover:bg-surface-container'
              }`}
            >
              <span>📄 Unfiled</span>
              <span className="font-mono text-[10px] text-ink-muted">
                {notes.filter((n) => !n.folderPath).length}
              </span>
            </button>

            <div className="pt-2 border-t border-outline-variant/50 space-y-0.5">
              {folderTree.map((node) => renderFolderNode(node))}
              {!loading && folderTree.length === 0 && (
                <p className="px-2 py-3 text-[11px] text-ink-muted">
                  No folders yet. Click &ldquo;+ New Folder&rdquo; to organize your notes.
                </p>
              )}
            </div>
          </div>
        </Card>

        {/* Pane 2: Notes List */}
        <Card className="lg:col-span-3 space-y-3 p-4">
          <div className="flex items-center justify-between gap-2">
            <h2 className="font-display text-sm font-bold text-ink truncate">
              {selectedFolder === '__ALL__'
                ? 'All Notes'
                : selectedFolder === '__UNFILED__'
                  ? 'Unfiled'
                  : selectedFolder}
            </h2>
            <span className="font-mono text-xs text-ink-muted">{filteredNotes.length}</span>
          </div>

          <Input
            label="Search Notes"
            placeholder="Search name, path, or text..."
            value={searchQuery}
            onChange={(e) => setSearchQuery(e.target.value)}
          />

          <div className="space-y-2 max-h-[480px] overflow-y-auto pr-1">
            {filteredNotes.map((note) => {
              const active = selectedNote?.noteId === note.noteId
              const snippet = stripHtml(note.content || '')
              return (
                <div
                  key={note.noteId}
                  onClick={() => populateEditor(note)}
                  className={`rounded-xl border p-3 cursor-pointer transition-colors ${
                    active
                      ? 'border-brand bg-tertiary-container/40'
                      : 'border-outline-variant/60 bg-surface-low hover:bg-surface-container'
                  }`}
                >
                  <div className="flex items-start justify-between gap-2">
                    <p className="font-display text-sm font-semibold text-ink truncate">
                      {note.fileName}
                    </p>
                    {note.courseTitle && (
                      <Badge tone="brand">Course</Badge>
                    )}
                  </div>
                  <p className="mt-0.5 font-mono text-[10px] text-ink-muted truncate">
                    {note.fullPath}
                  </p>
                  {snippet && (
                    <p className="mt-1.5 text-xs text-ink-muted line-clamp-2">{snippet}</p>
                  )}
                </div>
              )
            })}
            {!loading && filteredNotes.length === 0 && (
              <p className="py-8 text-center text-xs text-ink-muted">
                No notes here yet. Click &ldquo;+ New Note&rdquo; to start writing.
              </p>
            )}
          </div>
        </Card>

        {/* Pane 3: Editor */}
        <Card className="lg:col-span-6 p-5">
          <form onSubmit={handleSaveNote} className="space-y-4">
            <div className="flex flex-wrap items-center justify-between gap-2">
              <div className="space-y-0.5 min-w-0">
                <h2 className="font-display text-lg font-bold text-ink truncate">
                  {selectedNote ? selectedNote.fileName : 'New Note'}
                </h2>
                <p className="font-mono text-xs text-ink-muted truncate">
                  Path: <span className="text-ink font-semibold">{liveFullPath}</span>
                </p>
              </div>
              <div className="flex items-center gap-2">
                {selectedNote?.courseTitle && (
                  <Badge tone="brand">Course: {selectedNote.courseTitle}</Badge>
                )}
                {selectedNote && (
                  <Button
                    type="button"
                    variant="ghost"
                    className="px-2.5 py-1 text-xs text-danger"
                    onClick={() => handleDeleteNote(selectedNote.noteId)}
                  >
                    Delete
                  </Button>
                )}
              </div>
            </div>

            <div className="grid gap-3 sm:grid-cols-2">
              <Input
                label="File Name"
                placeholder="e.g. springboot.md"
                value={fileName}
                onChange={(e) => setFileName(e.target.value)}
                required
              />
              <div>
                <Input
                  label="Folder Path"
                  placeholder="e.g. online/java"
                  list="note-folder-suggestions"
                  value={folderPath}
                  onChange={(e) => setFolderPath(e.target.value)}
                />
                <datalist id="note-folder-suggestions">
                  {allFolderPaths.map((p) => (
                    <option key={p} value={p} />
                  ))}
                </datalist>
              </div>
            </div>

            <NotesEditor content={content} onChange={setContent} />

            <div className="flex justify-end gap-2">
              <Button type="submit" disabled={saving}>
                {saving ? 'Saving...' : selectedNote ? 'Update Note' : 'Save Note'}
              </Button>
            </div>
          </form>
        </Card>
      </div>
    </div>
  )
}
