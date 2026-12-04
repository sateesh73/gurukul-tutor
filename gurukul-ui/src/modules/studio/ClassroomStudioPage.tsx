import { useCallback, useEffect, useState } from 'react'
import { ApiError } from '../../shared/api/apiClient'
import { Badge } from '../../shared/components/Badge'
import { Button } from '../../shared/components/Button'
import { Card } from '../../shared/components/Card'
import { Input, Select } from '../../shared/components/Input'
import { courseApi } from '../course/courseApi'
import type { CourseDto } from '../course/types'
import { CodeSandboxPanel } from './CodeSandboxPanel'
import { studioApi } from './studioApi'
import type { VideoSessionDto, WhiteboardSessionDto } from './types'

type StudioTab = 'whiteboard' | 'video' | 'sandbox'

export function ClassroomStudioPage() {
  const [tab, setTab] = useState<StudioTab>('whiteboard')
  const [roomId, setRoomId] = useState('doubt-session')
  const [wbSession, setWbSession] = useState<WhiteboardSessionDto | null>(null)
  const [videoSession, setVideoSession] = useState<VideoSessionDto | null>(null)
  const [courses, setCourses] = useState<CourseDto[]>([])
  const [wbCourseId, setWbCourseId] = useState('')
  const [wbSummary, setWbSummary] = useState('')
  const [notice, setNotice] = useState<string | null>(null)
  const [error, setError] = useState<string | null>(null)

  useEffect(() => {
    courseApi.getCourses().then(setCourses).catch(() => undefined)
  }, [])

  const loadWhiteboard = useCallback(async () => {
    setError(null)
    try {
      setWbSession(await studioApi.getWhiteboardSession(roomId))
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Failed to initialize whiteboard')
    }
  }, [roomId])

  const loadVideo = useCallback(async () => {
    setError(null)
    try {
      setVideoSession(await studioApi.getVideoSession(roomId))
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Failed to initialize video room')
    }
  }, [roomId])

  useEffect(() => {
    if (tab === 'whiteboard') void loadWhiteboard()
    if (tab === 'video') void loadVideo()
  }, [tab, loadWhiteboard, loadVideo])

  return (
    <div className="space-y-5">
      <div className="flex flex-wrap items-center justify-between gap-4">
        <div>
          <Badge tone="brand">Live Classroom Tools</Badge>
          <h1 className="mt-2 font-display text-3xl font-bold text-ink">Classroom Studio</h1>
          <p className="mt-1 text-sm text-ink-muted">
            Collaborative Whiteboard (WBO), Live Video &amp; Screen Sharing (Jitsi Meet), and Multi-Language Code Sandbox (Judge0).
          </p>
        </div>

        <div className="flex flex-wrap items-center gap-2 rounded-xl border border-outline-variant/60 bg-surface-low p-1">
          {(
            [
              ['whiteboard', 'Whiteboard'],
              ['video', 'Live Video'],
              ['sandbox', 'Code Sandbox'],
            ] as [StudioTab, string][]
          ).map(([key, label]) => (
            <button
              key={key}
              type="button"
              onClick={() => setTab(key)}
              className={`rounded-lg px-3 py-1.5 text-xs font-semibold cursor-pointer transition-colors ${
                tab === key ? 'bg-brand-container text-white' : 'text-ink-muted hover:text-ink'
              }`}
            >
              {label}
            </button>
          ))}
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

      {(tab === 'whiteboard' || tab === 'video') && (
        <Card className="flex flex-wrap items-end gap-3 p-4">
          <div className="flex-1 min-w-[200px]">
            <Input
              label="Session / Room Name"
              value={roomId}
              onChange={(e) => setRoomId(e.target.value)}
            />
          </div>
          <Button
            type="button"
            onClick={() => (tab === 'whiteboard' ? loadWhiteboard() : loadVideo())}
          >
            Join / Refresh Room
          </Button>
        </Card>
      )}

      {tab === 'whiteboard' && wbSession && (
        <Card className="space-y-3 p-4">
          <div className="flex flex-wrap items-center justify-between gap-2">
            <div className="flex items-center gap-2 text-xs">
              <span className="font-mono font-semibold text-ink">{wbSession.roomName}</span>
              <Badge tone="brand">Role: {wbSession.role}</Badge>
            </div>
            <a
              href={wbSession.wboUrl}
              target="_blank"
              rel="noreferrer"
              className="text-xs font-semibold text-brand hover:underline"
            >
              Open Fullscreen ↗
            </a>
          </div>
          <div className="w-full h-[540px] rounded-xl border border-outline-variant/60 overflow-hidden bg-white">
            <iframe
              src={wbSession.wboUrl}
              title="Collaborative Whiteboard"
              className="w-full h-full border-0"
            />
          </div>
          <div className="grid gap-2 sm:grid-cols-4 items-end rounded-xl border border-outline-variant/60 bg-surface-low p-3">
            <Select label="Course Folder" value={wbCourseId} onChange={(e) => setWbCourseId(e.target.value)}>
              <option value="">Whiteboards (General)</option>
              {courses.map((c) => (
                <option key={c.courseId} value={c.courseId}>
                  {c.name}
                </option>
              ))}
            </Select>
            <div className="sm:col-span-2">
              <Input
                label="Board Summary"
                placeholder="e.g. Microservice architecture diagram"
                value={wbSummary}
                onChange={(e) => setWbSummary(e.target.value)}
              />
            </div>
            <Button
              type="button"
              onClick={async () => {
                setError(null)
                setNotice(null)
                try {
                  const c = courses.find((x) => x.courseId === wbCourseId)
                  const saved = await studioApi.saveWhiteboardToNote({
                    roomId,
                    courseId: c?.courseId,
                    courseTitle: c?.name,
                    summary: wbSummary,
                  })
                  setWbSummary('')
                  setNotice(`Saved whiteboard link to Note "${saved.fullPath}".`)
                } catch (err) {
                  setError(err instanceof ApiError ? err.message : 'Failed to save whiteboard to notes')
                }
              }}
            >
              Save Board to Notes
            </Button>
          </div>
        </Card>
      )}

      {tab === 'video' && videoSession && (
        <Card className="space-y-3 p-4">
          <div className="flex flex-wrap items-center justify-between gap-2">
            <div className="flex items-center gap-2 text-xs">
              <span className="font-mono font-semibold text-ink">{videoSession.roomName}</span>
              <Badge tone={videoSession.moderator ? 'brand' : 'neutral'}>
                {videoSession.moderator ? 'Moderator' : 'Participant'}
              </Badge>
            </div>
            <a
              href={videoSession.jitsiUrl}
              target="_blank"
              rel="noreferrer"
              className="text-xs font-semibold text-brand hover:underline"
            >
              Open Jitsi in Tab ↗
            </a>
          </div>
          <div className="w-full h-[540px] rounded-xl border border-outline-variant/60 overflow-hidden bg-black">
            <iframe
              src={videoSession.jitsiUrl}
              title="Jitsi Live Video Class"
              className="w-full h-full border-0"
              allow="camera; microphone; fullscreen; display-capture"
            />
          </div>
        </Card>
      )}

      {tab === 'sandbox' && <CodeSandboxPanel />}
    </div>
  )
}
