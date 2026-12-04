import { useCallback, useEffect, useMemo, useRef, useState } from 'react'
import { Badge } from '../../shared/components/Badge'
import { Button } from '../../shared/components/Button'
import { studioApi } from './studioApi'
import type { VideoPeerInfo } from './types'

interface Props {
  roomName: string
  displayName: string
  moderator: boolean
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

  useEffect(() => {
    const el = videoRef.current
    if (el && stream) {
      el.srcObject = stream
    }
  }, [stream])

  const showVideo = Boolean(stream) && !camOff

  return (
    <div className="relative flex aspect-video items-center justify-center overflow-hidden rounded-2xl border border-outline-variant/60 bg-surface-lowest shadow-sm">
      {showVideo ? (
        <video
          ref={videoRef}
          autoPlay
          playsInline
          muted={isLocal}
          className={`h-full w-full object-cover ${isLocal ? 'scale-x-[-1]' : ''}`}
        />
      ) : (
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

export function GurukulVideoRoom({ roomName, displayName, moderator }: Props) {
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

  const localStreamRef = useRef<MediaStream | null>(null)
  const pcsRef = useRef<Map<string, RTCPeerConnection>>(new Map())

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
        iceServers: [{ urls: 'stun:stun.l.google.com:19302' }],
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
        const res = await studioApi.joinVideoRoom(roomName, peerId)
        if (!active) return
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

  const toggleCam = () => {
    const next = !camOff
    localStreamRef.current?.getVideoTracks().forEach((t) => {
      t.enabled = !next
    })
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
            <Button type="button" variant="danger" onClick={() => setJoined(false)}>
              Leave Call
            </Button>
          </div>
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
