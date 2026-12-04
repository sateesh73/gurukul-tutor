import { useCallback, useEffect, useMemo, useState, type FormEvent } from 'react'
import { ApiError } from '../../shared/api/apiClient'
import { Badge } from '../../shared/components/Badge'
import { Button } from '../../shared/components/Button'
import { FileExplorer, type ExplorerFileItem } from '../../shared/components/FileExplorer'
import { NoteEditorPane } from './NoteEditorPane'
import { notesApi } from './notesApi'
import type { NoteDto, NoteFolderDto } from './types'

const DEFAULT_NOTE_HTML =
  '<h2>Untitled Note</h2><p>Write lecture notes, formulas, or key takeaways here...</p>'

export function NotesPage() {
  const [notes, setNotes] = useState<NoteDto[]>([])
  const [folders, setFolders] = useState<NoteFolderDto[]>([])
  const [selectedFolder, setSelectedFolder] = useState<string>('')
  const [selectedNote, setSelectedNote] = useState<NoteDto | null>(null)

  // Editor state
  const [fileName, setFileName] = useState('')
  const [folderPath, setFolderPath] = useState('')
  const [content, setContent] = useState(DEFAULT_NOTE_HTML)

  // VS Code pane controls
  const [explorerCollapsed, setExplorerCollapsed] = useState(false)
  const [editorMinimized, setEditorMinimized] = useState(false)
  const [editorMaximized, setEditorMaximized] = useState(false)

  const [loading, setLoading] = useState(true)
  const [saving, setSaving] = useState(false)
  const [error, setError] = useState<string | null>(null)
  const [notice, setNotice] = useState<string | null>(null)

  const populateEditor = useCallback((note: NoteDto | null, defaultFolder?: string) => {
    setSelectedNote(note)
    setEditorMinimized(false)
    if (!note) {
      setFileName('')
      setFolderPath(defaultFolder ?? '')
      setContent(DEFAULT_NOTE_HTML)
      return
    }
    setFileName(note.fileName)
    setFolderPath(note.folderPath || '')
    setContent(note.content || '<p></p>')
  }, [])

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

  const allFolderPaths = useMemo(() => {
    const set = new Set<string>()
    for (const f of folders) if (f.folderPath) set.add(f.folderPath)
    for (const n of notes) if (n.folderPath) set.add(n.folderPath)
    return Array.from(set).sort((a, b) => a.localeCompare(b))
  }, [folders, notes])

  const explorerFiles = useMemo<ExplorerFileItem[]>(
    () =>
      notes.map((n) => ({
        id: n.noteId,
        fileName: n.fileName,
        folderPath: n.folderPath || '',
        fullPath: n.fullPath,
        badge: n.courseTitle ? 'Course' : null,
      })),
    [notes],
  )

  const noteById = useMemo(() => {
    const map = new Map<string, NoteDto>()
    for (const n of notes) map.set(n.noteId, n)
    return map
  }, [notes])

  const liveFullPath = useMemo(() => {
    const cleanFolder = folderPath.replace(/^\/+|\/+$/g, '').trim()
    const cleanFile = fileName.trim() || 'untitled.md'
    const normalizedFile = cleanFile.toLowerCase().endsWith('.md') ? cleanFile : `${cleanFile}.md`
    return cleanFolder ? `${cleanFolder}/${normalizedFile}` : normalizedFile
  }, [folderPath, fileName])

  const handleSaveNote = useCallback(
    async (e: FormEvent) => {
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
          if (created.folderPath) setSelectedFolder(created.folderPath)
          setNotice(`Saved "${created.fullPath}".`)
        }
        await loadWorkspace()
      } catch (err) {
        setError(err instanceof ApiError ? err.message : 'Failed to save note')
      } finally {
        setSaving(false)
      }
    },
    [fileName, folderPath, content, selectedNote, populateEditor, loadWorkspace],
  )

  const handleDeleteNote = useCallback(async () => {
    if (!selectedNote) return
    setError(null)
    setNotice(null)
    try {
      await notesApi.deleteNote(selectedNote.noteId)
      populateEditor(null, selectedFolder)
      setNotice('Note deleted.')
      await loadWorkspace()
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Failed to delete note')
    }
  }, [selectedNote, selectedFolder, populateEditor, loadWorkspace])

  const handleCreateFolder = useCallback(
    async (path: string) => {
      setError(null)
      setNotice(null)
      try {
        const created = await notesApi.createFolder({ folderPath: path })
        setSelectedFolder(created.folderPath)
        if (!selectedNote) setFolderPath(created.folderPath)
        setNotice(`Created folder "${created.folderPath}".`)
        await loadWorkspace()
      } catch (err) {
        setError(err instanceof ApiError ? err.message : 'Failed to create folder')
      }
    },
    [selectedNote, loadWorkspace],
  )

  const handleRenameFolder = useCallback(
    async (oldPath: string, newPath: string) => {
      setError(null)
      setNotice(null)
      try {
        await notesApi.renameFolder({ oldPath, newPath })
        if (selectedFolder === oldPath) setSelectedFolder(newPath)
        setNotice(`Renamed folder "${oldPath}" to "${newPath}".`)
        await loadWorkspace()
      } catch (err) {
        setError(err instanceof ApiError ? err.message : 'Failed to rename folder')
      }
    },
    [selectedFolder, loadWorkspace],
  )

  const handleDeleteFolder = useCallback(
    async (path: string) => {
      setError(null)
      setNotice(null)
      try {
        await notesApi.deleteFolder(path)
        if (selectedFolder === path || selectedFolder.startsWith(`${path}/`)) {
          setSelectedFolder('')
        }
        if (selectedNote && (selectedNote.folderPath === path || selectedNote.folderPath.startsWith(`${path}/`))) {
          populateEditor(null, '')
        }
        setNotice(`Deleted folder "${path}".`)
        await loadWorkspace()
      } catch (err) {
        setError(err instanceof ApiError ? err.message : 'Failed to delete folder')
      }
    },
    [selectedFolder, selectedNote, populateEditor, loadWorkspace],
  )

  return (
    <div className="space-y-4">
      <div className="flex flex-wrap items-center justify-between gap-4">
        <div>
          <Badge tone="brand">Notes IDE · Markdown</Badge>
          <h1 className="mt-1.5 font-display text-2xl sm:text-3xl font-bold text-ink">Notes Workspace</h1>
          <p className="mt-0.5 text-xs sm:text-sm text-ink-muted">
            Organize notes in folders (<code className="font-mono">online/java/springboot.md</code>) and collapse or maximise panes anytime.
          </p>
        </div>
        <div className="flex items-center gap-2">
          <Button type="button" onClick={() => populateEditor(null, selectedFolder)}>
            + New Note
          </Button>
          <Button type="button" variant="outline" onClick={loadWorkspace} disabled={loading}>
            {loading ? 'Refreshing...' : 'Refresh'}
          </Button>
        </div>
      </div>

      {error && (
        <div className="rounded-lg bg-danger-container px-4 py-2.5 text-xs font-medium text-on-danger-container">
          {error}
        </div>
      )}
      {notice && (
        <div className="rounded-lg bg-success-container px-4 py-2.5 text-xs font-medium text-ink">
          {notice}
        </div>
      )}

      {/* VS Code-style 2-Pane Layout: Collapsible File Explorer + Minimisable/Maximisable Editor */}
      <div className="flex flex-col lg:flex-row gap-3 items-stretch">
        <div className={explorerCollapsed ? 'lg:w-10 shrink-0' : 'lg:w-72 shrink-0'}>
          <FileExplorer
            title="Notes Explorer"
            files={explorerFiles}
            folders={allFolderPaths}
            selectedFileId={selectedNote?.noteId}
            selectedFolderPath={selectedFolder}
            collapsed={explorerCollapsed}
            onToggleCollapse={() => setExplorerCollapsed((c) => !c)}
            onSelectFile={(item) => {
              const found = noteById.get(item.id) || null
              populateEditor(found)
            }}
            onSelectFolder={(path) => {
              setSelectedFolder(path)
              if (!selectedNote) setFolderPath(path)
            }}
            onNewFile={(targetFolder) => {
              setSelectedFolder(targetFolder)
              populateEditor(null, targetFolder)
            }}
            onCreateFolder={handleCreateFolder}
            onRenameFolder={handleRenameFolder}
            onDeleteFolder={handleDeleteFolder}
          />
        </div>

        <div className="flex-1 min-w-0">
          <NoteEditorPane
            fileName={fileName}
            folderPath={folderPath}
            fullPath={liveFullPath}
            content={content}
            courseTitle={selectedNote?.courseTitle}
            folderSuggestions={allFolderPaths}
            isEditingExisting={Boolean(selectedNote)}
            saving={saving}
            minimized={editorMinimized}
            maximized={editorMaximized}
            onToggleMinimize={() => {
              setEditorMinimized((m) => !m)
              if (editorMaximized) setEditorMaximized(false)
            }}
            onToggleMaximize={() => {
              setEditorMaximized((m) => !m)
              if (editorMinimized) setEditorMinimized(false)
            }}
            onFileNameChange={setFileName}
            onFolderPathChange={setFolderPath}
            onContentChange={setContent}
            onSave={handleSaveNote}
            onDelete={handleDeleteNote}
          />
        </div>
      </div>
    </div>
  )
}
