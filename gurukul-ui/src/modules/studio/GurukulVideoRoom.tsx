import { useCallback, useEffect, useMemo, useRef, useState } from 'react'
import { ApiError } from '../../shared/api/apiClient'
import { Badge } from '../../shared/components/Badge'
import { Button } from '../../shared/components/Button'
import { Input, Select } from '../../shared/components/Input'
import { courseApi } from '../course/courseApi'
import type { CourseDto, CourseModuleDto } from '../course/types'
import { studioApi } from './studioApi'
import type { VideoPeerInfo } from './types'

interface Props {
  roomName: string
  displayName: string
  moderator: boolean
  courses?: CourseDto[]
  onNotice?: (msg: string | null) => void
  onError?: (msg: string | null) => void
}

interface RemoteStreamEntry {
  peerId: string
  displayName: string
  moderator: boolean
  stream: MediaStream | null
}

function VideoTile({
  stream,
  label,
  isModerator,
  isLocal,
  muted,
  camOff,
}: {
  stream: MediaStream | null
  label: string
  isModerator: boolean
  isLocal?: boolean
  muted?: boolean
  camOff?: boolean
}) {
  const videoRef = useRef<HTMLVideoElement | null>(null)

  const showVideo = Boolean(stream) && !camOff

  useEffect(() => {
    const el = videoRef.current
    if (el && stream) {
      if (el.srcObject !== stream) {
        el.srcObject = stream
      }
      if (showVideo) {
        void el.play().catch(() => undefined)
      }
    }
  }, [stream, showVideo])

  return (
    <div className="relative flex aspect-video items-center justify-center overflow-hidden rounded-2xl border border-outline-variant/60 bg-surface-lowest shadow-sm">
      <video
        ref={videoRef}
        autoPlay
        playsInline
        muted={isLocal}
        className={`h-full w-full object-cover ${isLocal ? 'scale-x-[-1]' : ''} ${showVideo ? '' : 'hidden'}`}
      />
      {!showVideo && (
        <div className="flex flex-col items-center gap-2 text-center">
          <div className="flex h-16 w-16 items-center justify-center rounded-full bg-brand-container/25 text-xl font-bold text-brand ring-2 ring-brand/40">
            {label.slice(0, 2).toUpperCase()}
          </div>
          <span className="text-xs text-ink-muted">
            {camOff ? 'Camera off' : 'Audio / Avatar mode'}
          </span>
        </div>
      )}

      <div className="absolute bottom-2.5 left-2.5 flex items-center gap-1.5 rounded-full bg-black/65 px-2.5 py-1 text-[11px] font-medium text-white backdrop-blur">
        <span>{label}{isLocal ? ' (You)' : ''}</span>
        {isModerator && (
          <span className="rounded bg-brand-container px-1.5 py-0.5 text-[9px] font-semibold uppercase">
            Host
          </span>
        )}
        {muted && <span className="text-red-400">• Muted</span>}
      </div>
    </div>
  )
}

