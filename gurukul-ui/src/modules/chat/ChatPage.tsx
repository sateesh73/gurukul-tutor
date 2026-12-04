import { useCallback, useEffect, useMemo, useState, type FormEvent } from 'react'
import { ApiError } from '../../shared/api/apiClient'
import { Badge } from '../../shared/components/Badge'
import { Button } from '../../shared/components/Button'
import { Card } from '../../shared/components/Card'
import { Input, Select } from '../../shared/components/Input'
import { useAuth } from '../auth/AuthContext'
import { courseApi } from '../course/courseApi'
import type { CourseDto } from '../course/types'
import { RocketChatEmbed } from './RocketChatEmbed'
import { chatApi } from './chatApi'
import type { ChatMessageDto, ChatRoomDto, ChatRoomType, ChatSessionDto } from './types'

export function ChatPage() {
  const { user } = useAuth()
  const [session, setSession] = useState<ChatSessionDto | null>(null)
  const [rooms, setRooms] = useState<ChatRoomDto[]>([])
  const [courses, setCourses] = useState<CourseDto[]>([])
  const [selectedRoom, setSelectedRoom] = useState<ChatRoomDto | null>(null)
  const [messages, setMessages] = useState<ChatMessageDto[]>([])
  const [draft, setDraft] = useState('')
  const [useRocketEmbed, setUseRocketEmbed] = useState(false)

  // New study group modal/form
  const [showNewGroup, setShowNewGroup] = useState(false)
  const [groupName, setGroupName] = useState('')
  const [groupType, setGroupType] = useState<ChatRoomType>('STUDY_GROUP')
  const [groupCourseId, setGroupCourseId] = useState('')
  const [memberListText, setMemberListText] = useState('')

  const [loading, setLoading] = useState(true)
  const [sending, setSending] = useState(false)
  const [error, setError] = useState<string | null>(null)
  const [notice, setNotice] = useState<string | null>(null)

  const loadWorkspace = useCallback(async () => {
    setLoading(true)
    setError(null)
    try {
      const [sess, roomList, courseList] = await Promise.all([
        chatApi.getSession().catch(() => null),
        chatApi.getRooms(),
        courseApi.getCourses().catch(() => []),
      ])
      setSession(sess)
      setRooms(roomList)
      setCourses(courseList)
      if (!selectedRoom && roomList.length > 0) {
        setSelectedRoom(roomList[0])
      }
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Failed to load chat workspace')
    } finally {
      setLoading(false)
    }
  }, [selectedRoom])

  useEffect(() => {
    void loadWorkspace()
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [])

  const loadMessages = useCallback(async (roomId: string) => {
    try {
      const list = await chatApi.getMessages(roomId)
      setMessages(list)
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Failed to load messages')
    }
  }, [])

  useEffect(() => {
    if (!selectedRoom?.roomId) {
      setMessages([])
      return
    }
    void loadMessages(selectedRoom.roomId)
  }, [selectedRoom?.roomId, loadMessages])

  const handleCreateGroup = async (e: FormEvent) => {
    e.preventDefault()
    if (!groupName.trim()) return
    setError(null)
    setNotice(null)
    try {
      const course = courses.find((c) => c.courseId === groupCourseId)
      const members = memberListText
        .split(',')
        .map((s) => s.trim())
        .filter(Boolean)
      const created = await chatApi.createRoom({
        name: groupName.trim(),
        roomType: groupType,
        courseId: course?.courseId,
        courseTitle: course?.name,
        memberUsernames: members,
      })
      setGroupName('')
      setMemberListText('')
      setShowNewGroup(false)
      setSelectedRoom(created)
      setNotice(`Created "${created.name}".`)
      await loadWorkspace()
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Failed to create group')
    }
  }

  const handleSend = async (e: FormEvent) => {
    e.preventDefault()
    if (!selectedRoom || !draft.trim()) return
    setSending(true)
    setError(null)
    try {
      const sent = await chatApi.sendMessage(selectedRoom.roomId, draft.trim())
      setMessages((prev) => [...prev, sent])
      setDraft('')
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Failed to send message')
    } finally {
      setSending(false)
    }
  }

  const courseRooms = useMemo(
    () => rooms.filter((r) => r.roomType === 'COURSE_DISCUSSION'),
    [rooms],
  )
  const studyGroups = useMemo(
    () => rooms.filter((r) => r.roomType !== 'COURSE_DISCUSSION'),
    [rooms],
  )

  return (
    <div className="space-y-5">
      <div className="flex flex-wrap items-center justify-between gap-4">
        <div>
          <Badge tone="brand">Study Groups &amp; Course Doubts</Badge>
          <h1 className="mt-2 font-display text-3xl font-bold text-ink">Chat &amp; Study Rooms</h1>
          <p className="mt-1 text-sm text-ink-muted">
            Discuss course doubts with teachers, create private group study rooms, or launch the embedded Rocket.Chat workspace.
          </p>
        </div>

        <div className="flex flex-wrap items-center gap-2">
          {session?.rocketChatEnabled && session.loginToken && (
            <Button
              type="button"
              variant={useRocketEmbed ? 'primary' : 'outline'}
              onClick={() => setUseRocketEmbed((v) => !v)}
            >
              {useRocketEmbed ? 'Switch to Native Chat' : 'Open Rocket.Chat Embed'}
            </Button>
          )}
          <Button type="button" onClick={() => setShowNewGroup((v) => !v)}>
            + New Study Group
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

      <div className="grid gap-4 lg:grid-cols-12 items-start">
        {/* Left Sidebar: Rooms */}
        <Card className="lg:col-span-4 space-y-4 p-4">
          {showNewGroup && (
            <form onSubmit={handleCreateGroup} className="space-y-2.5 rounded-xl border border-outline-variant bg-surface-low p-3">
              <p className="text-xs font-semibold text-ink">Create Study Group / Room</p>
              <Input
                label="Group Name"
                placeholder="e.g. Spring Boot Doubt Squad"
                value={groupName}
                onChange={(e) => setGroupName(e.target.value)}
                required
              />
              <Select
                label="Room Type"
                value={groupType}
                onChange={(e) => setGroupType(e.target.value as ChatRoomType)}
              >
                <option value="STUDY_GROUP">Private Study Group</option>
                <option value="DIRECT">Direct Discussion</option>
              </Select>
              <Select
                label="Link Course (Optional)"
                value={groupCourseId}
                onChange={(e) => setGroupCourseId(e.target.value)}
              >
                <option value="">General Study</option>
                {courses.map((c) => (
                  <option key={c.courseId} value={c.courseId}>
                    {c.name}
                  </option>
                ))}
              </Select>
              <Input
                label="Invite Usernames (comma-separated)"
                placeholder="e.g. ananya, rohan"
                value={memberListText}
                onChange={(e) => setMemberListText(e.target.value)}
              />
              <div className="flex justify-end gap-2">
                <Button type="button" variant="ghost" className="px-2.5 py-1 text-xs" onClick={() => setShowNewGroup(false)}>
                  Cancel
                </Button>
                <Button type="submit" className="px-3 py-1 text-xs">
                  Create Group
                </Button>
              </div>
            </form>
          )}

          <div className="space-y-2">
            <h2 className="font-mono text-[11px] font-bold uppercase tracking-wider text-ink-muted">
              My Study Groups ({studyGroups.length})
            </h2>
            <div className="space-y-1">
              {studyGroups.map((r) => (
                <button
                  key={r.roomId}
                  type="button"
                  onClick={() => setSelectedRoom(r)}
                  className={`w-full text-left rounded-lg px-3 py-2 text-xs transition-colors cursor-pointer border ${
                    selectedRoom?.roomId === r.roomId
                      ? 'border-brand bg-tertiary-container/40 font-semibold text-ink'
                      : 'border-outline-variant/40 bg-surface-low text-ink hover:bg-surface-container'
                  }`}
                >
                  <div className="flex items-center justify-between gap-2">
                    <span className="truncate">🔒 {r.name}</span>
                    <span className="font-mono text-[10px] text-ink-muted">
                      {r.memberUsernames.length}
                    </span>
                  </div>
                </button>
              ))}
              {studyGroups.length === 0 && (
                <p className="text-xs text-ink-muted py-2">
                  No private study groups yet. Create one to collaborate!
                </p>
              )}
            </div>
          </div>

          <div className="space-y-2 pt-2 border-t border-outline-variant/50">
            <h2 className="font-mono text-[11px] font-bold uppercase tracking-wider text-ink-muted">
              Course Discussions ({courseRooms.length})
            </h2>
            <div className="space-y-1">
              {courseRooms.map((r) => (
                <button
                  key={r.roomId}
                  type="button"
                  onClick={() => setSelectedRoom(r)}
                  className={`w-full text-left rounded-lg px-3 py-2 text-xs transition-colors cursor-pointer border ${
                    selectedRoom?.roomId === r.roomId
                      ? 'border-brand bg-tertiary-container/40 font-semibold text-ink'
                      : 'border-outline-variant/40 bg-surface-low text-ink hover:bg-surface-container'
                  }`}
                >
                  <p className="truncate">💬 {r.name}</p>
                </button>
              ))}
              {courseRooms.length === 0 && (
                <p className="text-xs text-ink-muted py-2">
                  Open any course to start its discussion room.
                </p>
              )}
            </div>
          </div>
        </Card>

        {/* Right: Chat Messages or Rocket.Chat Iframe */}
        <Card className="lg:col-span-8 p-5 space-y-4">
          {useRocketEmbed && session?.rocketChatEnabled && session.loginToken ? (
            <RocketChatEmbed
              rocketChatUrl={session.rocketChatUrl}
              loginToken={session.loginToken}
              roomName={selectedRoom?.rocketChatRoomName}
            />
          ) : selectedRoom ? (
            <>
              <div className="flex flex-wrap items-center justify-between gap-2 border-b border-outline-variant/50 pb-3">
                <div>
                  <div className="flex items-center gap-2">
                    <h2 className="font-display text-lg font-bold text-ink">{selectedRoom.name}</h2>
                    <Badge tone="brand">{selectedRoom.roomType}</Badge>
                  </div>
                  <p className="text-xs text-ink-muted">
                    Members: {selectedRoom.memberUsernames.join(', ')}
                  </p>
                </div>
                <Button
                  type="button"
                  variant="outline"
                  className="px-2.5 py-1 text-xs"
                  onClick={() => loadMessages(selectedRoom.roomId)}
                >
                  Sync Messages
                </Button>
              </div>

              <div className="h-[380px] overflow-y-auto space-y-2.5 rounded-xl border border-outline-variant/50 bg-surface-low p-3">
                {messages.map((m) => {
                  const isMine = user?.username === m.senderUsername
                  const isTeacher = m.senderRole === 'TEACHER' || m.senderRole === 'ADMIN' || m.senderRole === 'GURUKUL_ADMIN'
                  return (
                    <div
                      key={m.messageId}
                      className={`rounded-xl px-3.5 py-2.5 text-xs border ${
                        isMine
                          ? 'border-brand/40 bg-tertiary-container/30 ml-8'
                          : 'border-outline-variant/50 bg-surface-lowest mr-8'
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
                {messages.length === 0 && (
                  <p className="py-16 text-center text-xs text-ink-muted">
                    No messages in this room yet. Say hello!
                  </p>
                )}
              </div>

              <form onSubmit={handleSend} className="flex gap-2">
                <input
                  type="text"
                  placeholder={`Message ${selectedRoom.name}...`}
                  value={draft}
                  onChange={(e) => setDraft(e.target.value)}
                  className="flex-1 rounded-lg border border-outline-variant bg-surface-low px-3 py-2 text-sm text-ink placeholder:text-ink-muted focus:border-brand focus:outline-none"
                />
                <Button type="submit" disabled={sending}>
                  {sending ? 'Sending...' : 'Send'}
                </Button>
              </form>
            </>
          ) : (
            <div className="py-20 text-center space-y-2">
              <p className="font-display text-base font-semibold text-ink">
                Select or Create a Chat Room
              </p>
              <p className="text-xs text-ink-muted">
                Choose a course discussion or create a private study group on the left.
              </p>
            </div>
          )}
        </Card>
      </div>
    </div>
  )
}
