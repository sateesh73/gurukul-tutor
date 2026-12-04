import { useEffect, useState } from 'react'
import { EditorContent, useEditor } from '@tiptap/react'
import StarterKit from '@tiptap/starter-kit'

interface NotesEditorProps {
  content: string
  onChange: (html: string) => void
  readOnly?: boolean
}

export function NotesEditor({ content, onChange, readOnly = false }: NotesEditorProps) {
  const [sourceMode, setSourceMode] = useState(false)
  const [slashOpen, setSlashOpen] = useState(false)

  const editor = useEditor({
    extensions: [StarterKit],
    content,
    editable: !readOnly,
    editorProps: {
      attributes: {
        class:
          'prose prose-sm dark:prose-invert max-w-none focus:outline-none min-h-[320px] px-4 py-3 text-ink',
      },
    },
    onUpdate: ({ editor: instance }) => {
      onChange(instance.getHTML())
    },
  })

  useEffect(() => {
    if (!editor) return
    editor.setEditable(!readOnly)
  }, [editor, readOnly])

  useEffect(() => {
    if (!editor) return
    if (editor.getHTML() !== content) {
      editor.commands.setContent(content || '<p></p>', { emitUpdate: false })
    }
  }, [content, editor])

  const toolbarBtn = (active: boolean) =>
    `rounded-md px-2 py-1 text-xs font-semibold transition-colors cursor-pointer ${
      active
        ? 'bg-tertiary-container text-on-tertiary-container'
        : 'text-ink-muted hover:text-ink hover:bg-surface-container'
    }`

  return (
    <div className="rounded-xl border border-outline-variant bg-surface-lowest overflow-hidden">
      <div className="flex flex-wrap items-center justify-between gap-2 border-b border-outline-variant/60 bg-surface-low px-3 py-2">
        <div className="flex flex-wrap items-center gap-1">
          {!readOnly && editor && !sourceMode && (
            <>
              <button
                type="button"
                onClick={() => editor.chain().focus().toggleHeading({ level: 1 }).run()}
                className={toolbarBtn(editor.isActive('heading', { level: 1 }))}
              >
                H1
              </button>
              <button
                type="button"
                onClick={() => editor.chain().focus().toggleHeading({ level: 2 }).run()}
                className={toolbarBtn(editor.isActive('heading', { level: 2 }))}
              >
                H2
              </button>
              <button
                type="button"
                onClick={() => editor.chain().focus().toggleBold().run()}
                className={toolbarBtn(editor.isActive('bold'))}
              >
                Bold
              </button>
              <button
                type="button"
                onClick={() => editor.chain().focus().toggleItalic().run()}
                className={toolbarBtn(editor.isActive('italic'))}
              >
                Italic
              </button>
              <button
                type="button"
                onClick={() => editor.chain().focus().toggleBulletList().run()}
                className={toolbarBtn(editor.isActive('bulletList'))}
              >
                Bullets
              </button>
              <button
                type="button"
                onClick={() => editor.chain().focus().toggleOrderedList().run()}
                className={toolbarBtn(editor.isActive('orderedList'))}
              >
                Numbered
              </button>
              <button
                type="button"
                onClick={() => editor.chain().focus().toggleBlockquote().run()}
                className={toolbarBtn(editor.isActive('blockquote'))}
              >
                Quote
              </button>
              <button
                type="button"
                onClick={() => editor.chain().focus().toggleCodeBlock().run()}
                className={toolbarBtn(editor.isActive('codeBlock'))}
              >
                Code
              </button>
              <button
                type="button"
                onClick={() => setSlashOpen((v) => !v)}
                className={toolbarBtn(slashOpen)}
              >
                / Blocks
              </button>
            </>
          )}
        </div>
        <div className="flex items-center gap-1.5">
          <button
            type="button"
            onClick={() => {
              const blob = new Blob([content], { type: 'text/markdown;charset=utf-8' })
              const url = URL.createObjectURL(blob)
              const a = document.createElement('a')
              a.href = url
              a.download = 'study-note.md'
              a.click()
              URL.revokeObjectURL(url)
            }}
            className="rounded-md border border-outline-variant/70 bg-surface-lowest px-2 py-1 font-mono text-[11px] font-semibold text-ink-muted hover:text-ink cursor-pointer"
          >
            Export
          </button>
          <button
            type="button"
            onClick={() => setSourceMode((prev) => !prev)}
            className="rounded-md border border-outline-variant/70 bg-surface-lowest px-2.5 py-1 font-mono text-[11px] font-semibold text-ink-muted hover:text-ink cursor-pointer"
          >
            {sourceMode ? 'Live Editor' : 'Source'}
          </button>
        </div>
      </div>

      {slashOpen && !readOnly && editor && !sourceMode && (
        <div className="flex flex-wrap gap-1.5 border-b border-outline-variant/50 bg-surface-low px-3 py-2 text-xs">
          <button
            type="button"
            onClick={() => {
              editor.chain().focus().setHorizontalRule().run()
              setSlashOpen(false)
            }}
            className="rounded-md border border-outline-variant/60 bg-surface-lowest px-2 py-1 text-[11px] text-ink hover:bg-surface-container cursor-pointer"
          >
            — Divider
          </button>
          <button
            type="button"
            onClick={() => {
              editor.chain().focus().insertContent('<p>☐ Action item</p>').run()
              setSlashOpen(false)
            }}
            className="rounded-md border border-outline-variant/60 bg-surface-lowest px-2 py-1 text-[11px] text-ink hover:bg-surface-container cursor-pointer"
          >
            ☑ Checklist
          </button>
          <button
            type="button"
            onClick={() => {
              editor.chain().focus().insertContent('<blockquote><p><strong>Key Takeaway:</strong> </p></blockquote>').run()
              setSlashOpen(false)
            }}
            className="rounded-md border border-outline-variant/60 bg-surface-lowest px-2 py-1 text-[11px] text-ink hover:bg-surface-container cursor-pointer"
          >
            💡 Callout
          </button>
          <button
            type="button"
            onClick={() => {
              editor.chain().focus().toggleCodeBlock().run()
              setSlashOpen(false)
            }}
            className="rounded-md border border-outline-variant/60 bg-surface-lowest px-2 py-1 text-[11px] text-ink hover:bg-surface-container cursor-pointer"
          >
            {'</>'} Code Snippet
          </button>
        </div>
      )}

      {sourceMode ? (
        <textarea
          aria-label="Note source"
          value={content}
          readOnly={readOnly}
          onChange={(e) => onChange(e.target.value)}
          className="w-full min-h-[320px] bg-surface-lowest p-4 font-mono text-xs text-ink focus:outline-none"
        />
      ) : (
        <EditorContent editor={editor} />
      )}
    </div>
  )
}
