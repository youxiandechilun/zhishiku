// Keep the complete vault intact; these options only control its graph projection.
export function projectKnowledgeGraph(documents, relations, options = {}) {
  const { includeDirectories = false, includeInherited = false, showOrphans = true, query = '', limit = 300, focusKey = '' } = options
  const term = query.trim().toLocaleLowerCase()
  const focused = documents.find(n => n.key === focusKey)
  const showDirectories = includeDirectories || (focused && !['skill', 'analysis', 'note'].includes(focused.kind))
  let nodes = documents.filter(n => (showDirectories || ['skill', 'analysis', 'note'].includes(n.kind)) &&
    (!term || [n.title, n.path, ...(n.tags || [])].some(value => value?.toLocaleLowerCase().includes(term))))
  const keys = new Set(nodes.map(n => n.key))
  let edges = relations.filter(e => e.source !== e.target && keys.has(e.source) && keys.has(e.target) && (showDirectories || e.type !== 'belongs_to'))
    .map(e => ({ ...e }))
  if (!showOrphans) {
    const connected = new Set(edges.flatMap(e => [e.source, e.target]))
    nodes = nodes.filter(n => connected.has(n.key))
  }
  const totalNodes = nodes.length
  nodes = nodes.slice(0, limit)
  const displayedKeys = new Set(nodes.map(n => n.key))
  edges = edges.filter(e => displayedKeys.has(e.source) && displayedKeys.has(e.target))
  let hiddenInherited = 0
  if (!includeInherited) {
    // A derived Skill already reaches an inherited video through its source Skill.
    // Remove only those redundant video edges, and retain explicit note references.
    // Process against the remaining edges so cycles cannot remove every evidence path.
    for (const edge of [...edges]) {
      if (edge.type !== 'source_video') continue
      const adjacency = new Map()
      for (const other of edges) {
        if (other === edge || !['source_skill', 'source_video'].includes(other.type)) continue
        if (!adjacency.has(other.source)) adjacency.set(other.source, [])
        adjacency.get(other.source).push(other.target)
      }
      const queue = [edge.source], visited = new Set(queue)
      for (let i = 0; i < queue.length; i++) {
        for (const target of adjacency.get(queue[i]) || []) {
          if (visited.has(target)) continue
          visited.add(target); queue.push(target)
        }
      }
      if (visited.has(edge.target)) { edges = edges.filter(other => other !== edge); hiddenInherited++ }
    }
  }
  const pairs = new Map()
  for (const edge of edges) {
    if (!displayedKeys.has(edge.source) || !displayedKeys.has(edge.target)) continue
    const pair = JSON.stringify([edge.source, edge.target].sort())
    if (pairs.has(pair)) {
      const current = pairs.get(pair)
      if (!current.types.includes(edge.type)) current.types.push(edge.type)
    } else pairs.set(pair, { ...edge, types: [edge.type] })
  }
  return { nodes, edges: [...pairs.values()], hiddenInherited, totalNodes }
}
