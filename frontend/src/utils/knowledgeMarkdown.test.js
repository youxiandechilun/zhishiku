import { test } from 'node:test'
import assert from 'node:assert/strict'
import { buildFileTree, renderKnowledgeMarkdown, resolveDocument } from './knowledgeMarkdown.js'

const documents = [
  { key: 'index', path: 'index.md', title: '总索引', kind: 'index' },
  { key: 'skill-1', path: '赛道/游戏/方法 A+B--s1.md', title: '开场方法', kind: 'skill', tags: ['钩子'] },
  { key: 'skill-2', path: '融合/方法--s2.md', title: '融合方法', kind: 'skill' }
]

test('short analysis titles retain original caption wiki links without ambiguous matches', () => {
  const note = { key: 'analysis-3', path: '视频分析/原始文件名--v3.md', title: '简短标题', aliases: ['完整原始文案'.repeat(10)] }
  assert.equal(resolveDocument(note.aliases[0], 'index.md', [note]), note)
  assert.match(renderKnowledgeMarkdown(`[[${note.aliases[0]}|来源视频]]`, [note], 'index.md').html, /data-document-key="analysis-3"/)
  assert.equal(resolveDocument('简短标题', 'index.md', [note, { ...note, key: 'analysis-4', path: '另一个.md', aliases: [] }]), null)
})

test('empty persisted folders retain stable identities and moved note wiki paths resolve without an extension', () => {
  const note = { key: 'note-one', path: '整理/笔记.md', title: '笔记', kind: 'note' }
  const tree = buildFileTree([note], '', [{ key: 'folder-stable', path: '整理', name: '整理' }, { key: 'folder-empty', path: '空文件夹', name: '空文件夹' }])
  assert.equal(tree.find(n => n.key === 'folder-empty').children.length, 0)
  assert.equal(tree.find(n => n.key === 'folder-stable').children[0].key, note.key)
  assert.equal(resolveDocument('整理/笔记', '另一个目录/来源.md', [note]).key, note.key)
  assert.equal(resolveDocument('../整理/笔记#段落', '另一个目录/来源.md', [note]).key, note.key)
  assert.match(renderKnowledgeMarkdown('[[整理/笔记|别名]]', [note], '另一个目录/来源.md').html, /data-document-key="note-one"/)
})

test('a manual note and generated Skill with the same title still have distinguishable filenames', () => {
  const tree = buildFileTree([{ key: 'skill-one', path: '资料/方法--s1.md', title: '方法', kind: 'skill' }, { key: 'note-one', path: '资料/方法.md', title: '方法', kind: 'note' }])
  assert.deepEqual(new Set(tree[0].children.map(n => n.label)), new Set(['方法--s1.md', '方法.md']))
})

test('relative links keep Unicode, spaces and literal plus signs while resolving to stable IDs', () => {
  assert.equal(resolveDocument('../赛道/游戏/方法%20A%2BB--s1.md', documents[2].path, documents)?.key, 'skill-1')
  assert.equal(resolveDocument('开场方法', documents[2].path, documents)?.key, 'skill-1')
  assert.equal(resolveDocument('javascript:alert(1)', documents[2].path, documents), null)
})

test('wiki links navigate to notes, stay literal inside code, and do not enable raw HTML', () => {
  const { html } = renderKnowledgeMarkdown('[[开场方法|查看方法]]\n\n`[[开场方法]]`\n\n<script>alert(1)</script>', documents, documents[2].path)
  assert.match(html, /data-document-key="skill-1"/)
  assert.match(html, /查看方法<\/a>/)
  assert.match(html, /<code>\[\[开场方法]]<\/code>/)
  assert.doesNotMatch(html, /<script>/)
})

test('ambiguous wiki titles remain plain text instead of linking to an arbitrary document', () => {
  const duplicated = [...documents, { key: 'skill-3', path: '其他/方法.md', title: '开场方法' }]
  assert.equal(resolveDocument('开场方法', documents[2].path, duplicated), null)
})

test('a local index.md link resolves to the containing folder before the vault root index', () => {
  const withIndex = [...documents, { key: 'creator-7', path: '赛道/游戏/index.md', title: '博主索引', kind: 'creator' }]
  assert.equal(resolveDocument('index.md', documents[1].path, withIndex)?.key, 'creator-7')
})

test('outline IDs stay unique for repeated Chinese headings and bold labels render correctly', () => {
  const result = renderKnowledgeMarkdown('# 标题\n\n## 同名\n\n## 同名\n\n**本次层级：**creator')
  assert.deepEqual(result.outline.map(h => h.id), ['标题', '同名', '同名-1'])
  assert.match(result.html, /<strong>本次层级：<\/strong>creator/)
  assert.match(renderKnowledgeMarkdown('`**说明：**正文`').html, /<code>\*\*说明：\*\*正文<\/code>/)
})

test('file tree includes every document exactly once and keeps the root index first', () => {
  const tree = buildFileTree(documents)
  const found = []
  function visit(nodes) { for (const node of nodes) node.folder ? visit(node.children) : found.push(node.key) }
  visit(tree)
  assert.equal(tree[0].key, 'index')
  assert.deepEqual(found.sort(), ['index', 'skill-1', 'skill-2'])
})
