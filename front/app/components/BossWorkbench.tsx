'use client'

import {useCallback,useEffect,useState} from 'react'
import {API_BASE} from '@/lib/api'
import {ModeChoices,TaskActions,TaskMode,SessionAction,JobActions,jobStatuses} from './BossWorkbenchControls'

type Option={name:string;code:string}
type Config={id?:number;keywords?:string;cityCode?:string;jobType?:string;salary?:string;experience?:string;degree?:string;industry?:string;scale?:string;stage?:string;expectedSalaryMin?:number;expectedSalaryMax?:number|null;waitTime?:number;sayHi?:string;filterDeadHr?:number}
type Exclusion={id?:number;type:string;value:string}
type Job={id:number;encryptId:string;jobUrl?:string;jobName?:string;companyName?:string;salary?:string;location?:string;deliveryStatus?:string;statusReason?:string;updatedAt?:string}
type Snapshot={settings:{mode:TaskMode;requirementsConfirmed:boolean};quota:{day:string;used:number;limit:number;remaining:number;confirmed:number;uncertain:number;external:number};task:{isRunning:boolean;stopRequested:boolean;lastMessage:string;currentJob?:string;current?:number;total?:number};session:{state:string;reason:string;canStart:boolean;browserStarted:boolean;busy:boolean}}
type AppStatus={pid:number;state:string;version:string}
const inputClass='w-full rounded-md border border-slate-300 bg-white px-3 py-2 text-sm outline-none focus:border-teal-600'
const buttonClass='rounded-md border border-slate-300 bg-white px-3 py-2 text-sm hover:bg-slate-50 disabled:opacity-40'
const parse=(value?:string)=>value?value.replace(/^\[|\]$/g,'').split(/[,，\n]/).map(x=>x.trim().replace(/^"|"$/g,'')).filter(Boolean):[]
const labels:Record<string,string>={STOPPED:'尚未检查',UNKNOWN:'登录待确认',READY:'登录正常',LOGIN_REQUIRED:'需要登录',VERIFICATION_REQUIRED:'需要人工验证',RATE_LIMITED:'限流，已停止',NETWORK_ERROR:'连接异常'}
async function request<T>(path:string,method='GET',body?:unknown):Promise<T> {
  const response=await fetch(`${API_BASE}${path}`,{method,cache:'no-store',headers:body?{'Content-Type':'application/json'}:undefined,body:body?JSON.stringify(body):undefined,signal:AbortSignal.timeout(method==='GET'?5000:60000)})
  const data=await response.json()
  if(!response.ok||data.success===false) throw new Error(data.message||data.detail||'操作未完成')
  return data
}
function MultiFilter({label,options,value,onChange,disabled}:{label:string;options:Option[];value?:string;onChange:(value:string)=>void;disabled:boolean}) {
  const [query,setQuery]=useState('')
  const selected=parse(value)
  return <div className="space-y-1.5"><span className="text-sm text-slate-600">{label}</span><details className="relative rounded-md border border-slate-300 bg-white">
    <summary className="cursor-pointer truncate px-3 py-2 text-sm">{selected.length?selected.join('、'):'不限'}</summary>
    <div className="absolute z-40 max-h-64 w-72 overflow-y-auto rounded-md border bg-white p-2 shadow-lg">
      <input aria-label={`搜索${label}选项`} value={query} onChange={e=>setQuery(e.target.value)} placeholder="搜索选项" className={`${inputClass} mb-2`}/>
      <button className="mb-1 text-xs text-teal-700" disabled={disabled} onClick={()=>onChange('')}>清为不限</button>
      {options.filter(x=>x.code!=='0'&&x.name.includes(query)).map(x=><label key={x.code} className="flex gap-2 rounded px-2 py-1.5 text-sm hover:bg-slate-50"><input type="checkbox" checked={selected.includes(x.name)} disabled={disabled} onChange={e=>onChange(JSON.stringify(e.target.checked?[...selected,x.name]:selected.filter(v=>v!==x.name)))}/>{x.name}</label>)}
    </div>
  </details></div>
}

