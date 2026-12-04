import { memo, useMemo, useState, type FormEvent } from 'react'

export interface ExplorerFileItem {
  id: string
  fileName: string
  folderPath: string
  fullPath: string
  badge?: string | null
}

interface TreeFolderNode {
  name: string
  fullPath: string
  children: TreeFolderNode[]
  files: ExplorerFileItem[]
}

interface FileExplorerProps {
  title?: string
  files: ExplorerFileItem[]
  folders: string[]
  selectedFileId?: string | null
  selectedFolderPath?: string
  collapsed: boolean
  onToggleCollapse: () => void
  onSelectFile: (file: ExplorerFileItem) => void
  onSelectFolder?: (folderPath: string) => void
  onNewFile: (folderPath: string) => void
  onCreateFolder?: (folderPath: string) => Promise<void> | void
  onRenameFolder?: (oldPath: string, newPath: string) => Promise<void> | void
  onDeleteFolder?: (folderPath: string) => Promise<void> | void
}

function buildTree(folders: string[], files: ExplorerFileItem[]): {
  rootFolders: TreeFolderNode[]
  rootFiles: ExplorerFileItem[]
} {
  const folderMap = new Map<string, TreeFolderNode>()
  const ensureNode = (path: string): TreeFolderNode => {
    const existing = folderMap.get(path)
    if (existing) return existing
    const parts = path.split('/').filter(Boolean)
    const name = parts[parts.length - 1] || path
    const node: TreeFolderNode = { name, fullPath: path, children: [], files: [] }
    folderMap.set(path, node)
    if (parts.length > 1) {
      const parentPath = parts.slice(0, -1).join('/')
      const parent = ensureNode(parentPath)
      if (!parent.children.some((c) => c.fullPath === path)) {
        parent.children.push(node)
      }
    }
    return node
  }

  for (const f of folders) {
    if (f) ensureNode(f)
  }

  const rootFiles: ExplorerFileItem[] = []
  for (const file of files) {
    if (file.folderPath) {
      const node = ensureNode(file.folderPath)
      node.files.push(file)
    } else {
      rootFiles.push(file)
    }
  }

  const sortNode = (node: TreeFolderNode) => {
    node.children.sort((a, b) => a.name.localeCompare(b.name))
    node.files.sort((a, b) => a.fileName.localeCompare(b.fileName))
    node.children.forEach(sortNode)
  }

  const rootFolders = Array.from(folderMap.values())
    .filter((n) => !n.fullPath.includes('/'))
    .sort((a, b) => a.name.localeCompare(b.name))
  rootFolders.forEach(sortNode)
  rootFiles.sort((a, b) => a.fileName.localeCompare(b.fileName))

  return { rootFolders, rootFiles }
}

