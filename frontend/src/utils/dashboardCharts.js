export const productionSeries = [
  { key: 'reports', label: '分析报告', color: '#5b8def' },
  { key: 'skills', label: '新增 Skill', color: '#4eb7a2' },
  { key: 'creations', label: '创作记录', color: '#e9ad54' }
]

const count = value => Math.max(0, Number.isFinite(Number(value)) ? Number(value) : 0)

export function buildTrendChart(rows, width = 640, height = 220) {
  const padding = { left: 34, right: 18, top: 16, bottom: 30 }
  const bottom = height - padding.bottom, plotHeight = bottom - padding.top
  const max = Math.max(1, ...rows.flatMap(row => productionSeries.map(s => count(row[s.key]))))
  const magnitude = 10 ** Math.floor(Math.log10(max / 4))
  const step = Math.max(1, [1, 2, 5, 10].map(n => n * magnitude).find(n => n >= max / 4))
  const top = Math.ceil(max / step) * step
  const x = index => rows.length < 2 ? width / 2 : padding.left + index * (width - padding.left - padding.right) / (rows.length - 1)
  const y = value => bottom - count(value) / top * plotHeight
  const series = productionSeries.map(s => {
    const points = rows.map((row, i) => ({ x: x(i), y: y(row[s.key]), value: count(row[s.key]) }))
    const path = points.map((point, i) => `${i ? 'L' : 'M'}${point.x.toFixed(2)},${point.y.toFixed(2)}`).join(' ')
    return { ...s, points, path, area: points.length ? `${path} L${points.at(-1).x},${bottom} L${points[0].x},${bottom} Z` : '', total: points.reduce((sum, p) => sum + p.value, 0) }
  })
  const tickIntervals = Math.max(2, Math.min(6, Math.floor((width - padding.left - padding.right) / 70)))
  const interval = Math.max(1, Math.ceil((rows.length - 1) / tickIntervals))
  return {
    width, height, bottom, padding, series,
    yTicks: Array.from({ length: Math.round(top / step) + 1 }, (_, i) => ({ value: i * step, y: y(i * step) })),
    xTicks: rows.map((row, i) => ({ x: x(i), label: row.date.slice(5), index: i })).filter((row, i) => i % interval === 0 || i === rows.length - 1),
    slots: rows.map((row, i) => ({ ...row, x: x(i), index: i }))
  }
}

export function donutSegments(rows, radius = 58) {
  const total = rows.reduce((sum, row) => sum + count(row.count), 0), circumference = 2 * Math.PI * radius
  let offset = 0
  return { total, segments: rows.filter(row => count(row.count) > 0).map(row => {
    const length = count(row.count) / total * circumference
    const segment = { ...row, length, offset: -offset, circumference }
    offset += length
    return segment
  }) }
}
