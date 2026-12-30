import type { FormEvent } from 'react'
import { Navigate, useLocation } from 'react-router'
import { ApiError, isTooMany } from '../api/client'
import { useLogin, useMe } from '../api/queries'
import { DemoButton } from '../auth/DemoButton'

export function LoginPage() {
  const { data: me } = useMe()
  const login = useLogin()
  const from = (useLocation().state as { from?: string } | null)?.from ?? '/'

  if (me) return <Navigate to={from === '/login' ? '/' : from} replace />

  function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    const form = new FormData(event.currentTarget)
    login.mutate({ username: String(form.get('username')), password: String(form.get('password')) })
  }

  return (
    <div className="max-w-sm">
      <title>Log in · Live Auction</title>
      <h1 className="text-3xl">Log in</h1>
      <form onSubmit={submit} className="mt-5 space-y-4">
        <label className="block">
          <span className="font-semibold">Email</span>
          <input name="username" type="email" required autoComplete="username" className="field" />
        </label>
        <label className="block">
          <span className="font-semibold">Password</span>
          <input name="password" type="password" required autoComplete="current-password" className="field" />
        </label>
        {login.error && (
          <p role="alert" className="font-semibold text-lose">
            {loginProblem(login.error)}
          </p>
        )}
        <button type="submit" className="button-primary w-full py-3" disabled={login.isPending}>
          Log in
        </button>
      </form>
      <div className="mt-8 border-t border-line pt-6">
        <p className="mb-3">Just looking around? No registration needed.</p>
        <DemoButton />
      </div>
    </div>
  )
}

function loginProblem(error: Error): string {
  if (isTooMany(error)) return 'Too many attempts. Wait a minute, then try again.'
  if (error instanceof ApiError && error.status === 401) return 'Wrong email or password.'
  return 'The login did not work. Try again.'
}
