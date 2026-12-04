import { useRef } from 'react'

interface RocketChatEmbedProps {
  rocketChatUrl: string
  loginToken: string
  roomName?: string | null
}

export function RocketChatEmbed({ rocketChatUrl, loginToken, roomName }: RocketChatEmbedProps) {
  const iframeRef = useRef<HTMLIFrameElement | null>(null)
  const cleanBase = rocketChatUrl.replace(/\/+$/, '')

  const handleIframeLoad = () => {
    if (iframeRef.current?.contentWindow && loginToken) {
      iframeRef.current.contentWindow.postMessage(
        { externalCommand: 'login-with-token', token: loginToken },
        cleanBase,
      )
    }
  }

  const chatUrl = roomName
    ? `${cleanBase}/group/${encodeURIComponent(roomName)}?layout=embedded&resumeToken=${encodeURIComponent(loginToken)}`
    : `${cleanBase}/home?layout=embedded&resumeToken=${encodeURIComponent(loginToken)}`

  return (
    <div className="w-full h-[520px] rounded-xl border border-outline-variant/60 overflow-hidden bg-surface-lowest">
      <iframe
        ref={iframeRef}
        src={chatUrl}
        onLoad={handleIframeLoad}
        title="Rocket.Chat Workspace"
        className="w-full h-full border-0"
        allow="camera; microphone; fullscreen; display-capture"
      />
    </div>
  )
}
