import { useCallback, useEffect, useState, type FormEvent } from 'react'
import { Link } from 'react-router'
import { ApiError } from '../../shared/api/apiClient'
import { Badge } from '../../shared/components/Badge'
import { Button } from '../../shared/components/Button'
import { Card } from '../../shared/components/Card'
import { Input } from '../../shared/components/Input'
import { NotesEditor } from './NotesEditor'
import { notesApi } from './notesApi'
import type { NoteDto } from './types'

interface CourseNotesPanelProps {
  courseId: string
  courseTitle: string
}

export function CourseNotesPanel({ courseId, courseTitle }: CourseNotesPanelProps) {
  const [notes, setNotes] = useState<NoteDto[]>([])
  const [selectedNote, setSelectedNote] = useState<NoteDto | null>(null)
  const [fileName, setFileName] = useState('')
  const [content, setContent] = useState('<p></p>')
  const [showEditor, setShowEditor] = useState(false)
  const [loading, setLoading] = useState(false)
  const [saving, setSaving] = useState(false)
  const [error, setError] = useState<string | null>(null)
  const [notice, setNotice] = useState<string | null>(null)

  const loadCourseNotes = useCallback(async () => {
    setLoading(true)
    setError(null)
    try {
      const list = await notesApi.getNotes({ courseId })
      setNotes(list)
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Failed to load course notes')
    } finally {
      setLoading(false)
    }
  }, [courseId])

  useEffect(() => {
    setSelectedNote(null)
    setShowEditor(false)
    setFileName('')
    setContent('<p></p>')
    void loadCourseNotes()
  }, [loadCourseNotes])

  const openNote = (note: NoteDto | null) => {
    setSelectedNote(note)
    setShowEditor(true)
    setNotice(null)
    setError(null)
    if (!note) {
      setFileName('')
      setContent(`<h2>${courseTitle}</h2><p>Write your study notes for this course...</p>`)
    } else {
      setFileName(note.fileName)
      setContent(note.content || '<p></p>')
    }
  }

  const handleSave = async (e: FormEvent) => {
    e.preventDefault()
    if (!fileName.trim()) return
    setSaving(true)
    setError(null)
    setNotice(null)
    try {
      if (selectedNote) {
        const updated = await notesApi.updateNote(selectedNote.noteId, {
          fileName: fileName.trim(),
          content,
        })
        setSelectedNote(updated)
        setNotice(`Updated "${updated.fullPath}".`)
      } else {
        const created = await notesApi.createNote({
          folderPath: courseTitle,
          fileName: fileName.trim(),
          content,
          courseId,
          courseTitle,
        })
        setSelectedNote(created)
        setNotice(`Saved "${created.fullPath}" under folder "${courseTitle}".`)
      }
      await loadCourseNotes()
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Failed to save course note')
    } finally {
      setSaving(false)
    }
  }

  const handleDelete = async (noteId: string) => {
    setError(null)
    setNotice(null)
    try {
      await notesApi.deleteNote(noteId)
      if (selectedNote?.noteId === noteId) {
        setSelectedNote(null)
        setShowEditor(false)
      }
      setNotice('Course note deleted.')
      await loadCourseNotes()
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Failed to delete course note')
    }
  }

  return (
    <Card className="space-y-3">
      <div className="flex flex-wrap items-center justify-between gap-2">
        <div>
          <div className="flex items-center gap-2">
            <h3 className="font-display text-sm font-semibold text-ink">Course Notes</h3>
            <Badge tone="brand">{notes.length}</Badge>
          </div>
          <p className="text-xs text-ink-muted">
            Notes taken here are saved under the <span className="font-mono">{courseTitle}</span> folder in your Notes workspace.
          </p>
        </div>
        <div className="flex items-center gap-2">
          <Button type="button" variant="outline" className="px-2.5 py-1 text-xs" onClick={() => openNote(null)}>
            + Take Note
          </Button>
          <Link to="/notes" className="text-xs font-semibold text-brand hover:underline">
            Open Notes →
          </Link>
        </div>
      </div>

      {error && (
        <div className="rounded-lg bg-danger-container px-3 py-2 text-xs text-on-danger-container">
          {error}
        </div>
      )}
      {notice && (
        <div className="rounded-lg bg-success-container px-3 py-2 text-xs text-ink">
          {notice}
        </div>
      )}

      {!loading && notes.length > 0 && (
        <div className="space-y-1.5">
          {notes.map((n) => (
            <div
              key={n.noteId}
              className={`flex flex-wrap items-center justify-between gap-2 rounded-lg border px-3 py-2 text-xs cursor-pointer transition-colors ${
                selectedNote?.noteId === n.noteId && showEditor
                  ? 'border-brand bg-tertiary-container/40'
                  : 'border-outline-variant/50 bg-surface-low hover:bg-surface-container'
              }`}
              onClick={() => openNote(n)}
            >
              <div className="min-w-0">
                <p className="font-semibold text-ink truncate">{n.fileName}</p>
                <p className="font-mono text-[10px] text-ink-muted truncate">{n.fullPath}</p>
              </div>
              <Button
                type="button"
                variant="ghost"
                className="px-2 py-0.5 text-[11px] text-danger"
                onClick={(e) => {
                  e.stopPropagation()
                  void handleDelete(n.noteId)
                }}
              >
                Delete
              </Button>
            </div>
          ))}
        </div>
      )}

      {!loading && notes.length === 0 && !showEditor && (
        <p className="text-xs text-ink-muted">
          No notes for this course yet. Click &ldquo;+ Take Note&rdquo; while learning.
        </p>
      )}

      {showEditor && (
        <form onSubmit={handleSave} className="space-y-3 rounded-xl border border-outline-variant/60 bg-surface-low p-3">
          <div className="flex flex-wrap items-end justify-between gap-2">
            <div className="flex-1 min-w-[200px]">
              <Input
                label="Note File Name"
                placeholder="e.g. lecture-1.md"
                value={fileName}
                onChange={(e) => setFileName(e.target.value)}
                required
              />
            </div>
            <div className="flex items-center gap-2">
              <Button type="button" variant="ghost" className="px-2.5 py-1 text-xs" onClick={() => setShowEditor(false)}>
                Close
              </Button>
              <Button type="submit" className="px-3 py-1 text-xs" disabled={saving}>
                {saving ? 'Saving...' : selectedNote ? 'Update Note' : 'Save Note'}
              </Button>
            </div>
          </div>
          <NotesEditor content={content} onChange={setContent} />
        </form>
      )}
    </Card>
  )
}
