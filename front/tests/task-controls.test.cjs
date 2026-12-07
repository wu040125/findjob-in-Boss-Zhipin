const { test } = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')
const vm = require('node:vm')
const ts = require('typescript')
const React = require('react')
const { renderToStaticMarkup } = require('react-dom/server')

const source = fs.readFileSync(path.join(__dirname, '../app/components/PlatformTaskControls.tsx'), 'utf8')
const compiled = ts.transpileModule(source, { compilerOptions: { module: ts.ModuleKind.CommonJS, jsx: ts.JsxEmit.ReactJSX, esModuleInterop: true } }).outputText
const loaded = { exports: {} }
vm.runInThisContext(`(function(require,module,exports){${compiled}\n})`)(name => name === '@/lib/api' ? { API_BASE: 'http://unused.test' } : require(name), loaded, loaded.exports)
const { TaskControlButtons } = loaded.exports
const render = overrides => renderToStaticMarkup(React.createElement(TaskControlButtons, {
  running: false, stopping: false, startDisabled: false, startLabel: '开始采集',
  onStart() {}, onStop() {}, onStopAll() {}, ...overrides,
}))

test('运行中即使登录状态未确认，也保留停止入口', () => {
  const html = render({ running: true, startDisabled: true })
  assert.match(html, /停止当前任务/)
  assert.match(html, /全部停止/)
  assert.doesNotMatch(html, /开始采集/)
})
test('状态未知时禁止开始，但不会隐藏停止入口', () => {
  const html = render({ startDisabled: true })
  assert.match(html, /disabled=""[^>]*>开始采集/)
  assert.match(html, /<button[^>]*>停止当前任务<\/button>/)
})
test('已发停止请求时不允许重新开始，保留全部停止', () => {
  const html = render({ stopping: true })
  assert.match(html, /停止中/)
  assert.match(html, /disabled=""[^>]*>开始采集/)
  assert.match(html, /全部停止/)
})
