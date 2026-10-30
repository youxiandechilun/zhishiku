import MarkdownIt from 'markdown-it'

export const kindLabels = { index: '索引', track: '赛道索引', creator: '博主索引', skill: 'Skill', analysis: '视频分析', note: '笔记' }
export const kindColors = { index: '#96929f', track: '#d49d4f', creator: '#6295cc', skill: '#9270d8', analysis: '#57a99b' }
export const edgeLabels = { belongs_to: '归属', source_skill: '来源 Skill', source_video: '来源视频', reference: '正文引用' }

export function normalizePath(path) {
  const parts = []
  for (const part of path.replaceAll('\\', '/').split('/')) {
    if (!part || part === '.') continue
    if (part === '..') parts.pop()
    else parts.push(part)
  }
  return parts.join('/')
}

export function resolveDocument(reference, currentPath, documents) {
  let path = reference.split('#')[0].trim()
  try { path = decodeURIComponent(path) } catch { return null }
  if (!path || /^[a-z][a-z0-9+.-]*:/i.test(path)) return null
  const parent = currentPath.split('/').slice(0, -1).join('/')
  const relative = normalizePath(`${parent}/${path}`)
  const exact = documents.find(d => d.path === relative || d.path === `${relative}.md`) || documents.find(d => d.key === path || d.path === path || d.path === `${path}.md`)
  if (exact) return exact
  const matches = documents.filter(d => d.title === path || d.aliases?.includes(path) || d.path.split('/').at(-1) === path)
  return matches.length === 1 ? matches[0] : null
}

export function renderKnowledgeMarkdown(content, documents = [], currentPath = '') {
  const md = new MarkdownIt({ html: false, linkify: true, breaks: true })
  // Accept generated Chinese labels such as **说明：**正文 without altering code blocks.
  md.inline.ruler.before('emphasis', 'vault_chinese_strong', (state, silent) => {
    if (state.src.slice(state.pos, state.pos + 2) !== '**') return false
    const end = state.src.indexOf('**', state.pos + 2)
    if (end < 0) return false
    const inner = state.src.slice(state.pos + 2, end)
    if (!inner || /[*\n]/.test(inner) || !/\p{P}$/u.test(inner) || !/^[\p{L}\p{N}]/u.test(state.src.slice(end + 2))) return false
    if (!silent) {
      state.push('strong_open', 'strong', 1)
      const text = state.push('text', '', 0)
      text.content = inner
      state.push('strong_close', 'strong', -1)
    }
    state.pos = end + 2
    return true
  })
  md.inline.ruler.after('emphasis', 'vault_wikilink', (state, silent) => {
    if (state.src.slice(state.pos, state.pos + 2) !== '[[') return false
    const end = state.src.indexOf(']]', state.pos + 2)
    if (end < 0 || state.src.slice(state.pos, end).includes('\n')) return false
    const [reference, alias] = state.src.slice(state.pos + 2, end).split('|')
    const target = resolveDocument(reference, currentPath, documents)
    if (!silent) {
      if (target) {
        const open = state.push('link_open', 'a', 1)
        open.attrSet('href', reference)
      }
      const text = state.push('text', '', 0)
      text.content = alias || reference
      if (target) state.push('link_close', 'a', -1)
    }
    state.pos = end + 2
    return true
  })
  const defaultLink = md.renderer.rules.link_open || ((tokens, i, options, env, self) => self.renderToken(tokens, i, options))
  md.renderer.rules.link_open = (tokens, i, options, env, self) => {
    const token = tokens[i]
    const href = token.attrGet('href') || ''
    const target = resolveDocument(href, currentPath, documents)
    if (target) {
      token.attrSet('data-document-key', target.key)
      token.attrSet('href', `#/knowledge/${target.key}`)
    } else if (/^https?:/i.test(href)) {
      token.attrSet('target', '_blank')
      token.attrSet('rel', 'noopener noreferrer')
    }
    return defaultLink(tokens, i, options, env, self)
  }
  const tokens = md.parse(content || '', {})
  const outline = []
  const ids = new Map()
  for (let i = 0; i < tokens.length; i++) {
    if (tokens[i].type !== 'heading_open') continue
    const title = tokens[i + 1]?.children?.filter(t => ['text', 'code_inline'].includes(t.type)).map(t => t.content).join('') || tokens[i + 1]?.content || ''
    const base = title.toLowerCase().replace(/[^\p{L}\p{N}_-]+/gu, '-').replace(/^-|-$/g, '') || 'section'
    const count = ids.get(base) || 0
    ids.set(base, count + 1)
    const id = count ? `${base}-${count}` : base
    tokens[i].attrSet('id', id)
    outline.push({ id, title, level: Number(tokens[i].tag.slice(1)) })
  }
  return { html: md.renderer.render(tokens, md.options, {}), outline }
}

export function buildFileTree(documents, query = '', folderEntries = []) {
  const root = { children: [] }
  const folders = new Map([['', root]])
  const metadata = new Map(folderEntries.map(f => [f.path, f]))
  const normalized = query.trim().toLowerCase()
  function ensureFolder(path) {
    if (folders.has(path)) return folders.get(path)
    const parts = path.split('/'), label = parts.pop()
    const parent = ensureFolder(parts.join('/')), saved = metadata.get(path)
    const folder = { key: saved?.key || `folder:${path}`, path, label: saved?.name || label.replace(/--[tc]\d+$/, ''), folder: true, children: [] }
    folders.set(path, folder); parent.children.push(folder); return folder
  }
  if (!normalized) folderEntries.forEach(f => ensureFolder(f.path))
  for (const document of documents) {
    if (normalized && !`${document.title} ${document.path} ${document.description} ${(document.tags || []).join(' ')}`.toLowerCase().includes(normalized)) continue
    const parts = document.path.split('/')
    const parent = ensureFolder(parts.slice(0, -1).join('/'))
    parent.children.push({ key: document.key, path: document.path, label: parts.at(-1) === 'index.md' ? 'index.md' : `${document.title}.md`, document, folder: false })
  }
  function sort(node) {
    const labels = new Map()
    node.children.filter(n => !n.folder).forEach(n => { if (!labels.has(n.label)) labels.set(n.label, []); labels.get(n.label).push(n) })
    // Generated filenames may contain stable IDs. Reveal the actual filename only
    // when shortening it would make two sibling documents indistinguishable.
    for (const siblings of labels.values()) if (siblings.length > 1) siblings.forEach(n => { n.label = n.path.split('/').at(-1) })
    node.children.sort((a, b) => {
      if (a.document?.key === 'index') return -1
      if (b.document?.key === 'index') return 1
      if (a.folder !== b.folder) return a.folder ? -1 : 1
      if (a.label === 'index.md') return -1
      if (b.label === 'index.md') return 1
      return a.label.localeCompare(b.label, 'zh-CN')
    })
    node.children.filter(n => n.folder).forEach(sort)
  }
  sort(root)
  return root.children
}
