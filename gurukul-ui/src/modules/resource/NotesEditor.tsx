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
            </>
          )}
        </div>
        <button
          type="button"
          onClick={() => setSourceMode((prev) => !prev)}
          className="rounded-md border border-outline-variant/70 bg-surface-lowest px-2.5 py-1 font-mono text-[11px] font-semibold text-ink-muted hover:text-ink cursor-pointer"
        >
          {sourceMode ? 'Live Editor' : 'Source'}
        </button>
      </div>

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
