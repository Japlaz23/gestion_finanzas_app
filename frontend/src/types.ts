export type TransactionType = 'INCOME' | 'EXPENSE'

export interface AuthUser {
  id: string
  name: string
  email: string
}

export interface Transaction {
  id: string
  type: TransactionType
  amount: number
  category: string
  description: string | null
  occurredAt: string
}

export interface Category {
  id: string
  name: string
  defaultCategory: boolean
}

export interface CategoryTotal {
  category: string
  type: TransactionType
  total: number
}

export interface Summary {
  from: string
  to: string
  totalIncome: number
  totalExpenses: number
  balance: number
  byCategory: CategoryTotal[]
}

export interface CreateTransaction {
  type: TransactionType
  amount: number
  category: string
  description: string
  occurredAt: string
}
