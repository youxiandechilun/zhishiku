import { test } from 'node:test'
import assert from 'node:assert/strict'
import { projectKnowledgeGraph } from './knowledgeGraph.js'

const nodes = ['a', 'b', 'c'].map(key => ({ key, kind: 'skill', title: key, path: `${key}.md` }))
nodes.push({ key: 'video', kind: 'analysis', title: '视频拆解', path: '拆解.md' }, { key: 'folder', kind: 'creator', title: '博主', path: '博主/index.md' })

test('manual Markdown notes appear in the default and local note graph without enabling directory nodes', () => {
  const manual = { key: 'note-one', kind: 'note', title: '自己的笔记', path: '笔记.md' }
  const graph = projectKnowledgeGraph([...nodes, manual], [{ source: manual.key, target: 'a', type: 'reference' }], { focusKey: manual.key })
  assert.ok(graph.nodes.some(n => n.key === manual.key))
  assert.ok(graph.nodes.every(n => n.kind !== 'creator'))
  assert.equal(graph.edges.length, 1)
})
const edges = [
  { source: 'b', target: 'a', type: 'source_skill' },
  { source: 'c', target: 'b', type: 'source_skill' },
  ...['a', 'b', 'c'].map(source => ({ source, target: 'video', type: 'source_video' })),
  { source: 'a', target: 'folder', type: 'belongs_to' }
]

test('default graph keeps notes and source links, folding inherited video evidence only', () => {
  const graph = projectKnowledgeGraph(nodes, edges)
  assert.deepEqual(graph.nodes.map(n => n.key), ['a', 'b', 'c', 'video'])
  assert.equal(graph.edges.length, 3)
  assert.equal(graph.hiddenInherited, 2)
  assert.ok(graph.edges.some(e => e.source === 'a' && e.target === 'video'))
  assert.equal(edges.length, 6, 'projection must not change the original relationships')
  assert.equal(projectKnowledgeGraph(nodes, edges, { includeInherited: true, includeDirectories: true }).edges.length, 6)
})

test('cycles retain an evidence path and explicit Markdown references stay visible', () => {
  const graph = projectKnowledgeGraph(nodes, [...edges, { source: 'a', target: 'b', type: 'source_skill' }, { source: 'c', target: 'video', type: 'reference' }])
  assert.ok(graph.edges.some(e => e.types.includes('source_video')))
  assert.ok(graph.edges.some(e => e.types.includes('reference')))
})

test('parallel and reverse links draw one line without losing relation types', () => {
  const graph = projectKnowledgeGraph(nodes, [edges[0], { source: 'a', target: 'b', type: 'reference' }, edges[0]])
  assert.equal(graph.edges.length, 1)
  assert.deepEqual(graph.edges[0].types, ['source_skill', 'reference'])
})

test('search and local directory views preserve valid endpoints, limits and orphan filters', () => {
  assert.equal(projectKnowledgeGraph(nodes, edges, { query: '视频' }).nodes[0].key, 'video')
  assert.equal(projectKnowledgeGraph(nodes, [], { showOrphans: false }).nodes.length, 0)
  const local = projectKnowledgeGraph(nodes, edges, { focusKey: 'folder' })
  assert.ok(local.nodes.some(n => n.key === 'folder'))
  const limited = projectKnowledgeGraph(nodes, edges, { limit: 2 })
  assert.equal(limited.totalNodes, 4)
  assert.ok(limited.edges.every(e => limited.nodes.some(n => n.key === e.source) && limited.nodes.some(n => n.key === e.target)))
})
