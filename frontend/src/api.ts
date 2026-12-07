import type {
  AuthUser,
  Category,
  CreateTransaction,
  CreateGoal,
  CreateScheduledPayment,
  Goal,
  GoalContribution,
  NotificationSettings,
  UnsubscribeType,
  AddGoalContributionResult,
  BankAspsp,
  BankConnection,
  BankSyncResult,
  BankTransaction,
  ScheduledPayment,
  Summary,
  Transaction,
  TransactionSource,
  UpdateGoal,
} from './types'

const API_URL = (
  import.meta.env.VITE_API_URL
  ?? (import.meta.env.PROD
    // Same-origin path proxied by Vercel (see vercel.json) so the session and
    // CSRF cookies are first-party and the browser always sends them.
    ? '/api/v1'
    : 'http://localhost:8080/api/v1')
).replace(/\/+$/, '')

export class ApiError extends Error {
  constructor(message: string, readonly status: number) {
    super(message)
  }
}

let csrfToken: string | null = null
let csrfTokenRequest: Promise<string> | null = null

async function getCsrfToken(): Promise<string> {
  if (csrfToken) return csrfToken
  if (!csrfTokenRequest) {
    csrfTokenRequest = (async () => {
      const response = await fetch(`${API_URL}/auth/csrf`, { credentials: 'include' })
      if (!response.ok) throw new ApiError(`Error ${response.status}`, response.status)
      const body = await response.json() as { token: string }
      csrfToken = body.token
      return body.token
    })()
  }
  try {
    return await csrfTokenRequest
  } finally {
    csrfTokenRequest = null
  }
}

async function request<T>(path: string, options?: RequestInit): Promise<T> {
  const method = options?.method?.toUpperCase() ?? 'GET'
  const headers = new Headers(options?.headers)
  headers.set('Content-Type', 'application/json')
  if (!['GET', 'HEAD', 'OPTIONS'].includes(method)) {
    headers.set('X-XSRF-TOKEN', await getCsrfToken())
  }
  const response = await fetch(`${API_URL}${path}`, {
    ...options,
    credentials: 'include',
    headers,
  })

  if (!response.ok) {
    let message = `Error ${response.status}`
    try {
      const body = await response.json() as { error?: string }
      message = body.error ?? message
    } catch {
      // The API may return an empty response for some errors.
    }
    throw new ApiError(message, response.status)
  }

  if (response.status === 204) {
    return undefined as T
  }
  return response.json() as Promise<T>
}

export function getCurrentUser(): Promise<AuthUser> {
  return request('/auth/me')
}

export async function logout(): Promise<void> {
  await request<void>('/auth/logout', { method: 'POST' })
  csrfToken = null
}

export function getTransactions(): Promise<Transaction[]> {
  return request('/transactions')
}

export function register(name: string, email: string, password: string): Promise<AuthUser> {
  return request('/auth/register', {
    method: 'POST',
    body: JSON.stringify({ name, email, password }),
  })
}

export function login(email: string, password: string): Promise<AuthUser> {
  return request('/auth/login', {
    method: 'POST',
    body: JSON.stringify({ email, password }),
  })
}

/** Siempre resuelve igual, exista o no la cuenta. */
export function forgotPassword(email: string): Promise<void> {
  return request('/auth/password/forgot', {
    method: 'POST',
    body: JSON.stringify({ email }),
  })
}

export function resetPassword(token: string, password: string): Promise<void> {
  return request('/auth/password/reset', {
    method: 'POST',
    body: JSON.stringify({ token, password }),
  })
}

export function getNotificationSettings(): Promise<NotificationSettings> {
  return request('/notifications/settings')
}

export function updateNotificationSettings(
  settings: Pick<NotificationSettings, 'dailySummary' | 'paymentAlerts' | 'alertDaysBefore'>,
): Promise<NotificationSettings> {
  return request('/notifications/settings', {
    method: 'PUT',
    body: JSON.stringify(settings),
  })
}

export function unsubscribe(token: string, type: UnsubscribeType): Promise<void> {
  return request('/notifications/unsubscribe', {
    method: 'POST',
    body: JSON.stringify({ token, type }),
  })
}

export function createTransaction(transaction: CreateTransaction): Promise<Transaction> {
  return request('/transactions', {
    method: 'POST',
    body: JSON.stringify(transaction),
  })
}

export function deleteTransaction(id: string): Promise<void> {
  return request(`/transactions/${id}`, {
    method: 'DELETE',
  })
}

export function getCategories(): Promise<Category[]> {
  return request('/categories')
}

export function createCategory(name: string): Promise<Category> {
  return request('/categories', {
    method: 'POST',
    body: JSON.stringify({ name }),
  })
}

export function getSummary(from: string, to: string, source?: TransactionSource): Promise<Summary> {
  const params = new URLSearchParams({ from, to })
  if (source) params.set('source', source)
  return request(`/summary?${params.toString()}`)
}

export function getScheduledPayments(): Promise<ScheduledPayment[]> {
  return request('/scheduled-payments')
}

export function createScheduledPayment(payment: CreateScheduledPayment): Promise<ScheduledPayment> {
  return request('/scheduled-payments', {
    method: 'POST',
    body: JSON.stringify(payment),
  })
}

export function deleteScheduledPayment(id: string): Promise<void> {
  return request(`/scheduled-payments/${id}`, { method: 'DELETE' })
}

export function getGoals(): Promise<Goal[]> {
  return request('/goals')
}

export function createGoal(goal: CreateGoal): Promise<Goal> {
  return request('/goals', {
    method: 'POST',
    body: JSON.stringify({ ...goal, deadline: goal.deadline || null }),
  })
}

export function deleteGoal(id: string): Promise<void> {
  return request(`/goals/${id}`, { method: 'DELETE' })
}

export function updateGoal(id: string, goal: UpdateGoal): Promise<Goal> {
  return request(`/goals/${id}`, {
    method: 'PUT',
    body: JSON.stringify({ ...goal, deadline: goal.deadline || null }),
  })
}

export function getGoalContributions(goalId: string): Promise<GoalContribution[]> {
  return request(`/goals/${goalId}/contributions`)
}

export function addGoalContribution(
  goalId: string,
  amount: number,
  note: string,
): Promise<AddGoalContributionResult> {
  return request(`/goals/${goalId}/contributions`, {
    method: 'POST',
    body: JSON.stringify({ amount, note: note.trim() || null }),
  })
}

export function getBankAspsps(country: string): Promise<BankAspsp[]> {
  return request(`/banking/aspsps?${new URLSearchParams({ country })}`)
}

export function startBankAuthorization(aspspName: string, country: string): Promise<{ authorizationUrl: string }> {
  return request('/banking/authorizations', {
    method: 'POST',
    body: JSON.stringify({ aspspName, country }),
  })
}

export function getBankConnections(): Promise<BankConnection[]> {
  return request('/banking/connections')
}

export function getBankTransactions(
  connectionId: string,
  accountUid: string,
  from: string,
  to: string,
): Promise<BankTransaction[]> {
  const params = new URLSearchParams({ accountUid, from, to })
  return request(`/banking/connections/${encodeURIComponent(connectionId)}/transactions?${params}`)
}

export function syncBankConnection(id: string): Promise<BankSyncResult> {
  return request(`/banking/connections/${encodeURIComponent(id)}/sync`, { method: 'POST' })
}

export function disconnectBank(id: string): Promise<void> {
  return request(`/banking/connections/${encodeURIComponent(id)}`, { method: 'DELETE' })
}
