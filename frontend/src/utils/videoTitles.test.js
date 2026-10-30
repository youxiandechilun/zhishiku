import { test } from 'node:test'
import assert from 'node:assert/strict'
import { videoTitle } from './videoTitles.js'

test('long captions show their opening line or complete opening sentence', () => {
  assert.equal(videoTitle('比别人早一天，就是比别人值钱一天 赚钱有个最简单的方法'.repeat(4)), '比别人早一天，就是比别人值钱一天')
  assert.equal(videoTitle('把时间用在真正重要的事情上。' + '后面的完整解说'.repeat(20)), '把时间用在真正重要的事情上。')
  assert.equal(videoTitle('一个清晰的标题 #知识分享 #方法\n第二段很长的文案'), '一个清晰的标题')
  assert.equal(videoTitle('我的狗屎系统 ' + '这是完整的解说文案。'.repeat(30)), '我的狗屎系统')
})

test('display titles keep Unicode intact and preserve the source caption', () => {
  const video = { title: '🧠'.repeat(50) }
  assert.equal(videoTitle(video), '🧠'.repeat(40) + '…')
  assert.equal(video.title, '🧠'.repeat(50))
  assert.equal(videoTitle({ title: '原始文案', displayTitle: '服务端展示标题' }), '服务端展示标题')
  assert.equal(videoTitle(' #知识分享 #方法 '), '#知识分享 #方法')
  assert.equal(videoTitle(null), '无标题')
  assert.equal(videoTitle('  '), '无标题')
  assert.equal(videoTitle('A practical guide to writing clear titles with readable examples'), 'A practical guide to writing clear…')
})
