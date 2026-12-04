export interface WhiteboardSessionDto {
  wboUrl: string
  roomName: string
  token: string
  role: string
}

export interface VideoSessionDto {
  jitsiUrl: string
  roomName: string
  jwt: string
  displayName: string
  moderator: boolean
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
