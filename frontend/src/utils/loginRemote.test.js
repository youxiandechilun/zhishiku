import test from 'node:test'
import assert from 'node:assert/strict'
import { normalizedPoint, createLoginInputRelay } from './loginRemote.js'

test('scaled and mobile image positions use image bounds and clamp a release outside the image', () => {
  assert.deepEqual(normalizedPoint(160, 100, { left: 10, top: 20, width: 300, height: 160 }), { x: .5, y: .5 })
  assert.equal(normalizedPoint(0, 0, { left: 10, top: 20, width: 300, height: 160 }), null)
  assert.deepEqual(normalizedPoint(999, -5, { left: 10, top: 20, width: 300, height: 160 }, true), { x: 1, y: 0 })
  assert.equal(normalizedPoint(1, 1, { left: 0, top: 0, width: 0, height: 20 }), null)
  assert.equal(normalizedPoint(NaN, 1, { left: 0, top: 0, width: 20, height: 20 }), null)
})

test('a slow connection preserves down, latest movement and up with strictly serial requests', async () => {
  const requests = [], releases = []
  const relay = createLoginInputRelay((payload) => {
    requests.push(payload)
    return new Promise((resolve) => releases.push(resolve))
  }, assert.fail, 10000)
  relay.enqueue(1, { type: 'down', x: .1, y: .2 })
  const flushing = relay.flush()
  relay.enqueue(1, { type: 'move', x: .2, y: .2 })
  relay.enqueue(1, { type: 'move', x: .4, y: .3 })
  relay.enqueue(1, { type: 'up', x: .5, y: .3 }, true)
  assert.equal(requests.length, 1)
  releases.shift()()
  await new Promise((resolve) => setImmediate(resolve))
  assert.deepEqual(requests[1].actions.map((action) => action.type), ['move', 'up'])
  assert.equal(requests[1].actions[0].x, .4)
  assert.deepEqual(requests.map((request) => request.sequence), [1, 2])
  releases.shift()()
  await flushing
  relay.dispose()
})

test('different coordinate systems are never combined and request batches stay bounded', async () => {
  const requests = []
  const relay = createLoginInputRelay(async (payload) => requests.push(payload), assert.fail, 10000)
  for (let i = 0; i < 25; i++) relay.enqueue(1, { type: 'key', key: 'Tab' })
  relay.enqueue(2, { type: 'down', x: .2, y: .3 })
  await relay.flush()
  assert.deepEqual(requests.map((request) => [request.viewId, request.actions.length]), [[1, 24], [1, 1], [2, 1]])
  relay.dispose()
})

test('an input failure clears stale actions and closing prevents delayed requests', async () => {
  const errors = [], requests = []
  const relay = createLoginInputRelay(async (payload) => { requests.push(payload); throw new Error('disconnected') }, (error) => errors.push(error.message), 10000)
  relay.enqueue(1, { type: 'down', x: .1, y: .2 })
  relay.enqueue(2, { type: 'up', x: .2, y: .2 })
  await relay.flush()
  assert.deepEqual(errors, ['disconnected'])
  assert.equal(requests.length, 1)
  relay.enqueue(2, { type: 'down', x: .1, y: .2 })
  relay.dispose()
  await relay.flush()
  assert.equal(requests.length, 1)
})
