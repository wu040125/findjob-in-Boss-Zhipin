'use client'

import { useCallback, useEffect, useState } from 'react'
import { API_BASE } from '@/lib/api'

type Platform = 'boss' | 'liepin' | '51job' | 'zhilian'
type Status = { isRunning: boolean; isLoggedIn: boolean; stopRequested?: boolean }
const platforms: Platform[] = ['boss']
const buttonClass = 'rounded-lg px-4 py-2 text-sm font-medium text-white disabled:cursor-not-allowed disabled:opacity-50'

export function TaskControlButtons({ running, stopping, startDisabled, startLabel, onStart, onStop, onStopAll }: {
  running: boolean; stopping: boolean; startDisabled: boolean; startLabel: string
  onStart: () => void; onStop: () => void; onStopAll: () => void
}) {
  return <div className="flex flex-wrap items-center gap-2">
    {!running && <button type="button" className={`${buttonClass} bg-emerald-600`} disabled={startDisabled || stopping} onClick={onStart}>{startLabel}</button>}
    <button type="button" className={`${buttonClass} bg-red-600`} disabled={stopping} onClick={onStop}>{stopping ? '停止中…' : '停止当前任务'}</button>
    <button type="button" className={`${buttonClass} bg-slate-700`} onClick={onStopAll}>全部停止</button>
  </div>
}

export default function PlatformTaskControls({ platform, running, isLoggedIn, checkingLogin, onRunningChange, onStart, startLabel = '开始投递' }: {
  platform: Platform; running: boolean; isLoggedIn: boolean; checkingLogin: boolean
  onRunningChange: (running: boolean) => void; onStart: () => Promise<void>; startLabel?: string
}) {
  const [status, setStatus] = useState<Status | null>(null)
  const [starting, setStarting] = useState(false)
  const [stopping, setStopping] = useState(false)
  const [message, setMessage] = useState('')
  const refresh = useCallback(async () => {
    const response = await fetch(`${API_BASE}/api/${platform}/status`, { cache: 'no-store', signal: AbortSignal.timeout(5000) })
    if (!response.ok) throw new Error('任务状态暂时不可用，仍可尝试停止')
    const next: Status = await response.json()
    setStatus(next)
    onRunningChange(next.isRunning)
    if (!next.isRunning) setStopping(false)
    return next
  }, [platform, onRunningChange])

  useEffect(() => {
    let pending = false
    let disposed = false
    const poll = async () => {
      if (pending) return
      pending = true
      try { await refresh() } catch (error) {
        if (!disposed) setMessage(error instanceof Error ? error.message : '读取任务状态失败')
      } finally { pending = false }
    }
    void poll()
    const interval = setInterval(() => { void poll() }, 1500)
    return () => { disposed = true; clearInterval(interval) }
  }, [refresh])

  const stop = async (all: boolean) => {
    setStopping(true)
    setMessage('正在请求停止…')
    try {
      const targets = all ? platforms : [platform]
      const results = await Promise.all(targets.map(async target => {
        const response = await fetch(`${API_BASE}/api/${target}/stop`, { method: 'POST', signal: AbortSignal.timeout(5000) })
        const result = await response.json()
        if (response.ok && result.success) return null
        const stateResponse = await fetch(`${API_BASE}/api/${target}/status`, { cache: 'no-store', signal: AbortSignal.timeout(5000) })
        if (stateResponse.ok && !(await stateResponse.json()).isRunning) return null
        return `${target}：${result.message || '停止失败'}`
      }))
      const next = await refresh()
      const failures = results.filter(Boolean)
      setMessage(failures.length ? failures.join('；') : next.isRunning ? '停止请求已发送，等待当前操作退出；尚未重新开始' : '当前任务已停止')
    } catch (error) {
      setMessage(error instanceof Error ? error.message : '停止失败，请重试')
      setStopping(false)
    }
  }

  const start = async () => {
    setStarting(true)
    setMessage('')
    try { await onStart(); await refresh() } catch (error) {
      setMessage(error instanceof Error ? error.message : '启动失败')
    } finally { setStarting(false) }
  }
  const active = status?.isRunning ?? running
  const requestedStop = stopping || !!status?.stopRequested
  const loggedIn = status?.isLoggedIn ?? isLoggedIn
  return <section aria-label="任务控制" className="sticky top-2 z-30 flex flex-wrap items-center justify-between gap-3 rounded-xl border bg-white/95 p-4 shadow-sm backdrop-blur dark:bg-slate-900/95">
    <div className="space-y-1 text-sm">
      <p role="status" className="font-semibold">{starting ? '正在启动…' : requestedStop ? '停止中，请等待当前操作退出' : active ? '任务运行中（可能正在排队）' : status ? '当前任务已停止' : '正在读取后台状态…'}</p>
      <p className="text-xs text-slate-500">本版仅运行 BOSS。刷新或切换页面不会停止后台任务。</p>
      {message && <p role="status" className="text-xs">{message}</p>}
    </div>
    <TaskControlButtons running={active} stopping={requestedStop} startDisabled={!status || !loggedIn || starting}
      startLabel={!status && checkingLogin ? '读取状态中…' : !loggedIn ? '请先登录平台' : startLabel}
      onStart={() => { void start() }} onStop={() => { void stop(false) }} onStopAll={() => { void stop(true) }} />
  </section>
}