export const FileExplorer = memo(function FileExplorer({
  title = 'EXPLORER',
  files,
  folders,
  selectedFileId,
  selectedFolderPath = '',
  collapsed,
  onToggleCollapse,
  onSelectFile,
  onSelectFolder,
  onNewFile,
  onCreateFolder,
  onRenameFolder,
  onDeleteFolder,
}: FileExplorerProps) {
  const [search, setSearch] = useState('')
  const [expanded, setExpanded] = useState<Record<string, boolean>>({})
  const [showNewFolder, setShowNewFolder] = useState(false)
  const [newFolderInput, setNewFolderInput] = useState('')
  const [renamingPath, setRenamingPath] = useState<string | null>(null)
  const [renameValue, setRenameValue] = useState('')

  const filteredFiles = useMemo(() => {
    const q = search.trim().toLowerCase()
    if (!q) return files
    return files.filter(
      (f) =>
        f.fileName.toLowerCase().includes(q) ||
        f.fullPath.toLowerCase().includes(q) ||
        (f.badge || '').toLowerCase().includes(q),
    )
  }, [files, search])

  const { rootFolders, rootFiles } = useMemo(
    () => buildTree(search.trim() ? [] : folders, filteredFiles),
    [folders, filteredFiles, search],
  )

  const isExpanded = (path: string) => expanded[path] !== false

  const toggleFolder = (path: string) => {
    setExpanded((prev) => ({ ...prev, [path]: prev[path] === false }))
    onSelectFolder?.(path)
  }

  const handleCreateFolderSubmit = async (e: FormEvent) => {
    e.preventDefault()
    const val = newFolderInput.trim()
    if (!val || !onCreateFolder) return
    await onCreateFolder(val)
    setNewFolderInput('')
    setShowNewFolder(false)
    setExpanded((prev) => ({ ...prev, [val]: true }))
  }

  const handleRenameSubmit = async (oldPath: string) => {
    const next = renameValue.trim()
    setRenamingPath(null)
    if (!next || next === oldPath || !onRenameFolder) return
    await onRenameFolder(oldPath, next)
  }

  if (collapsed) {
    return (
      <div className="flex flex-col items-center py-3 px-1.5 rounded-xl border border-outline-variant/60 bg-surface-lowest gap-3 shrink-0">
        <button
          type="button"
          title="Expand Explorer"
          onClick={onToggleCollapse}
          className="rounded-md p-1.5 text-xs font-bold text-ink-muted hover:text-ink hover:bg-surface-container cursor-pointer"
        >
          »
        </button>
        <span className="[writing-mode:vertical-rl] rotate-180 font-mono text-[10px] tracking-widest uppercase text-ink-muted select-none">
          {title} ({files.length})
        </span>
      </div>
    )
  }

  const renderFolder = (node: TreeFolderNode, depth = 0) => {
    const open = isExpanded(node.fullPath)
    const activeFolder = selectedFolderPath === node.fullPath
    const isRenaming = renamingPath === node.fullPath

    return (
      <div key={node.fullPath}>
        <div
          style={{ paddingLeft: `${depth * 12 + 6}px` }}
          onClick={() => toggleFolder(node.fullPath)}
          className={`group flex items-center justify-between gap-1 rounded-md pr-1.5 py-1 text-xs cursor-pointer transition-colors ${
            activeFolder
              ? 'bg-surface-container text-ink font-semibold'
              : 'text-ink-muted hover:text-ink hover:bg-surface-low'
          }`}
        >
          <div className="flex items-center gap-1.5 min-w-0">
            <span className="text-[10px] w-3 text-center shrink-0">{open ? '▾' : '▸'}</span>
            <span className="text-[11px] shrink-0">📁</span>
            {isRenaming ? (
              <input
                type="text"
                value={renameValue}
                onChange={(e) => setRenameValue(e.target.value)}
                onClick={(e) => e.stopPropagation()}
                onKeyDown={(e) => {
                  if (e.key === 'Enter') {
                    e.preventDefault()
                    void handleRenameSubmit(node.fullPath)
                  } else if (e.key === 'Escape') {
                    setRenamingPath(null)
                  }
                }}
                onBlur={() => void handleRenameSubmit(node.fullPath)}
                autoFocus
                className="w-28 rounded border border-brand bg-surface-lowest px-1 py-0.5 text-xs text-ink outline-none"
              />
            ) : (
              <span className="truncate">{node.name}</span>
            )}
          </div>

          <div className="flex items-center gap-0.5 shrink-0 opacity-0 group-hover:opacity-100">
            <button
              type="button"
              title="New note in folder"
              onClick={(e) => {
                e.stopPropagation()
                setExpanded((prev) => ({ ...prev, [node.fullPath]: true }))
                onNewFile(node.fullPath)
              }}
              className="rounded px-1 text-[11px] text-ink-muted hover:text-ink hover:bg-surface-container"
            >
              +
            </button>
            {onRenameFolder && (
              <button
                type="button"
                title="Rename folder"
                onClick={(e) => {
                  e.stopPropagation()
                  setRenamingPath(node.fullPath)
                  setRenameValue(node.fullPath)
                }}
                className="rounded px-1 text-[11px] text-ink-muted hover:text-ink hover:bg-surface-container"
              >
                ✎
              </button>
            )}
            {onDeleteFolder && (
              <button
                type="button"
                title="Delete folder"
                onClick={(e) => {
                  e.stopPropagation()
                  void onDeleteFolder(node.fullPath)
                }}
                className="rounded px-1 text-[11px] text-danger hover:bg-danger-container"
              >
                ×
              </button>
            )}
          </div>
        </div>

        {open && (
          <div>
            {node.children.map((child) => renderFolder(child, depth + 1))}
            {node.files.map((file) => renderFile(file, depth + 1))}
          </div>
        )}
      </div>
    )
  }

  const renderFile = (file: ExplorerFileItem, depth = 0) => {
    const active = selectedFileId === file.id
    return (
      <button
        key={file.id}
        type="button"
        style={{ paddingLeft: `${depth * 12 + 18}px` }}
        onClick={() => onSelectFile(file)}
        className={`w-full flex items-center justify-between gap-1.5 rounded-md pr-2 py-1 text-xs text-left cursor-pointer transition-colors ${
          active
            ? 'bg-tertiary-container text-on-tertiary-container font-semibold'
            : 'text-ink hover:bg-surface-low'
        }`}
      >
        <span className="flex items-center gap-1.5 min-w-0">
          <span className="text-[11px] shrink-0">📄</span>
          <span className="truncate">{file.fileName}</span>
        </span>
        {file.badge && (
          <span className="shrink-0 rounded bg-surface-container px-1 py-0.5 font-mono text-[9px] text-ink-muted">
            {file.badge}
          </span>
        )}
      </button>
    )
  }

  return (
    <aside className="flex flex-col rounded-xl border border-outline-variant/60 bg-surface-lowest overflow-hidden">
      {/* Explorer Header */}
      <div className="flex items-center justify-between gap-2 border-b border-outline-variant/50 bg-surface-low px-3 py-2">
        <span className="font-mono text-[11px] font-bold tracking-wider uppercase text-ink-muted">
          {title}
        </span>
        <div className="flex items-center gap-1">
          <button
            type="button"
            title="New Note"
            onClick={() => onNewFile(selectedFolderPath)}
            className="rounded px-1.5 py-0.5 text-xs text-ink-muted hover:text-ink hover:bg-surface-container cursor-pointer"
          >
            +📄
          </button>
          {onCreateFolder && (
            <button
              type="button"
              title="New Folder"
              onClick={() => setShowNewFolder((v) => !v)}
              className="rounded px-1.5 py-0.5 text-xs text-ink-muted hover:text-ink hover:bg-surface-container cursor-pointer"
            >
              +📁
            </button>
          )}
          <button
            type="button"
            title="Collapse All Folders"
            onClick={() => {
              const collapsedMap: Record<string, boolean> = {}
              for (const f of folders) collapsedMap[f] = false
              setExpanded(collapsedMap)
            }}
            className="rounded px-1.5 py-0.5 text-xs text-ink-muted hover:text-ink hover:bg-surface-container cursor-pointer"
          >
            ⊟
          </button>
          <button
            type="button"
            title="Minimise Explorer"
            onClick={onToggleCollapse}
            className="rounded px-1.5 py-0.5 text-xs font-bold text-ink-muted hover:text-ink hover:bg-surface-container cursor-pointer"
          >
            «
          </button>
        </div>
      </div>

      {/* Quick Filter */}
      <div className="p-2 border-b border-outline-variant/40">
        <input
          type="search"
          aria-label="Search Explorer"
          placeholder="Filter files..."
          value={search}
          onChange={(e) => setSearch(e.target.value)}
          className="w-full rounded-md border border-outline-variant bg-surface-low px-2.5 py-1 text-xs text-ink placeholder:text-ink-muted focus:border-brand focus:outline-none"
        />
      </div>

      {/* Inline New Folder */}
      {showNewFolder && (
        <form onSubmit={handleCreateFolderSubmit} className="p-2 border-b border-outline-variant/40 bg-surface-low space-y-1.5">
          <input
            type="text"
            aria-label="New Folder Path"
            placeholder="e.g. online/java"
            value={newFolderInput}
            onChange={(e) => setNewFolderInput(e.target.value)}
            autoFocus
            className="w-full rounded-md border border-outline-variant bg-surface-lowest px-2 py-1 text-xs text-ink focus:border-brand focus:outline-none"
          />
          <div className="flex justify-end gap-1">
            <button
              type="button"
              onClick={() => setShowNewFolder(false)}
              className="rounded px-2 py-0.5 text-[11px] text-ink-muted hover:bg-surface-container cursor-pointer"
            >
              Cancel
            </button>
            <button
              type="submit"
              className="rounded bg-brand-container px-2 py-0.5 text-[11px] font-semibold text-white cursor-pointer"
            >
              Create
            </button>
          </div>
        </form>
      )}

      {/* Tree */}
      <div className="flex-1 overflow-y-auto p-1.5 space-y-0.5 max-h-[560px]">
        {rootFolders.map((node) => renderFolder(node, 0))}
        {rootFiles.map((file) => renderFile(file, 0))}
        {rootFolders.length === 0 && rootFiles.length === 0 && (
          <p className="px-2 py-6 text-center text-xs text-ink-muted">
            No files yet. Click +📄 to create a note.
          </p>
        )}
      </div>
    </aside>
  )
})