export function GurukulVideoRoom({
  roomName,
  displayName,
  moderator,
  courses = [],
  onNotice,
  onError,
}: Props) {
  const peerId = useMemo(
    () => `${displayName || 'user'}-${Math.random().toString(36).slice(2, 8)}`,
    [displayName],
  )
  const [joined, setJoined] = useState(true)
  const [micMuted, setMicMuted] = useState(false)
  const [camOff, setCamOff] = useState(false)
  const [screenSharing, setScreenSharing] = useState(false)
  const [mediaNotice, setMediaNotice] = useState<string | null>(null)
  const [localStream, setLocalStream] = useState<MediaStream | null>(null)
  const [peers, setPeers] = useState<VideoPeerInfo[]>([])
  const [remoteStreams, setRemoteStreams] = useState<Record<string, MediaStream>>({})

  // Session recording & attach-to-course state (for moderators/teachers)
  const [recording, setRecording] = useState(false)
  const [recordingSeconds, setRecordingSeconds] = useState(0)
  const [recordedFile, setRecordedFile] = useState<File | null>(null)
  const [attachCourseId, setAttachCourseId] = useState('')
  const [courseModules, setCourseModules] = useState<CourseModuleDto[]>([])
  const [attachModuleId, setAttachModuleId] = useState('')
  const [attachTitle, setAttachTitle] = useState('')
  const [attachingRecording, setAttachingRecording] = useState(false)
  const mediaRecorderRef = useRef<MediaRecorder | null>(null)
  const recordedChunksRef = useRef<Blob[]>([])

  const localStreamRef = useRef<MediaStream | null>(null)
  const pcsRef = useRef<Map<string, RTCPeerConnection>>(new Map())
  const iceServersRef = useRef<RTCIceServer[]>([{ urls: 'stun:localhost:3478' }])

  const closeAllConnections = useCallback(() => {
    pcsRef.current.forEach((pc) => pc.close())
    pcsRef.current.clear()
    setRemoteStreams({})
  }, [])

  const stopLocalMedia = useCallback(() => {
    localStreamRef.current?.getTracks().forEach((t) => t.stop())
    localStreamRef.current = null
    setLocalStream(null)
  }, [])

  const createPeerConnection = useCallback(
    (remotePeer: VideoPeerInfo) => {
      const existing = pcsRef.current.get(remotePeer.peerId)
      if (existing) return existing

      const pc = new RTCPeerConnection({
        iceServers: iceServersRef.current,
      })

      if (localStreamRef.current) {
        localStreamRef.current.getTracks().forEach((track) => {
          pc.addTrack(track, localStreamRef.current!)
        })
      }

      pc.onicecandidate = (ev) => {
        if (ev.candidate) {
          void studioApi
            .sendVideoSignal({
              roomName,
              fromPeerId: peerId,
              toPeerId: remotePeer.peerId,
              type: 'ice',
              payload: JSON.stringify(ev.candidate),
            })
            .catch(() => undefined)
        }
      }

      pc.ontrack = (ev) => {
        const [stream] = ev.streams
        if (stream) {
          setRemoteStreams((prev) => ({ ...prev, [remotePeer.peerId]: stream }))
        }
      }

      pc.onconnectionstatechange = () => {
        if (pc.connectionState === 'failed' || pc.connectionState === 'closed') {
          pcsRef.current.delete(remotePeer.peerId)
        }
      }

      pcsRef.current.set(remotePeer.peerId, pc)
      return pc
    },
    [peerId, roomName],
  )

  useEffect(() => {
    if (!joined) return

    let active = true

    const start = async () => {
      try {
        if (navigator.mediaDevices?.getUserMedia) {
          const stream = await navigator.mediaDevices.getUserMedia({ video: true, audio: true })
          if (!active) {
            stream.getTracks().forEach((t) => t.stop())
            return
          }
          localStreamRef.current = stream
          setLocalStream(stream)
          setMediaNotice(null)
        } else {
          setMediaNotice('Camera/microphone unavailable in this browser context — joined in listen-only mode.')
        }
      } catch {
        setMediaNotice('Camera/microphone permission not granted — joined in avatar mode.')
      }

      try {
        const res = (await studioApi.joinVideoRoom(roomName, peerId)) as {
          peers?: VideoPeerInfo[]
          iceServers?: RTCIceServer[]
        }
        if (!active) return
        if (Array.isArray(res.iceServers) && res.iceServers.length > 0) {
          iceServersRef.current = res.iceServers
        }
        setPeers(res.peers || [])
        for (const remote of res.peers || []) {
          if (peerId < remote.peerId && typeof RTCPeerConnection !== 'undefined') {
            const pc = createPeerConnection(remote)
            const offer = await pc.createOffer()
            await pc.setLocalDescription(offer)
            await studioApi.sendVideoSignal({
              roomName,
              fromPeerId: peerId,
              toPeerId: remote.peerId,
              type: 'offer',
              payload: JSON.stringify(offer),
            })
          }
        }
      } catch {
        // Safe in unit tests / offline
      }
    }

    void start()

    const pollTimer = window.setInterval(async () => {
      if (!active) return
      try {
        const res = await studioApi.pollVideoSignals(roomName, peerId)
        if (!active) return
        setPeers(res.peers || [])

        for (const sig of res.signals || []) {
          if (sig.type === 'room-ended' || sig.type === 'kicked') {
            setMediaNotice(
              sig.type === 'room-ended'
                ? `Live session ended by ${sig.fromName}.`
                : `You were removed from the session by ${sig.fromName}.`,
            )
            setJoined(false)
            return
          }
          if (typeof RTCPeerConnection === 'undefined') continue
          const remoteInfo: VideoPeerInfo = {
            peerId: sig.fromPeerId,
            displayName: sig.fromName,
            moderator: false,
            lastSeenEpoch: Date.now() / 1000,
          }
          const pc = createPeerConnection(remoteInfo)
          if (sig.type === 'offer') {
            await pc.setRemoteDescription(JSON.parse(sig.payload))
            const answer = await pc.createAnswer()
            await pc.setLocalDescription(answer)
            await studioApi.sendVideoSignal({
              roomName,
              fromPeerId: peerId,
              toPeerId: sig.fromPeerId,
              type: 'answer',
              payload: JSON.stringify(answer),
            })
          } else if (sig.type === 'answer') {
            await pc.setRemoteDescription(JSON.parse(sig.payload))
          } else if (sig.type === 'ice') {
            await pc.addIceCandidate(JSON.parse(sig.payload))
          }
        }
      } catch {
        // Ignore transient poll errors
      }
    }, 2000)

    return () => {
      active = false
      window.clearInterval(pollTimer)
      closeAllConnections()
      stopLocalMedia()
      void studioApi.leaveVideoRoom(roomName, peerId).catch(() => undefined)
    }
  }, [joined, roomName, peerId, createPeerConnection, closeAllConnections, stopLocalMedia])

  const toggleMic = () => {
    const next = !micMuted
    localStreamRef.current?.getAudioTracks().forEach((t) => {
      t.enabled = !next
    })
    setMicMuted(next)
  }

  const toggleCam = async () => {
    const next = !camOff
    const tracks = localStreamRef.current?.getVideoTracks() ?? []
    if (!next && (tracks.length === 0 || tracks.every((t) => t.readyState === 'ended'))) {
      try {
        if (navigator.mediaDevices?.getUserMedia) {
          const camStream = await navigator.mediaDevices.getUserMedia({ video: true, audio: !micMuted })
          const newVideoTrack = camStream.getVideoTracks()[0]
          if (newVideoTrack) {
            pcsRef.current.forEach((pc) => {
              const sender = pc.getSenders().find((s) => s.track?.kind === 'video')
              if (sender) void sender.replaceTrack(newVideoTrack)
            })
            localStreamRef.current = camStream
            setLocalStream(camStream)
          }
        }
      } catch {
        // Ignore permission error
      }
    } else {
      tracks.forEach((t) => {
        t.enabled = !next
      })
    }
    setCamOff(next)
  }

  const toggleScreenShare = async () => {
    if (screenSharing) {
      try {
        const camStream = await navigator.mediaDevices.getUserMedia({ video: true, audio: !micMuted })
        const videoTrack = camStream.getVideoTracks()[0]
        pcsRef.current.forEach((pc) => {
          const sender = pc.getSenders().find((s) => s.track?.kind === 'video')
          if (sender && videoTrack) void sender.replaceTrack(videoTrack)
        })
        localStreamRef.current?.getVideoTracks().forEach((t) => t.stop())
        localStreamRef.current = camStream
        setLocalStream(camStream)
      } catch {
        // Ignore
      }
      setScreenSharing(false)
      return
    }

    try {
      if (!navigator.mediaDevices?.getDisplayMedia) return
      const screenStream = await navigator.mediaDevices.getDisplayMedia({ video: true })
      const screenTrack = screenStream.getVideoTracks()[0]
      if (!screenTrack) return
      pcsRef.current.forEach((pc) => {
        const sender = pc.getSenders().find((s) => s.track?.kind === 'video')
        if (sender) void sender.replaceTrack(screenTrack)
      })
      screenTrack.onended = () => setScreenSharing(false)
      setLocalStream(screenStream)
      setScreenSharing(true)
    } catch {
      // User cancelled screen share
    }
  }

  const remoteEntries: RemoteStreamEntry[] = peers.map((p) => ({
    peerId: p.peerId,
    displayName: p.displayName,
    moderator: p.moderator,
    stream: remoteStreams[p.peerId] || null,
  }))

  useEffect(() => {
    if (!recording) return
    const timer = window.setInterval(() => setRecordingSeconds((s) => s + 1), 1000)
    return () => window.clearInterval(timer)
  }, [recording])

  useEffect(() => {
    if (!attachCourseId && courses.length > 0) {
      setAttachCourseId(courses[0].courseId)
    }
  }, [attachCourseId, courses])

  useEffect(() => {
    if (!attachCourseId) {
      setCourseModules([])
      setAttachModuleId('')
      return
    }
    courseApi
      .getCourseById(attachCourseId)
      .then((detail) => {
        const mods = detail.modules || []
        setCourseModules(mods)
        setAttachModuleId(mods[0]?.moduleId || '')
      })
      .catch(() => {
        setCourseModules([])
        setAttachModuleId('')
      })
  }, [attachCourseId])

  const startRecording = () => {
    const stream = localStreamRef.current
    if (!stream || typeof MediaRecorder === 'undefined') {
      setMediaNotice('Enable camera, microphone, or screen share to record this session.')
      return
    }
    try {
      const mimeType = MediaRecorder.isTypeSupported('video/webm;codecs=vp8,opus')
        ? 'video/webm;codecs=vp8,opus'
        : 'video/webm'
      const recorder = new MediaRecorder(stream, { mimeType })
      recordedChunksRef.current = []
      recorder.ondataavailable = (ev) => {
        if (ev.data && ev.data.size > 0) {
          recordedChunksRef.current.push(ev.data)
        }
      }
      recorder.onstop = () => {
        const blob = new Blob(recordedChunksRef.current, { type: 'video/webm' })
        const fileName = `${roomName.toLowerCase()}-${Date.now()}.webm`
        setRecordedFile(new File([blob], fileName, { type: 'video/webm' }))
        setAttachTitle(`Live Session: ${roomName}`)
      }
      recorder.start(1000)
      mediaRecorderRef.current = recorder
      setRecordedFile(null)
      setRecordingSeconds(0)
      setRecording(true)
    } catch {
      setMediaNotice('Browser could not start session recording.')
    }
  }

  const stopRecording = () => {
    if (mediaRecorderRef.current && mediaRecorderRef.current.state !== 'inactive') {
      mediaRecorderRef.current.stop()
    }
    setRecording(false)
  }

  const handleAttachRecording = async () => {
    if (!recordedFile || !attachCourseId || !attachModuleId) {
      onError?.('Please select a course and module before attaching the recording.')
      return
    }
    onError?.(null)
    onNotice?.(null)
    setAttachingRecording(true)
    try {
      const durationMinutes = Math.max(1, Math.round(recordingSeconds / 60))
      const lesson = await courseApi.uploadVideoLesson(attachCourseId, attachModuleId, {
        title: attachTitle.trim() || `Live Session: ${roomName}`,
        durationMinutes,
        preview: false,
        file: recordedFile,
      })
      await studioApi
        .markRecordingAttached({
          roomName,
          courseId: attachCourseId,
          lessonId: lesson.lessonId,
          title: lesson.title,
        })
        .catch(() => undefined)
      onNotice?.(`Recording attached to course lesson "${lesson.title}".`)
      setRecordedFile(null)
    } catch (err) {
      onError?.(err instanceof ApiError ? err.message : 'Failed to attach recording to course')
    } finally {
      setAttachingRecording(false)
    }
  }

  const formatDuration = (sec: number) => {
    const m = Math.floor(sec / 60)
    const s = sec % 60
    return `${String(m).padStart(2, '0')}:${String(s).padStart(2, '0')}`
  }

  return (
    <div className="space-y-3" aria-label="Gurukul Live Video Room">
      <div className="flex flex-wrap items-center justify-between gap-2">
        <div className="flex items-center gap-2 text-xs">
          <span className="inline-block h-2 w-2 rounded-full bg-emerald-400 animate-pulse" />
          <span className="font-mono font-semibold text-ink">{roomName}</span>
          <Badge tone={moderator ? 'brand' : 'neutral'}>
            {moderator ? 'Moderator' : 'Participant'}
          </Badge>
          <Badge tone="neutral">{1 + remoteEntries.length} in room</Badge>
        </div>
        <span className="text-[11px] font-medium text-ink-muted">Gurukul Live Classroom</span>
      </div>

      {mediaNotice && (
        <div className="rounded-lg border border-outline-variant/60 bg-surface-low px-3 py-2 text-xs text-ink-muted">
          {mediaNotice}
        </div>
      )}

      {joined ? (
        <>
          <div
            className={`grid gap-3 ${
              remoteEntries.length === 0
                ? 'grid-cols-1 max-w-3xl mx-auto'
                : remoteEntries.length === 1
                  ? 'grid-cols-1 md:grid-cols-2'
                  : 'grid-cols-1 sm:grid-cols-2 lg:grid-cols-3'
            }`}
          >
            <VideoTile
              stream={localStream}
              label={displayName || 'You'}
              isModerator={moderator}
              isLocal
              muted={micMuted}
              camOff={camOff}
            />
            {remoteEntries.map((r) => (
              <VideoTile
                key={r.peerId}
                stream={r.stream}
                label={r.displayName}
                isModerator={r.moderator}
              />
            ))}
          </div>

          <div className="flex flex-wrap items-center justify-center gap-2 rounded-xl border border-outline-variant/60 bg-surface-low p-2.5">
            <Button type="button" variant={micMuted ? 'danger' : 'secondary'} onClick={toggleMic}>
              {micMuted ? 'Unmute Mic' : 'Mute Mic'}
            </Button>
            <Button type="button" variant={camOff ? 'danger' : 'secondary'} onClick={toggleCam}>
              {camOff ? 'Turn Camera On' : 'Turn Camera Off'}
            </Button>
            <Button
              type="button"
              variant={screenSharing ? 'primary' : 'secondary'}
              onClick={() => void toggleScreenShare()}
            >
              {screenSharing ? 'Stop Sharing' : 'Share Screen'}
            </Button>
            {moderator && (
              <Button
                type="button"
                variant={recording ? 'danger' : 'outline'}
                onClick={recording ? stopRecording : startRecording}
              >
                {recording ? `Stop Rec (${formatDuration(recordingSeconds)})` : 'Record Session'}
              </Button>
            )}
            <Button type="button" variant="danger" onClick={() => setJoined(false)}>
              Leave Call
            </Button>
          </div>

          {moderator && recordedFile && (
            <div className="grid gap-2 sm:grid-cols-5 items-end rounded-xl border border-brand/40 bg-surface-low p-3">
              <Select
                label="Attach to Course"
                value={attachCourseId}
                onChange={(e) => setAttachCourseId(e.target.value)}
              >
                {courses.map((c) => (
                  <option key={c.courseId} value={c.courseId}>
                    {c.name}
                  </option>
                ))}
              </Select>
              <Select
                label="Module"
                value={attachModuleId}
                onChange={(e) => setAttachModuleId(e.target.value)}
              >
                {courseModules.length === 0 ? (
                  <option value="">No modules found</option>
                ) : (
                  courseModules.map((m) => (
                    <option key={m.moduleId} value={m.moduleId}>
                      {m.title}
                    </option>
                  ))
                )}
              </Select>
              <Input
                label="Lesson Title"
                value={attachTitle}
                onChange={(e) => setAttachTitle(e.target.value)}
              />
              <Button
                type="button"
                disabled={attachingRecording || !attachCourseId || !attachModuleId}
                onClick={() => void handleAttachRecording()}
              >
                {attachingRecording ? 'Attaching...' : 'Attach to Course'}
              </Button>
              <Button
                type="button"
                variant="outline"
                onClick={() => {
                  const url = URL.createObjectURL(recordedFile)
                  const a = document.createElement('a')
                  a.href = url
                  a.download = recordedFile.name
                  a.click()
                  URL.revokeObjectURL(url)
                }}
              >
                Download .webm
              </Button>
            </div>
          )}
        </>
      ) : (
        <div className="flex flex-col items-center justify-center gap-3 rounded-2xl border border-outline-variant/60 bg-surface-low py-14 text-center">
          <p className="text-sm font-medium text-ink">You left the live classroom session.</p>
          <Button type="button" onClick={() => setJoined(true)}>
            Rejoin Classroom
          </Button>
        </div>
      )}
    </div>
  )
}
