import { useCallback, useEffect, useState, type FormEvent } from 'react'
import { Link } from 'react-router'
import { ApiError } from '../../shared/api/apiClient'
import { Badge } from '../../shared/components/Badge'
import { Button } from '../../shared/components/Button'
import { Card } from '../../shared/components/Card'
import { useAuth } from '../auth/AuthContext'
import { chatApi } from './chatApi'
import type { ChatMessageDto, ChatRoomDto } from './types'

interface CourseChatPanelProps {
  courseId: string
  courseTitle: string
}

export function CourseChatPanel({ courseId, courseTitle }: CourseChatPanelProps) {
  const { user } = useAuth()
  const [room, setRoom] = useState<ChatRoomDto | null>(null)
  const [messages, setMessages] = useState<ChatMessageDto[]>([])
  const [draft, setDraft] = useState('')
  const [loading, setLoading] = useState(false)
  const [sending, setSending] = useState(false)
  const [error, setError] = useState<string | null>(null)

  const loadDiscussion = useCallback(async () => {
    setLoading(true)
    setError(null)
    try {
      const courseRoom = await chatApi.getOrCreateCourseRoom(courseId, courseTitle)
      setRoom(courseRoom)
      const msgs = await chatApi.getMessages(courseRoom.roomId)
      setMessages(msgs)
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Failed to load course discussion')
    } finally {
      setLoading(false)
    }
  }, [courseId, courseTitle])

  useEffect(() => {
    void loadDiscussion()
  }, [loadDiscussion])

  const handleSend = async (e: FormEvent) => {
    e.preventDefault()
    if (!room || !draft.trim()) return
    setSending(true)
    setError(null)
    try {
      const sent = await chatApi.sendMessage(room.roomId, draft.trim())
      setMessages((prev) => [...prev, sent])
      setDraft('')
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Failed to post comment')
    } finally {
      setSending(false)
    }
  }

  return (
    <Card className="space-y-3">
      <div className="flex flex-wrap items-center justify-between gap-2">
        <div>
          <div className="flex items-center gap-2">
            <h3 className="font-display text-sm font-semibold text-ink">
              Course Comments &amp; Doubt Chat
            </h3>
            <Badge tone="brand">{messages.length}</Badge>
          </div>
          <p className="text-xs text-ink-muted">
            Ask doubts and discuss lessons with teachers and classmates in real time.
          </p>
        </div>
        <div className="flex items-center gap-2">
          <Button type="button" variant="outline" className="px-2.5 py-1 text-xs" onClick={loadDiscussion} disabled={loading}>
            {loading ? 'Refreshing...' : 'Refresh'}
          </Button>
          <Link to="/chat" className="text-xs font-semibold text-brand hover:underline">
            Open Full Chat →
          </Link>
        </div>
      </div>

      {error && (
        <div className="rounded-lg bg-danger-container px-3 py-2 text-xs text-on-danger-container">
          {error}
        </div>
      )}

      <div className="max-h-64 overflow-y-auto space-y-2 rounded-xl border border-outline-variant/50 bg-surface-low p-3">
        {messages.map((m) => {
          const isMine = user?.username === m.senderUsername
          const isTeacher = m.senderRole === 'TEACHER' || m.senderRole === 'ADMIN' || m.senderRole === 'GURUKUL_ADMIN'
          return (
            <div
              key={m.messageId}
              className={`rounded-lg px-3 py-2 text-xs border ${
                isMine
                  ? 'border-brand/40 bg-tertiary-container/30'
                  : 'border-outline-variant/40 bg-surface-lowest'
              }`}
            >
              <div className="flex items-center justify-between gap-2 mb-1">
                <div className="flex items-center gap-1.5">
                  <span className="font-semibold text-ink">{m.senderUsername}</span>
                  <Badge tone={isTeacher ? 'brand' : 'neutral'}>{m.senderRole}</Badge>
                </div>
                <span className="font-mono text-[10px] text-ink-muted">
                  {new Date(m.createdAt).toLocaleTimeString([], { hour: '2-digit', minute: '2-digit' })}
                </span>
              </div>
              <p className="text-ink whitespace-pre-wrap">{m.content}</p>
            </div>
          )
        })}
        {!loading && messages.length === 0 && (
          <p className="py-4 text-center text-xs text-ink-muted">
            No doubts or comments yet. Start the discussion below!
          </p>
        )}
      </div>

      <form onSubmit={handleSend} className="flex gap-2">
        <input
          type="text"
          placeholder="Ask a doubt or reply to the class..."
          value={draft}
          onChange={(e) => setDraft(e.target.value)}
          className="flex-1 rounded-lg border border-outline-variant bg-surface-low px-3 py-2 text-xs text-ink placeholder:text-ink-muted focus:border-brand focus:outline-none"
        />
        <Button type="submit" disabled={sending || !room}>
          {sending ? 'Sending...' : 'Post'}
        </Button>
      </form>
    </Card>
  )
}
