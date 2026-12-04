import { useCallback, useEffect, useState, type FormEvent } from 'react'
import { Link } from 'react-router'
import { ApiError } from '../../shared/api/apiClient'
import { Badge } from '../../shared/components/Badge'
import { Button } from '../../shared/components/Button'
import { Card } from '../../shared/components/Card'
import { Input } from '../../shared/components/Input'
import { useAuth } from '../auth/AuthContext'
import { NotesEditor } from './NotesEditor'
import { notesApi } from './notesApi'
import type { CourseMaterialDto, NoteDto } from './types'

interface CourseNotesPanelProps {
  courseId: string
  courseTitle: string
}

export function CourseNotesPanel({ courseId, courseTitle }: CourseNotesPanelProps) {
  const { user } = useAuth()
  const isStaff = Boolean(user && user.accessLevel <= 3)
  const [notes, setNotes] = useState<NoteDto[]>([])
  const [materials, setMaterials] = useState<CourseMaterialDto[]>([])
  const [matTitle, setMatTitle] = useState('')
  const [matDesc, setMatDesc] = useState('')
  const [matFile, setMatFile] = useState<File | null>(null)
  const [uploadingMat, setUploadingMat] = useState(false)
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
      const [list, matList] = await Promise.all([
        notesApi.getNotes({ courseId }),
        notesApi.getMaterials(courseId).catch(() => []),
      ])
      setNotes(list)
      setMaterials(matList)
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
          visibility: 'PUBLIC',
        })
        setSelectedNote(created)
        setNotice(`Published "${created.fullPath}" for all students in ${courseTitle}.`)
      }
      await loadCourseNotes()
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Failed to save course note')
    } finally {
      setSaving(false)
    }
  }

  const handleUploadMaterial = async (e: FormEvent) => {
    e.preventDefault()
    if (!matFile) return
    setUploadingMat(true)
    setError(null)
    setNotice(null)
    try {
      const uploaded = await notesApi.uploadMaterial({
        courseId,
        courseTitle,
        title: matTitle.trim() || matFile.name,
        description: matDesc.trim(),
        file: matFile,
      })
      setMatTitle('')
      setMatDesc('')
      setMatFile(null)
      setNotice(`Shared "${uploaded.title}" (${uploaded.fileName}) with students.`)
      await loadCourseNotes()
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Failed to upload course material')
    } finally {
      setUploadingMat(false)
    }
  }

  const handleDownloadMaterial = async (mat: CourseMaterialDto) => {
    setError(null)
    try {
      const blob = await notesApi.downloadMaterial(mat.materialId)
      const url = URL.createObjectURL(blob)
      const a = document.createElement('a')
      a.href = url
      a.download = mat.fileName
      a.click()
      URL.revokeObjectURL(url)
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Failed to download material')
    }
  }

  const handleDeleteMaterial = async (materialId: string) => {
    setError(null)
    try {
      await notesApi.deleteMaterial(materialId)
      setNotice('Material removed.')
      await loadCourseNotes()
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Failed to delete material')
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
        <div className="flex flex-wrap items-center gap-2">
          {isStaff && (
            <Button type="button" variant="outline" className="px-2.5 py-1 text-xs" onClick={() => openNote(null)}>
              + Publish Course Note
            </Button>
          )}
          <Link
            to={`/studio?roomId=${encodeURIComponent(`course-${courseId}`)}&courseId=${encodeURIComponent(courseId)}`}
            className="text-xs font-semibold text-brand hover:underline"
          >
            Course Whiteboard →
          </Link>
          <Link to="/notes" className="text-xs font-semibold text-brand hover:underline">
            Personal Notes →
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
              {isStaff && (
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
              )}
            </div>
          ))}
        </div>
      )}

      {!loading && notes.length === 0 && !showEditor && (
        <p className="text-xs text-ink-muted">
          {isStaff
            ? 'No public notes for this course yet. Click "+ Publish Course Note" to share one with students.'
            : 'No teacher-shared course notes yet. Your private notes live in Personal Notes.'}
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
                readOnly={!isStaff}
                onChange={(e) => setFileName(e.target.value)}
                required
              />
            </div>
            <div className="flex items-center gap-2">
              <Button type="button" variant="ghost" className="px-2.5 py-1 text-xs" onClick={() => setShowEditor(false)}>
                Close
              </Button>
              {isStaff && (
                <Button type="submit" className="px-3 py-1 text-xs" disabled={saving}>
                  {saving ? 'Saving...' : selectedNote ? 'Update Note' : 'Publish Note'}
                </Button>
              )}
            </div>
          </div>
          <NotesEditor content={content} onChange={setContent} readOnly={!isStaff} />
        </form>
      )}

      {/* Teacher-Shared Course Materials (PDF, Markdown, Handouts) */}
      <div className="pt-3 border-t border-outline-variant/50 space-y-2.5">
        <div className="flex items-center justify-between">
          <h4 className="font-display text-xs font-semibold uppercase tracking-wider text-ink-muted">
            Teacher Study Materials &amp; Handouts ({materials.length})
          </h4>
        </div>

        {isStaff && (
          <form onSubmit={handleUploadMaterial} className="grid gap-2 sm:grid-cols-4 items-end rounded-xl border border-outline-variant/60 bg-surface-low p-3">
            <Input
              label="Material Title"
              placeholder="e.g. Week 1 Slides (PDF/MD)"
              value={matTitle}
              onChange={(e) => setMatTitle(e.target.value)}
            />
            <Input
              label="Description"
              placeholder="Optional summary"
              value={matDesc}
              onChange={(e) => setMatDesc(e.target.value)}
            />
            <div>
              <label className="block text-xs font-semibold text-ink-muted mb-1">File (PDF / MD / Any)</label>
              <input
                type="file"
                onChange={(e) => setMatFile(e.target.files?.[0] || null)}
                required
                className="w-full text-xs text-ink file:mr-2 file:rounded-md file:border-0 file:bg-brand-container file:px-2.5 file:py-1 file:text-xs file:font-semibold file:text-white"
              />
            </div>
            <Button type="submit" disabled={uploadingMat || !matFile}>
              {uploadingMat ? 'Uploading...' : 'Share Material'}
            </Button>
          </form>
        )}

        {materials.length > 0 ? (
          <div className="space-y-1.5">
            {materials.map((m) => (
              <div
                key={m.materialId}
                className="flex flex-wrap items-center justify-between gap-2 rounded-lg border border-outline-variant/50 bg-surface-low px-3 py-2 text-xs"
              >
                <div className="min-w-0">
                  <p className="font-semibold text-ink truncate">📎 {m.title}</p>
                  <p className="font-mono text-[10px] text-ink-muted truncate">
                    {m.fileName} · {(m.fileSize / 1024).toFixed(1)} KB · shared by {m.uploadedByUsername}
                  </p>
                </div>
                <div className="flex items-center gap-1.5">
                  <Button
                    type="button"
                    variant="outline"
                    className="px-2.5 py-1 text-[11px]"
                    onClick={() => handleDownloadMaterial(m)}
                  >
                    Download
                  </Button>
                  {isStaff && (
                    <Button
                      type="button"
                      variant="ghost"
                      className="px-2 py-1 text-[11px] text-danger"
                      onClick={() => handleDeleteMaterial(m.materialId)}
                    >
                      Delete
                    </Button>
                  )}
                </div>
              </div>
            ))}
          </div>
        ) : (
          <p className="text-xs text-ink-muted">
            No teacher-shared PDFs or handouts for this course yet.
          </p>
        )}
      </div>
    </Card>
  )
}
