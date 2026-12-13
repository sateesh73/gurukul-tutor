export interface WhiteboardSessionDto {
  wboUrl: string
  roomName: string
  token: string
  role: string
}

export interface WhiteboardStateDto {
  boardName: string
  elementsJson: string
  updatedBy?: string | null
  updatedAt?: string | null
}

export interface VideoSessionDto {
  jitsiUrl: string
  roomName: string
  jwt: string
  displayName: string
  moderator: boolean
}

export interface VideoPeerInfo {
  peerId: string
  displayName: string
  moderator: boolean
  lastSeenEpoch: number
}

export interface VideoSignalMessage {
  fromPeerId: string
  fromName: string
  type: 'offer' | 'answer' | 'ice' | 'room-ended' | 'kicked'
  payload: string
}

export interface VideoPollResult {
  signals: VideoSignalMessage[]
  peers: VideoPeerInfo[]
}

export interface CodeLanguageDto {
  languageId: number
  key: string
  name: string
  template: string
}

export interface CodeRunRequest {
  language: string
  languageId?: number
  sourceCode: string
  stdin?: string
  expectedOutput?: string
}

export interface CodeRunResultDto {
  status: string
  stdout: string
  stderr: string
  compileOutput: string
  timeSeconds?: string | null
  memoryKb?: number | null
  passed?: boolean | null
}
