import type {
  AuthUser,
  Category,
  CreateTransaction,
  CreateGoal,
  CreateScheduledPayment,
  Goal,
  GoalContribution,
  AddGoalContributionResult,
  ScheduledPayment,
  Summary,
  Transaction,
  UpdateGoal,
} from './types'

const API_URL = (
  import.meta.env.VITE_API_URL
  ?? (import.meta.env.PROD
    ? 'https://gestion-finanzas-backend.onrender.com/api/v1'
    : 'http://localhost:8080/api/v1')
).replace(/\/+$/, '')

async function request<T>(path: string, options?: RequestInit): Promise<T> {
  const response = await fetch(`${API_URL}${path}`, {
    headers: { 'Content-Type': 'application/json' },
    ...options,
  })

  if (!response.ok) {
    let message = `Error ${response.status}`
    try {
      const body = await response.json() as { error?: string }
      message = body.error ?? message
    } catch {
      // The API may return an empty response for some errors.
    }
    throw new Error(message)
  }

  if (response.status === 204) {
    return undefined as T
  }
  return response.json() as Promise<T>
}

export function getTransactions(userId: string): Promise<Transaction[]> {
  return request(`/transactions?userId=${encodeURIComponent(userId)}`)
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

export function createTransaction(userId: string, transaction: CreateTransaction): Promise<Transaction> {
  return request('/transactions', {
    method: 'POST',
    body: JSON.stringify({ ...transaction, userId }),
  })
}

export function deleteTransaction(userId: string, id: string): Promise<void> {
  return request(`/transactions/${id}?userId=${encodeURIComponent(userId)}`, {
    method: 'DELETE',
  })
}

export function getCategories(userId: string): Promise<Category[]> {
  return request(`/categories?userId=${encodeURIComponent(userId)}`)
}

export function createCategory(userId: string, name: string): Promise<Category> {
  return request('/categories', {
    method: 'POST',
    body: JSON.stringify({ userId, name }),
  })
}

export function getSummary(userId: string, from: string, to: string): Promise<Summary> {
  const params = new URLSearchParams({ userId, from, to })
  return request(`/summary?${params.toString()}`)
}

export function getScheduledPayments(userId: string): Promise<ScheduledPayment[]> {
  return request(`/scheduled-payments?userId=${encodeURIComponent(userId)}`)
}

export function createScheduledPayment(userId: string, payment: CreateScheduledPayment): Promise<ScheduledPayment> {
  return request('/scheduled-payments', {
    method: 'POST',
    body: JSON.stringify({ ...payment, userId }),
  })
}

export function deleteScheduledPayment(userId: string, id: string): Promise<void> {
  return request(`/scheduled-payments/${id}?userId=${encodeURIComponent(userId)}`, { method: 'DELETE' })
}

export function getGoals(userId: string): Promise<Goal[]> {
  return request(`/goals?userId=${encodeURIComponent(userId)}`)
}

export function createGoal(userId: string, goal: CreateGoal): Promise<Goal> {
  return request('/goals', {
    method: 'POST',
    body: JSON.stringify({ ...goal, userId, deadline: goal.deadline || null }),
  })
}

export function deleteGoal(userId: string, id: string): Promise<void> {
  return request(`/goals/${id}?userId=${encodeURIComponent(userId)}`, { method: 'DELETE' })
}

export function updateGoal(userId: string, id: string, goal: UpdateGoal): Promise<Goal> {
  return request(`/goals/${id}?userId=${encodeURIComponent(userId)}`, {
    method: 'PUT',
    body: JSON.stringify({ ...goal, deadline: goal.deadline || null }),
  })
}

export function getGoalContributions(userId: string, goalId: string): Promise<GoalContribution[]> {
  return request(`/goals/${goalId}/contributions?userId=${encodeURIComponent(userId)}`)
}

export function addGoalContribution(
  userId: string,
  goalId: string,
  amount: number,
  note: string,
): Promise<AddGoalContributionResult> {
  return request(`/goals/${goalId}/contributions?userId=${encodeURIComponent(userId)}`, {
    method: 'POST',
    body: JSON.stringify({ amount, note: note.trim() || null }),
  })
}
