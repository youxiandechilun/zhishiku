// A display label only: the original caption remains available to readers and the model.
export function videoTitle(video) {
  if (video && typeof video === 'object' && video.displayTitle) return video.displayTitle
  const raw = typeof video === 'string' ? video : video?.title
  if (!raw?.trim()) return '无标题'
  const first = raw.trim().split(/\r\n|[\n\r\v\f\u0085\u2028\u2029]/, 1)[0].trim()
  let clean = first.replace(/(?<!\S)#[^\s#]+(?:#[^\s#]+)*/gu, ' ').replace(/\s+/gu, ' ').trim()
  if (!clean) clean = first.replace(/\s+/gu, ' ').trim()
  const space = clean.indexOf(' ')
  const leadLength = Array.from(clean.slice(0, space)).length
  if (Array.from(raw).length > 40 && space > 0 && leadLength >= 4 && leadLength <= 32 && /\p{Script=Han}/u.test(clean.slice(0, space))) return clean.slice(0, space)
  const points = Array.from(clean)
  if (points.length <= 40) return clean
  const sentence = clean.match(/[。！？!?；;]/u)
  if (sentence) {
    const end = sentence.index + 1
    const length = Array.from(clean.slice(0, end)).length
    if (length >= 6 && length <= 40) return clean.slice(0, end)
  }
  let prefix = points.slice(0, 40).join('')
  const boundary = prefix.lastIndexOf(' ')
  if (!/\p{Script=Han}/u.test(prefix) && boundary >= 20) prefix = prefix.slice(0, boundary)
  return `${prefix.trimEnd()}…`
}
