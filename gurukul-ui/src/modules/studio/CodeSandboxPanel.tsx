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

  const handleResetTemplate = () => {
    const found = languages.find((l) => l.key === selectedKey)
    if (found) setSourceCode(found.template)
    setResult(null)
    setError(null)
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

  const lineCount = Math.max(12, sourceCode.split('\n').length)

  return (
    <Card className="space-y-4 p-5">
      <div className="flex flex-wrap items-center justify-between gap-3 border-b border-outline-variant/50 pb-4">
        <div>
          <div className="flex items-center gap-2">
            <h2 className="font-display text-lg font-bold text-ink">Gurukul Code Sandbox</h2>
            <Badge tone="brand">Multi-Language IDE</Badge>
          </div>
          <p className="mt-0.5 text-xs text-ink-muted">
            Write, run, and auto-grade Java, Python, C++, or JavaScript during live doubt sessions.
          </p>
        </div>

        <div className="flex flex-wrap items-end gap-2">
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
          <Button type="button" variant="secondary" onClick={handleResetTemplate}>
            Reset
          </Button>
        </div>
      </div>

      {error && (
        <div className="rounded-lg bg-danger-container px-3 py-2 text-xs text-on-danger-container">
          {error}
        </div>
      )}

      <form onSubmit={handleRun} className="grid gap-4 lg:grid-cols-12">
        {/* Left: Code Editor */}
        <div className="lg:col-span-7 flex flex-col overflow-hidden rounded-xl border border-outline-variant/70 bg-[#0b1215]">
          <div className="flex items-center justify-between border-b border-white/10 bg-[#101a1e] px-3.5 py-2 text-[11px] text-slate-300">
            <span className="font-mono">
              main.{selectedKey === 'python' ? 'py' : selectedKey === 'javascript' ? 'js' : selectedKey === 'cpp' ? 'cpp' : 'java'}
            </span>
            <span className="text-slate-400">{lineCount} lines</span>
          </div>
          <div className="flex flex-1">
            <div
              aria-hidden="true"
              className="select-none border-r border-white/5 bg-[#0e171b] px-2.5 py-3 text-right font-mono text-[11px] leading-5 text-slate-500"
            >
              {Array.from({ length: lineCount }, (_, idx) => (
                <div key={idx}>{idx + 1}</div>
              ))}
            </div>
            <textarea
              aria-label="Source Code"
              rows={14}
              spellCheck={false}
              value={sourceCode}
              onChange={(e) => setSourceCode(e.target.value)}
              className="w-full flex-1 resize-none bg-transparent p-3 font-mono text-xs leading-5 text-slate-100 focus:outline-none"
            />
          </div>
        </div>

        {/* Right: IO + Output Console */}
        <div className="lg:col-span-5 flex flex-col gap-3">
          <Input
            label="Standard Input (stdin)"
            placeholder="Optional input passed to program..."
            value={stdin}
            onChange={(e) => setStdin(e.target.value)}
          />
          <Input
            label="Expected Output (Auto-Grade)"
            placeholder="Optional expected stdout..."
            value={expectedOutput}
            onChange={(e) => setExpectedOutput(e.target.value)}
          />

          <div className="flex items-center justify-between gap-2 pt-1">
            <Button
              type="button"
              variant="secondary"
              onClick={() => setResult(null)}
              disabled={!result}
            >
              Clear Console
            </Button>
            <Button type="submit" disabled={running}>
              {running ? 'Executing...' : 'Run Code'}
            </Button>
          </div>

          <div className="flex-1 rounded-xl border border-outline-variant/70 bg-[#0b1215] p-3.5 text-xs text-slate-200 min-h-[180px] flex flex-col gap-2">
            <div className="flex flex-wrap items-center justify-between gap-2 border-b border-white/10 pb-2">
              <span className="font-mono text-[11px] uppercase tracking-wider text-slate-400">
                Execution Console
              </span>
              {result && (
                <div className="flex flex-wrap items-center gap-1.5">
                  <Badge tone={result.passed === true ? 'success' : result.passed === false ? 'error' : 'brand'}>
                    {result.status}
                  </Badge>
                  {result.passed !== null && result.passed !== undefined && (
                    <Badge tone={result.passed ? 'success' : 'error'}>
                      {result.passed ? 'TEST PASSED' : 'OUTPUT MISMATCH'}
                    </Badge>
                  )}
                  {result.timeSeconds && (
                    <span className="font-mono text-[11px] text-slate-400">{result.timeSeconds}s</span>
                  )}
                  {result.memoryKb !== null && result.memoryKb !== undefined && (
                    <span className="font-mono text-[11px] text-slate-400">{result.memoryKb} KB</span>
                  )}
                </div>
              )}
            </div>

            {!result ? (
              <p className="my-auto text-center text-[11px] text-slate-500">
                Click &ldquo;Run Code&rdquo; to compile and execute in the sandbox.
              </p>
            ) : (
              <div className="space-y-2">
                {result.stdout && (
                  <div>
                    <div className="mb-1 text-[10px] font-semibold uppercase text-emerald-400">stdout</div>
                    <pre className="rounded-lg bg-black/40 p-2.5 font-mono text-xs text-slate-100 overflow-x-auto">
                      {result.stdout}
                    </pre>
                  </div>
                )}
                {(result.stderr || result.compileOutput) && (
                  <div>
                    <div className="mb-1 text-[10px] font-semibold uppercase text-red-400">
                      {result.compileOutput ? 'compile error' : 'stderr'}
                    </div>
                    <pre className="rounded-lg bg-red-950/50 p-2.5 font-mono text-xs text-red-200 overflow-x-auto">
                      {result.compileOutput || result.stderr}
                    </pre>
                  </div>
                )}
              </div>
            )}
          </div>
        </div>
      </form>
    </Card>
  )
}
