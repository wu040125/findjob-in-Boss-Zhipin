const { test } = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs'), path = require('node:path'), vm = require('node:vm')
const ts = require('typescript'), React = require('react')
const { renderToStaticMarkup } = require('react-dom/server')
const source = fs.readFileSync(path.join(__dirname, '../app/components/BossWorkbenchControls.tsx'), 'utf8')
const compiled = ts.transpileModule(source, { compilerOptions: { module: ts.ModuleKind.CommonJS, jsx: ts.JsxEmit.ReactJSX } }).outputText
const loaded = {exports:{}}
vm.runInThisContext(`(function(require,module,exports){${compiled}\n})`)(require,loaded,loaded.exports)
const render = props => renderToStaticMarkup(React.createElement(loaded.exports.TaskActions,{mode:'SEARCH_ONLY',running:false,ready:true,confirmed:true,remaining:120,busy:false,onStart(){},onStop(){},...props}))
test('未确认条件或未登录均不能开始，停止入口一直存在',()=>{
  for(const props of [{confirmed:false},{ready:false}]) {
    assert.match(render(props),/disabled=""[^>]*>开始任务/)
    assert.match(render(props),/停止任务/)
  }
})
test('每日额度耗尽仍可搜索，不能投递',()=>{
  assert.doesNotMatch(render({remaining:0}),/disabled=""[^>]*>开始任务/)
  assert.match(render({remaining:0,mode:'LOCAL_APPLY'}),/disabled=""[^>]*>开始任务/)
})
test('三种模式明确区分本轮搜索和本地数据库',()=>{
  const html=renderToStaticMarkup(React.createElement(loaded.exports.ModeChoices,{mode:'SEARCH_ONLY',disabled:false,onChange(){}}))
  assert.match(html,/只搜索岗位/); assert.match(html,/搜索并投递/); assert.match(html,/投递本地岗位/)
  assert.doesNotMatch(html,/AI|图片简历|重复沟通/)
})
test('账号入口唯一，任务忙时不能再打开；岗位查看走操作而非默认浏览器链接',()=>{
  const html=renderToStaticMarkup(React.createElement(loaded.exports.SessionAction,{disabled:false,onCheck(){}}))
  assert.equal((html.match(/<button/g)||[]).length,1);assert.match(html,/检查登录/);assert.doesNotMatch(html,/打开登录窗口/)
  const actions=renderToStaticMarkup(React.createElement(loaded.exports.JobActions,{disabled:true,valid:true,onView(){},onDelete(){}}))
  assert.doesNotMatch(actions,/href=|target=/);assert.match(actions,/disabled=""[^>]*>查看岗位/);assert.match(actions,/disabled=""[^>]*>删除/)
  assert.deepEqual(loaded.exports.jobStatuses,['待投递','已投递','已跳过','需核实'])
})
