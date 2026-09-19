import { marked } from 'marked'
import DOMPurify from 'dompurify'

const FRONT_MATTER_FIELDS = ['title', 'version', 'status', 'audience', 'scope']

marked.setOptions({
  gfm: true,
  breaks: true,
  headerIds: false,
  mangle: false
})

/**
 * 解析知识库文档。知识库由管理员维护，渲染前仍必须经过 DOMPurify，
 * 不能因为内容来自后台就直接使用 v-html。
 */
export function parseKnowledgeMarkdown(source) {
  const content = typeof source === 'string' ? source.replace(/^\uFEFF/, '') : ''
  const frontMatter = extractFrontMatter(content)
  const html = DOMPurify.sanitize(marked.parse(frontMatter.body), {
    USE_PROFILES: { html: true },
    FORBID_TAGS: ['style', 'script', 'iframe', 'object', 'embed', 'form', 'input'],
    FORBID_ATTR: ['style', 'onerror', 'onclick', 'onload', 'srcset']
  })
  return { meta: frontMatter.meta, body: frontMatter.body, html }
}

/**
 * 检索结果通常是 Markdown 切片，不含完整 front matter；仍走同一清理流程。
 */
export function renderKnowledgeMarkdown(source) {
  return parseKnowledgeMarkdown(source).html
}

function extractFrontMatter(content) {
  const match = content.match(/^---\s*\r?\n([\s\S]*?)\r?\n---\s*(?:\r?\n|$)/)
  if (!match) return { meta: {}, body: content }

  const meta = {}
  match[1].split(/\r?\n/).forEach(line => {
    const separator = line.indexOf(':')
    if (separator < 1) return
    const key = line.slice(0, separator).trim()
    if (!FRONT_MATTER_FIELDS.includes(key)) return
    meta[key] = line.slice(separator + 1).trim().replace(/^['"]|['"]$/g, '')
  })
  return { meta, body: content.slice(match[0].length) }
}

