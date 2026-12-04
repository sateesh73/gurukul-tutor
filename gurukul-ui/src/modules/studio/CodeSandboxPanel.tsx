import { useCallback, useEffect, useState, type FormEvent } from 'react'
import { ApiError } from '../../shared/api/apiClient'
import { Badge } from '../../shared/components/Badge'
import { Button } from '../../shared/components/Button'
import { Card } from '../../shared/components/Card'
import { Input, Select } from '../../shared/components/Input'
import { studioApi } from './studioApi'
import type { CodeLanguageDto, CodeRunResultDto } from './types'

export function CodeSandboxPanel() {
  const [languages, setLanguages] = useState<CodeLanguageDto[]>([])
  const [selectedKey, setSelectedKey] = useState('java')
  const [sourceCode, setSourceCode] = useState('')
  const [stdin, setStdin] = useState('')
  const [expectedOutput, setExpectedOutput] = useState('')
  const [result, setResult] = useState<CodeRunResultDto | null>(null)
  const [running, setRunning] = useState(false)
  const [error, setError] = useState<string | null>(null)

  const loadLanguages = useCallback(async () => {
    try {
      const list = await studioApi.getLanguages()
      setLanguages(list)
      if (list.length > 0) {
        setSelectedKey(list[0].key)
        setSourceCode(list[0].template)
      }
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Failed to load sandbox languages')
    }
  }, [])

  useEffect(() => {
    void loadLanguages()
  }, [loadLanguages])

  const handleLanguageChange = (key: string) => {
    setSelectedKey(key)
    const found = languages.find((l) => l.key === key)
    if (found) setSourceCode(found.template)
    setResult(null)
  }

  const handleRun = async (e: FormEvent) => {
    e.preventDefault()
    if (!sourceCode.trim()) return
    setRunning(true)
    setError(null)
    try {
      const res = await studioApi.runCode({
        language: selectedKey,
        sourceCode,
        stdin,
        expectedOutput: expectedOutput.trim() || undefined,
      })
      setResult(res)
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Code execution failed')
    } finally {
      setRunning(false)
    }
  }

  return (
    <Card className="space-y-4">
      <div className="flex flex-wrap items-center justify-between gap-2">
        <div>
          <h2 className="font-display text-lg font-bold text-ink">Code Execution Sandbox</h2>
          <p className="text-xs text-ink-muted">
            Write, run, and auto-grade Java, Python, C++, or JavaScript during doubt sessions (powered by Judge0).
          </p>
        </div>
        <div className="w-52">
          <Select
            label="Language"
            value={selectedKey}
            onChange={(e) => handleLanguageChange(e.target.value)}
          >
            {languages.map((l) => (
              <option key={l.key} value={l.key}>
                {l.name}
              </option>
            ))}
          </Select>
        </div>
      </div>

      {error && (
        <div className="rounded-lg bg-danger-container px-3 py-2 text-xs text-on-danger-container">
          {error}
        </div>
      )}

      <form onSubmit={handleRun} className="space-y-3">
        <textarea
          aria-label="Source Code"
          rows={10}
          value={sourceCode}
          onChange={(e) => setSourceCode(e.target.value)}
          className="w-full rounded-xl border border-outline-variant bg-surface-low p-3 font-mono text-xs text-ink focus:border-brand focus:outline-none"
        />

        <div className="grid gap-3 sm:grid-cols-2">
          <Input
            label="Standard Input (stdin)"
            placeholder="Optional input..."
            value={stdin}
            onChange={(e) => setStdin(e.target.value)}
          />
          <Input
            label="Expected Output (Auto-Grade)"
            placeholder="Optional expected stdout..."
            value={expectedOutput}
            onChange={(e) => setExpectedOutput(e.target.value)}
          />
        </div>

        <div className="flex justify-end">
          <Button type="submit" disabled={running}>
            {running ? 'Running...' : 'Run Code'}
          </Button>
        </div>
      </form>

      {result && (
        <div className="rounded-xl border border-outline-variant/60 bg-surface-low p-3.5 space-y-2 text-xs">
          <div className="flex flex-wrap items-center gap-2">
            <Badge tone={result.passed === true ? 'success' : result.passed === false ? 'error' : 'brand'}>
              {result.status}
            </Badge>
            {result.passed !== null && result.passed !== undefined && (
              <Badge tone={result.passed ? 'success' : 'error'}>
                {result.passed ? 'TEST PASSED' : 'OUTPUT MISMATCH'}
              </Badge>
            )}
            {result.timeSeconds && (
              <span className="font-mono text-[11px] text-ink-muted">{result.timeSeconds}s</span>
            )}
          </div>
          {result.stdout && (
            <pre className="rounded-lg bg-surface-lowest p-2.5 font-mono text-xs text-ink overflow-x-auto">
              {result.stdout}
            </pre>
          )}
          {(result.stderr || result.compileOutput) && (
            <pre className="rounded-lg bg-danger-container/50 p-2.5 font-mono text-xs text-on-danger-container overflow-x-auto">
              {result.compileOutput || result.stderr}
            </pre>
          )}
        </div>
      )}
    </Card>
  )
}