export default function BossWorkbench() {
  const [snapshot,setSnapshot]=useState<Snapshot|null>(null),[app,setApp]=useState<AppStatus|null>(null)
  const [config,setConfig]=useState<Config>({}),[options,setOptions]=useState<Record<string,Option[]>>({})
  const [exclusions,setExclusions]=useState<Record<string,string>>({company:'',job:'',recruiter:''}),[savedExclusions,setSavedExclusions]=useState<Exclusion[]>([])
  const [dirty,setDirty]=useState(false),[loaded,setLoaded]=useState(false),[busy,setBusy]=useState(false),[notice,setNotice]=useState(''),[online,setOnline]=useState(false)
  const [jobs,setJobs]=useState<Job[]>([]),[total,setTotal]=useState(0),[page,setPage]=useState(1),[status,setStatus]=useState(''),[keyword,setKeyword]=useState(''),[external,setExternal]=useState('')
  const [lastSync,setLastSync]=useState('')
  const [syncError,setSyncError]=useState('')
  const refresh=useCallback(async()=>{
    const params=new URLSearchParams({page:String(page),size:'15',statuses:status,keyword})
    const [next,process,list]=await Promise.allSettled([request<Snapshot>('/api/boss/workbench'),request<AppStatus>('/api/app/status'),request<{items:Job[];total:number}>(`/api/boss/list?${params}`)])
    setOnline(process.status==='fulfilled')
    setApp(process.status==='fulfilled'?process.value:null)
    setSnapshot(next.status==='fulfilled'?next.value:null)
    if(list.status==='fulfilled'){setJobs(list.value.items);setTotal(list.value.total);setLastSync(new Date().toLocaleTimeString('zh-CN'))}
    setSyncError(process.status==='fulfilled'&&(next.status==='rejected'||list.status==='rejected')?'程序在线，岗位或任务数据暂时无法同步，请查看本机日志。':'')
  },[page,status,keyword])
  useEffect(()=>{
    let disposed=false,pending=false
    const poll=async()=>{if(pending)return;pending=true;try{await refresh()}catch{if(!disposed)setOnline(false)}finally{pending=false}}
    void poll(); const timer=setInterval(()=>void poll(),2000)
    return()=>{disposed=true;clearInterval(timer)}
  },[refresh])
  const loadRequirements=useCallback(async()=>{
    const data=await request<{config:Config;options:Record<string,Option[]>;blacklist:Exclusion[]}>('/api/boss/config')
    setConfig({...data.config,keywords:parse(data.config.keywords).join('，')});setOptions(data.options);setSavedExclusions(data.blacklist)
    setExclusions(Object.fromEntries(['company','job','recruiter'].map(type=>[type,data.blacklist.filter(x=>x.type===type).map(x=>x.value).join('\n')])))
    setLoaded(true)
  },[])
  useEffect(()=>{void loadRequirements().catch(e=>setNotice(String(e)))},[loadRequirements])
  const act=async(action:()=>Promise<unknown>,message?:string)=>{
    setBusy(true);setNotice('')
    try{await action();if(message)setNotice(message);await refresh()}catch(e){setNotice(e instanceof Error?e.message:'操作未完成')}finally{setBusy(false)}
  }
  const running=!!snapshot?.task.isRunning,locked=busy||running||!online||app?.state==='STOPPING',confirmed=!!snapshot?.settings.requirementsConfirmed&&!dirty
  const edit=(key:keyof Config,value:string|number|null)=>{setConfig(current=>({...current,[key]:value}));setDirty(true)}
  const save=()=>act(async()=>{
    await request('/api/boss/config','PUT',{...config,enableAi:0,sendImgResume:0,allowRepeatChat:0})
    const desired=Object.entries(exclusions).flatMap(([type,text])=>[...new Set(text.split(/[\n，,]/).map(x=>x.trim()).filter(Boolean))].map(value=>({type,value})))
    for(const old of savedExclusions) if(!desired.some(x=>x.type===old.type&&x.value===old.value)) await request(`/api/boss/config/blacklist/${old.id}`,'DELETE')
    for(const item of desired) if(!savedExclusions.some(x=>x.type===item.type&&x.value===item.value)) await request('/api/boss/config/blacklist','POST',item)
    await request('/api/boss/workbench/confirm-requirements','POST');await loadRequirements();setDirty(false)
  },'条件已保存并确认，可以选择模式开始任务')
  const session=snapshot?.session
  return <main className="mx-auto max-w-[1440px] space-y-5 px-5 py-7 text-slate-800 md:px-10">
    <header className="flex flex-wrap items-center justify-between gap-4"><div><p className="text-xs font-semibold tracking-widest text-teal-700">BOSS 求职助手</p><h1 className="mt-1 text-2xl font-semibold">BOSS 岗位搜索与投递</h1></div><div className="text-right text-sm"><p className={online?'text-teal-700':'text-red-700'}>{online?app?.state==='STOPPING'?'程序关闭中…':`● 程序在线 · v${app?.version||"dev"} · PID ${app?.pid}`:'● 程序离线'}</p><p className="mt-1 text-xs text-slate-500">使用桌面启动器开启、关闭程序</p></div></header>
    {!online&&<div role="alert" className="rounded-lg border border-amber-200 bg-amber-50 p-4 text-sm">程序未连接。请在“求职助手启动器”中点击“开启程序”。</div>}
    {syncError&&<div role="alert" className="rounded-lg border border-amber-200 bg-amber-50 p-4 text-sm">{syncError}</div>}
    {notice&&<div role="status" className="rounded-lg border border-teal-200 bg-teal-50 p-3 text-sm">{notice}</div>}
    <section className="rounded-xl border border-slate-200 bg-white p-5"><div className="flex flex-wrap items-center justify-between gap-4"><div><h2 className="font-semibold">1. 检查账号</h2><p className="mt-2 text-sm"><span className={session?.canStart?'font-medium text-teal-700':'font-medium text-amber-700'}>{session?labels[session.state]||session.state:'等待程序连接'}</span><span className="ml-3 text-slate-500">{session?.reason}</span></p></div><SessionAction disabled={locked||!!session?.busy} onCheck={()=>void act(()=>request('/api/boss/session/check','POST'))}/></div><p className="mt-3 text-xs text-slate-500">复用本机保存的登录。检查正常后 Chrome 自动最小化；需要登录或验证时才显示同一窗口，完成后自动更新。任务在后台运行。</p></section>
    <section className="rounded-xl border border-slate-200 bg-white p-5"><details open={!confirmed}><summary className="cursor-pointer font-semibold">2. 确认投递条件与排除条件 <span className={`ml-2 text-xs ${confirmed?'text-teal-700':'text-amber-700'}`}>{confirmed?'已确认，可展开修改':dirty?'有未保存修改':'请保存并确认'}</span></summary><div className="mt-5 space-y-5">
      <label className="block space-y-1.5 text-sm"><span>搜索关键词（逗号分隔）</span><input aria-label="搜索关键词" value={config.keywords||''} disabled={locked||!loaded} onChange={e=>edit('keywords',e.target.value)} className={inputClass}/></label>
      <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4">{(['cityCode','jobType'] as const).map(key=><label className="space-y-1.5 text-sm" key={key}><span>{key==='cityCode'?'城市':'求职类型'}</span><select aria-label={key==='cityCode'?'城市':'求职类型'} className={inputClass} value={parse(config[key])[0]||''} disabled={locked} onChange={e=>edit(key,e.target.value)}><option value="">不限</option>{(options[key==='cityCode'?'city':'jobType']||[]).filter(x=>x.code!=='0').map(x=><option key={x.code} value={x.name}>{x.name}</option>)}</select></label>)}
      {([['salary','薪资待遇'],['experience','工作经验'],['degree','学历要求'],['industry','公司行业'],['scale','公司规模']] as const).map(([key,label])=><MultiFilter key={key} label={label} options={options[key]||[]} value={config[key]} disabled={locked} onChange={value=>edit(key,value)}/>)}
      <label className="space-y-1.5 text-sm"><span>税前月薪底线（K）</span><input aria-label="税前月薪底线" type="number" min="0" value={config.expectedSalaryMin??0} disabled={locked} onChange={e=>edit('expectedSalaryMin',Number(e.target.value))} className={inputClass}/></label></div>
      <div className="grid gap-4 md:grid-cols-3">{[['company','排除公司关键词'],['job','排除岗位关键词'],['recruiter','排除招聘者关键词']].map(([type,label])=><label key={type} className="space-y-1.5 text-sm"><span>{label}（每行一个）</span><textarea aria-label={label} rows={3} value={exclusions[type]||''} disabled={locked} className={inputClass} onChange={e=>{setExclusions(current=>({...current,[type]:e.target.value}));setDirty(true)}}/></label>)}</div>
      <label className="flex items-center gap-2 text-sm"><input type="checkbox" checked={config.filterDeadHr===1} disabled={locked} onChange={e=>edit('filterDeadHr',e.target.checked?1:0)}/>排除长期未活跃的招聘者（活跃时间以“年”显示）</label>
      {parse(config.stage).length>0&&<MultiFilter label="已设置的融资阶段" options={options.stage||[]} value={config.stage} disabled={locked} onChange={value=>edit('stage',value)}/>}
      {!!config.expectedSalaryMax&&config.expectedSalaryMax>0&&<label className="block max-w-xs space-y-1.5 text-sm"><span>已设置的期望月薪上限（K，0为不限）</span><input type="number" min="0" value={config.expectedSalaryMax} disabled={locked} onChange={e=>edit('expectedSalaryMax',Number(e.target.value))} className={inputClass}/></label>}
      <details><summary className="cursor-pointer text-sm text-slate-600">首次投递招呼与访问间隔</summary><div className="mt-3 grid gap-4 md:grid-cols-[1fr_180px]"><label className="space-y-1.5 text-sm"><span>首次投递招呼</span><textarea aria-label="首次投递招呼" rows={3} value={config.sayHi||''} disabled={locked} onChange={e=>edit('sayHi',e.target.value)} className={inputClass}/></label><label className="space-y-1.5 text-sm"><span>岗位间隔（秒）</span><input type="number" min="3" value={config.waitTime??5} disabled={locked} onChange={e=>edit('waitTime',Math.max(3,Number(e.target.value)))} className={inputClass}/></label></div></details>
      <div className="flex flex-wrap items-center gap-4"><button disabled={locked||!loaded} onClick={()=>void save()} className="rounded-lg bg-slate-800 px-4 py-2.5 text-sm font-medium text-white disabled:opacity-40">保存并确认条件</button><p className="text-xs text-slate-500">条件修改后需重新确认。薪资或筛选资料不足时跳过自动投递。排除词按公司名、岗位名、招聘者职位匹配，英文字母不区分大小写。正常出差、现场支持不等同于外包。</p></div>
    </div></details></section>
    <section className="space-y-4 rounded-xl border border-slate-200 bg-white p-5"><div className="flex flex-wrap items-center justify-between gap-3"><h2 className="font-semibold">3. 选择任务</h2><p className="text-sm">今日额度 <strong className="text-teal-700">{snapshot?.quota.used??0} / {snapshot?.quota.limit??120}</strong><span className="ml-3 text-xs text-slate-500">已确认 {snapshot?.quota.confirmed??0} · 待确认 {snapshot?.quota.uncertain??0} · 剩余 {snapshot?.quota.remaining??120}</span></p></div>
      <ModeChoices mode={snapshot?.settings.mode||'SEARCH_ONLY'} disabled={locked||!confirmed} onChange={mode=>void act(()=>request('/api/boss/workbench/mode','PUT',{mode}))}/>
      <div className="flex flex-wrap items-center justify-between gap-4 border-t border-slate-100 pt-4"><div><p role="status" className="text-sm font-medium">{running?snapshot?.task.stopRequested?'正在停止，等待当前操作退出…':'任务运行中':'当前没有运行任务'}</p><p className="mt-1 text-xs text-slate-500">{snapshot?.task.lastMessage||'先检查账号并确认条件'}</p>{running&&snapshot?.task.currentJob&&<p className="mt-2 text-sm text-teal-700">当前岗位：{snapshot.task.currentJob}</p>}</div><TaskActions mode={snapshot?.settings.mode||'SEARCH_ONLY'} running={running} ready={online&&!!session?.canStart&&app?.state!=='STOPPING'} confirmed={confirmed} remaining={snapshot?.quota.remaining??0} busy={busy} stopping={snapshot?.task.stopRequested} onStart={()=>void act(()=>request('/api/boss/start','POST'))} onStop={()=>void act(()=>request('/api/boss/stop','POST'))}/></div>
      <details><summary className="cursor-pointer text-xs text-slate-500">今天在手机App或其他地方投递过？补记用量</summary><div className="mt-3 flex flex-wrap items-center gap-2 text-sm"><span>其他渠道已用：{snapshot?.quota.external??0}</span><input aria-label="其他渠道当日已用" type="number" min={snapshot?.quota.external??0} max="10000" value={external} onChange={e=>setExternal(e.target.value)} className={`${inputClass} !w-24`}/><button className={buttonClass} disabled={locked||external===''} onClick={()=>void act(()=>request('/api/boss/workbench/external-usage','PUT',{used:Number(external)}),'当日用量已补记')}>补记</button><span className="text-xs text-slate-500">当日只增不减，重启不会清零。</span></div></details>
    </section>
    <section className="overflow-hidden rounded-xl border border-slate-200 bg-white"><div className="flex flex-wrap items-center justify-between gap-3 p-5"><div><h2 className="font-semibold">本地岗位 <span className="ml-2 text-sm font-normal text-slate-500">{total} 条</span></h2><p className="mt-1 text-xs text-slate-500">链接与状态保存到本机 · 每2秒同步 · {lastSync||'等待同步'}</p></div><div className="flex gap-2"><input aria-label="搜索本地岗位" placeholder="岗位或公司" value={keyword} onChange={e=>{setKeyword(e.target.value);setPage(1)}} className={inputClass}/><select aria-label="岗位投递状态" className={inputClass} value={status} onChange={e=>{setStatus(e.target.value);setPage(1)}}><option value="">全部状态</option>{jobStatuses.map(value=><option key={value}>{value}</option>)}</select></div></div>
      <div className="overflow-x-auto"><table className="w-full text-left text-sm"><thead className="border-y bg-slate-50 text-xs text-slate-500"><tr>{['岗位 / 公司','薪资','城市','投递状态与原因','更新时间','操作'].map(label=><th className="whitespace-nowrap px-5 py-3 font-medium" key={label}>{label}</th>)}</tr></thead><tbody>{jobs.map(job=><tr key={job.id} className="border-b border-slate-100"><td className="max-w-sm px-5 py-3"><p className="font-medium">{job.jobName||'未命名岗位'}</p><p className="mt-1 text-xs text-slate-500">{job.companyName}</p></td><td className="whitespace-nowrap px-5 py-3">{job.salary||'待核实'}</td><td className="px-5 py-3">{job.location||'待核实'}</td><td className="whitespace-nowrap px-5 py-3"><span className={`rounded px-2 py-1 text-xs ${job.deliveryStatus==='已投递'?'bg-teal-50 text-teal-800':job.deliveryStatus==='需核实'?'bg-amber-50 text-amber-800':'bg-slate-100 text-slate-600'}`}>{job.deliveryStatus||'待投递'}</span><p className="mt-2 max-w-64 whitespace-normal text-xs leading-5 text-slate-500">{job.statusReason}</p></td><td className="whitespace-nowrap px-5 py-3 text-xs text-slate-500">{job.updatedAt?.replace('T',' ').slice(0,19)||'—'}</td><td className="px-5 py-3"><JobActions disabled={locked||!!session?.busy} valid={!!job.encryptId&&/^[\w-]+$/.test(job.encryptId)} onView={()=>void act(()=>request(`/api/boss/jobs/${job.id}/view`,'POST'))} onDelete={()=>{if(window.confirm('删除这个岗位的本地明细？联系历史和今日额度仍保留，重新搜到也不会重复投递。'))void act(()=>request(`/api/boss/jobs/${job.id}`,'DELETE'),'明细已删除，联系历史和额度保留')}}/></td></tr>)}</tbody></table>{!jobs.length&&<p className="p-8 text-center text-sm text-slate-500">没有符合当前列表筛选的岗位</p>}</div>
      <footer className="flex items-center justify-between gap-3 p-4 text-xs text-slate-500"><div className="space-y-1"><p>已投递：确认发送；已跳过：不符条件或已有联系；需核实：可能已发送，禁止自动重发。</p><p>查看岗位复用工具登录；任务结束后可查看或清理。删除明细仍保留联系历史和当日额度，重新搜索自动识别。</p><button className="pt-2 text-slate-600 underline disabled:opacity-40" disabled={locked||!!session?.busy||!total} onClick={()=>{if(window.confirm('清空全部本地岗位明细？联系历史和每日额度仍保留。此操作不只是清空当前筛选结果。'))void act(()=>request('/api/boss/jobs','DELETE'),'岗位库存已清空，联系历史和额度保留')}}>清空全部岗位明细</button></div><div className="flex items-center gap-3"><button className={buttonClass} disabled={page<=1} onClick={()=>setPage(page-1)}>上一页</button><span>{page} / {Math.max(1,Math.ceil(total/15))}</span><button className={buttonClass} disabled={page*15>=total} onClick={()=>setPage(page+1)}>下一页</button></div></footer>
    </section>
  </main>
}
