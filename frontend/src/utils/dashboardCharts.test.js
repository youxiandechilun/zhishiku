import { test } from 'node:test'
import assert from 'node:assert/strict'
import { buildTrendChart, donutSegments } from './dashboardCharts.js'

test('zero and single-day charts produce finite coordinates without inventing counts', () => {
  const empty = buildTrendChart([])
  assert.ok(empty.series.every(s => s.path === '' && s.total === 0))
  const chart = buildTrendChart([{ date: '2026-10-21', reports: 0, skills: 0, creations: 0 }])
  assert.ok(chart.series.every(s => !s.path.includes('NaN') && s.points[0].value === 0 && s.points[0].y === chart.bottom))
  assert.deepEqual(chart.xTicks.map(tick => tick.label), ['10-21'])
})

test('trend series keep exact daily values and integer axis ticks', () => {
  const chart = buildTrendChart([{ date: '2026-10-20', reports: 1, skills: 4, creations: 2 }, { date: '2026-10-21', reports: 3, skills: 0, creations: 0 }])
  assert.deepEqual(chart.series.map(s => s.total), [4, 4, 2])
  assert.ok(chart.yTicks.every(tick => Number.isInteger(tick.value)))
  assert.ok(chart.series.every(s => s.points.every(p => p.y >= chart.padding.top && p.y <= chart.bottom)))
})

test('donut arcs use all real status counts and handle an empty task history', () => {
  assert.equal(donutSegments([]).segments.length, 0)
  const result = donutSegments([{ key: 'success', count: 9 }, { key: 'failed', count: 1 }, { key: 'pending', count: 0 }])
  assert.equal(result.total, 10)
  assert.equal(result.segments.length, 2)
  assert.ok(Math.abs(result.segments.reduce((sum, row) => sum + row.length, 0) - 2 * Math.PI * 58) < 1e-8)
})

test('narrow charts retain the first and last dates without crowding every date onto the axis', () => {
  const days = Array.from({ length: 30 }, (_, i) => ({ date: `2026-10-${String(i + 1).padStart(2, '0')}`, reports: i, skills: 0, creations: 0 }))
  const chart = buildTrendChart(days, 260, 190)
  assert.ok(chart.xTicks.length <= 4)
  assert.equal(chart.xTicks[0].label, '10-01')
  assert.equal(chart.xTicks.at(-1).label, '10-30')
  assert.equal(chart.series[0].points.length, 30)
})
