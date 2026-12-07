'use client'

export type TaskMode = 'SEARCH_ONLY' | 'SEARCH_AND_APPLY' | 'LOCAL_APPLY'
export const jobStatuses=['待投递','已投递','已跳过','需核实'] as const
export function SessionAction({disabled,onCheck}:{disabled:boolean;onCheck:()=>void}) {
  return <button className="rounded-md border border-slate-300 bg-white px-3 py-2 text-sm disabled:opacity-40" disabled={disabled} onClick={onCheck}>检查登录</button>
}
export function JobActions({disabled,valid,onView,onDelete}:{disabled:boolean;valid:boolean;onView:()=>void;onDelete:()=>void}) {
  return <div className="flex items-center gap-3 whitespace-nowrap"><button disabled={disabled||!valid} onClick={onView} className="text-teal-700 underline underline-offset-4 disabled:opacity-40">查看岗位</button><button disabled={disabled} onClick={onDelete} className="text-xs text-slate-500 disabled:opacity-40">删除</button></div>
}
export const modes: {value: TaskMode; title: string; description: string}[] = [
  {value:'SEARCH_ONLY',title:'只搜索岗位',description:'搜索并保存岗位，不联系招聘者'},
  {value:'SEARCH_AND_APPLY',title:'搜索并投递',description:'投递本轮搜索中符合条件的岗位'},
  {value:'LOCAL_APPLY',title:'投递本地岗位',description:'复核本地未投递岗位，不继续搜索'},
]
export function ModeChoices({mode,disabled,onChange}:{mode:TaskMode;disabled:boolean;onChange:(mode:TaskMode)=>void}) {
  return <div role="radiogroup" aria-label="任务模式" className="grid gap-3 md:grid-cols-3">{modes.map(item=><label key={item.value} className={`flex cursor-pointer gap-3 rounded-lg border p-4 ${mode===item.value?'border-teal-600 bg-teal-50':'border-slate-200'}`}>
    <input type="radio" name="task-mode" value={item.value} checked={mode===item.value} disabled={disabled} onChange={()=>onChange(item.value)} className="mt-1 accent-teal-700"/>
    <span><strong className="block text-sm">{item.title}</strong><span className="mt-1 block text-xs leading-5 text-slate-500">{item.description}</span></span>
  </label>)}</div>
}
export function TaskActions({mode,running,ready,confirmed,remaining,busy,stopping=false,onStart,onStop}:{mode:TaskMode;running:boolean;ready:boolean;confirmed:boolean;remaining:number;busy:boolean;stopping?:boolean;onStart:()=>void;onStop:()=>void}) {
  const blocked=busy||running||!ready||!confirmed||(mode!=='SEARCH_ONLY'&&remaining<=0)
  return <div className="flex flex-wrap gap-3">
    <button className="rounded-lg bg-teal-700 px-5 py-2.5 font-medium text-white disabled:opacity-40" disabled={blocked} onClick={onStart}>开始任务</button>
    <button className="rounded-lg border border-red-200 px-5 py-2.5 font-medium text-red-700 disabled:opacity-40" disabled={!running||stopping} onClick={onStop}>{stopping?'停止中…':'停止任务'}</button>
  </div>
}
